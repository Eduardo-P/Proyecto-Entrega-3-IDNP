package com.erns.alertauni.screen.course

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.ClassCodeRequest
import com.erns.alertauni.data.model.CourseEnrollRequest
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.data.repository.PostRepository
import com.erns.alertauni.data.repository.StudentRepository
import com.erns.alertauni.domain.manager.DataStoreHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Estado de la lista de cursos: el estudiante ve en los que está matriculado; el docente, los que dicta. */
sealed interface CursosUiState {
    data object Cargando : CursosUiState
    data class Error(val mensaje: String) : CursosUiState
    data class Contenido(val cursos: List<StudentEnrollment>) : CursosUiState
}

/** Diálogo «Unirme a un curso» (solo estudiante): buscar por código y confirmar. */
data class UnirseUiState(
    val abierto: Boolean = false,
    val codigo: String = "",
    val buscando: Boolean = false,
    val encontrado: StudentEnrollment? = null,
    /** El curso encontrado ya está en la lista del estudiante: no se ofrece «Unirme». */
    val yaMatriculado: Boolean = false,
    val matriculando: Boolean = false,
    val error: String? = null
) {
    val puedeBuscar get() = codigo.isNotBlank() && !buscando && !matriculando
    val puedeUnirse get() = encontrado != null && !yaMatriculado && !matriculando
}

@HiltViewModel
class CourseViewModel @Inject constructor(
    private val studentRepository: StudentRepository,
    private val postRepository: PostRepository,
    private val dataStoreHelper: DataStoreHelper
) : ViewModel() {

    private val _estado = MutableStateFlow<CursosUiState>(CursosUiState.Cargando)
    val estado: StateFlow<CursosUiState> = _estado.asStateFlow()

    private val _unirse = MutableStateFlow(UnirseUiState())
    val unirse: StateFlow<UnirseUiState> = _unirse.asStateFlow()

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _esDocente = MutableStateFlow(false)
    val esDocente: StateFlow<Boolean> = _esDocente.asStateFlow()

    private val _mensajes = Channel<String>(Channel.BUFFERED)
    val mensajes: Flow<String> = _mensajes.receiveAsFlow()

    private var busqueda: Job? = null

    init {
        viewModelScope.launch {
            _username.value = dataStoreHelper.getFirstname() + " " + dataStoreHelper.getSurname()
            _esDocente.value = dataStoreHelper.getUserType() != "STUDENT"
        }
        cargar()
    }

    /** Cursos del usuario (service-student-enrollment). Se pide al abrir la pestaña y al reintentar. */
    fun cargar() {
        viewModelScope.launch {
            if (_estado.value !is CursosUiState.Contenido) _estado.value = CursosUiState.Cargando
            studentRepository.getStudentEnrollment()
                .onSuccess { _estado.value = CursosUiState.Contenido(it) }
                .onFailure {
                    Log.d(TAG, "No se pudieron cargar los cursos: ${it.message}")
                    if (_estado.value !is CursosUiState.Contenido) {
                        _estado.value = CursosUiState.Error("Revisa tu conexión e inténtalo de nuevo.")
                    }
                }
        }
    }

    // ---------------- Unirse a un curso (estudiante) ----------------

    fun abrirUnirse() = _unirse.update { UnirseUiState(abierto = true) }

    fun cerrarUnirse() {
        busqueda?.cancel()
        _unirse.value = UnirseUiState()
    }

    /**
     * Al cambiar el código se descarta el resultado anterior: no se confirma un curso que no corresponde.
     * El texto se guarda tal cual: reescribirlo (mayúsculas, recorte) mientras el teclado compone
     * hacía perder letras. Se normaliza al buscar; el teclado ya sugiere mayúsculas.
     */
    fun onCodigo(codigo: String) = _unirse.update {
        it.copy(codigo = codigo.take(40), encontrado = null, yaMatriculado = false, error = null)
    }

    fun buscar() {
        val codigo = _unirse.value.codigo.trim().uppercase()
        if (!_unirse.value.puedeBuscar) return
        busqueda?.cancel()
        _unirse.update { it.copy(buscando = true, error = null, encontrado = null) }
        busqueda = viewModelScope.launch {
            studentRepository.findCourse(ClassCodeRequest(classCode = codigo))
                .onSuccess { curso ->
                    val mios = (_estado.value as? CursosUiState.Contenido)?.cursos.orEmpty()
                    _unirse.update {
                        it.copy(
                            buscando = false,
                            encontrado = curso,
                            yaMatriculado = mios.any { m -> m.course_catalog_id == curso.course_catalog_id }
                        )
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _unirse.update { it.copy(buscando = false, error = mensajeError(e)) }
                }
        }
    }

    fun unirme() {
        val curso = _unirse.value.encontrado ?: return
        if (!_unirse.value.puedeUnirse) return
        _unirse.update { it.copy(matriculando = true, error = null) }
        viewModelScope.launch {
            studentRepository.courseEnroll(CourseEnrollRequest(courseCatalogId = curso.course_catalog_id))
                .onSuccess {
                    Log.d(TAG, "Matriculado en ${curso.courseCode} ${curso.groupType}")
                    _unirse.value = UnirseUiState()
                    _mensajes.send("Te uniste a ${curso.courseCode} · Grupo ${curso.groupType}")
                    cargar()
                    // El muro solo descargaba lo posterior al último anuncio: los anuncios
                    // anteriores del curso nuevo exigen volver a descargar el muro.
                    postRepository.refrescar()
                }
                .onFailure { e ->
                    _unirse.update { it.copy(matriculando = false, error = mensajeError(e)) }
                }
        }
    }

    private fun mensajeError(e: Throwable): String = when ((e as? BackendException)?.errorData?.code) {
        "COURSE_NOT_FOUND" -> "No hay un curso abierto con ese código. Revisa el código que te dio tu docente."
        null -> "No se pudo conectar con el servidor. Revisa tu conexión."
        else -> e.message ?: "No se pudo completar la operación."
    }

    private companion object {
        const val TAG = "CourseViewModel"
    }
}
