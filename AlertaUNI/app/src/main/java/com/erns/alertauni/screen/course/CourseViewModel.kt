package com.erns.alertauni.screen.course

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.ClassCodeRequest
import com.erns.alertauni.data.model.CodigoClase
import com.erns.alertauni.data.model.CourseEnrollRequest
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.data.repository.CursoDocenteRepository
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

/**
 * Los ocho estados del proceso de incorporación diseñados en la Parte 1 (EnrollUiState).
 * Una sealed interface obliga a la UI a cubrir cada caso en un `when`; los que llevan
 * datos (curso encontrado, mensaje de error) los guardan en el propio estado.
 */
sealed interface EnrollUiState {
    /** Esperando que el estudiante escriba el código. */
    data object Idle : EnrollUiState
    /** Consultando service-find-course-catalog: spinner en lugar de «Buscar». */
    data object Searching : EnrollUiState
    /** Curso encontrado: vista previa y «Unirme» habilitado. */
    data class Found(val curso: StudentEnrollment) : EnrollUiState
    /** Código inexistente o matrícula cerrada por el docente (mensaje en rojo). */
    data class NotFound(val mensaje: String = MENSAJE_NO_ENCONTRADO) : EnrollUiState
    /** Enviando service-course-enroll: spinner en el botón, todo deshabilitado. */
    data class Enrolling(val curso: StudentEnrollment) : EnrollUiState
    /** Matrícula confirmada: diálogo de éxito. */
    data class Enrolled(val curso: StudentEnrollment) : EnrollUiState
    /** El estudiante ya pertenece a ese curso (mensaje en naranja, sin «Unirme»). */
    data class AlreadyEnrolled(val curso: StudentEnrollment) : EnrollUiState
    /** Fallo de red o del servidor: se puede reintentar (conserva el curso si ya se había encontrado). */
    data class Error(val mensaje: String, val curso: StudentEnrollment? = null) : EnrollUiState

    companion object {
        const val MENSAJE_NO_ENCONTRADO = "Código no encontrado o matrícula cerrada. Verifica el código con tu docente."
    }
}

/** Curso cuyo código se acaba de regenerar: se confirma mostrando el código nuevo. */
data class CodigoRegenerado(val curso: StudentEnrollment, val codigo: String)

@HiltViewModel
class CourseViewModel @Inject constructor(
    private val studentRepository: StudentRepository,
    private val cursoDocenteRepository: CursoDocenteRepository,
    private val postRepository: PostRepository,
    private val dataStoreHelper: DataStoreHelper
) : ViewModel() {

    private val _estado = MutableStateFlow<CursosUiState>(CursosUiState.Cargando)
    val estado: StateFlow<CursosUiState> = _estado.asStateFlow()

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _esDocente = MutableStateFlow(false)
    val esDocente: StateFlow<Boolean> = _esDocente.asStateFlow()

    private val _mensajes = Channel<String>(Channel.BUFFERED)
    val mensajes: Flow<String> = _mensajes.receiveAsFlow()

    // ---------------- Estudiante: unirse por código ----------------

    private val _enroll = MutableStateFlow<EnrollUiState>(EnrollUiState.Idle)
    val enroll: StateFlow<EnrollUiState> = _enroll.asStateFlow()

    /** Diálogo «Unirme a un curso» abierto. */
    var unirseAbierto by mutableStateOf(false)
        private set

    /** Texto del código: estado síncrono de Compose (no un Flow) para que el teclado no pierda letras. */
    var codigo by mutableStateOf("")
        private set

    private var busqueda: Job? = null

    // ---------------- Docente: gestión del código ----------------

    /** Cursos con una operación en curso (Switch o Regenerar deshabilitados mientras tanto). */
    private val _ocupados = MutableStateFlow<Set<String>>(emptySet())
    val ocupados: StateFlow<Set<String>> = _ocupados.asStateFlow()

    private val _regenerado = MutableStateFlow<CodigoRegenerado?>(null)
    val regenerado: StateFlow<CodigoRegenerado?> = _regenerado.asStateFlow()

    /** Curso recién creado, para resaltarlo al volver del formulario. */
    private val _resaltado = MutableStateFlow<String?>(null)
    val resaltado: StateFlow<String?> = _resaltado.asStateFlow()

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

    fun abrirUnirse() {
        codigo = ""
        _enroll.value = EnrollUiState.Idle
        unirseAbierto = true
    }

    fun cerrarUnirse() {
        if (_enroll.value is EnrollUiState.Enrolling) return
        busqueda?.cancel()
        unirseAbierto = false
        _enroll.value = EnrollUiState.Idle
    }

    /** Al cambiar el código se descarta el resultado anterior: no se confirma un curso que no corresponde. */
    fun onCodigo(nuevo: String) {
        if (_enroll.value is EnrollUiState.Searching || _enroll.value is EnrollUiState.Enrolling) return
        codigo = nuevo.take(40)
        if (_enroll.value !is EnrollUiState.Idle) _enroll.value = EnrollUiState.Idle
    }

    fun buscar() {
        // El texto se normaliza aquí y no mientras se escribe (reescribirlo hacía perder letras).
        val normalizado = codigo.trim().uppercase()
        if (normalizado.isEmpty()) {
            _enroll.value = EnrollUiState.Error("Escribe el código que te dio tu docente.")
            return
        }
        if (_enroll.value is EnrollUiState.Searching || _enroll.value is EnrollUiState.Enrolling) return
        busqueda?.cancel()
        _enroll.value = EnrollUiState.Searching
        busqueda = viewModelScope.launch {
            studentRepository.findCourse(ClassCodeRequest(classCode = normalizado))
                .onSuccess { curso ->
                    val mios = (_estado.value as? CursosUiState.Contenido)?.cursos.orEmpty()
                    _enroll.value = if (mios.any { it.course_catalog_id == curso.course_catalog_id }) {
                        EnrollUiState.AlreadyEnrolled(curso)
                    } else {
                        EnrollUiState.Found(curso)
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _enroll.value = if (codigoError(e) == "COURSE_NOT_FOUND") EnrollUiState.NotFound()
                    else EnrollUiState.Error(mensajeError(e))
                }
        }
    }

    fun unirme() {
        val curso = when (val e = _enroll.value) {
            is EnrollUiState.Found -> e.curso
            is EnrollUiState.Error -> e.curso ?: return
            else -> return
        }
        _enroll.value = EnrollUiState.Enrolling(curso)
        viewModelScope.launch {
            studentRepository.courseEnroll(CourseEnrollRequest(courseCatalogId = curso.course_catalog_id))
                .onSuccess {
                    Log.d(TAG, "Matriculado en ${curso.courseCode} ${curso.groupType}")
                    _enroll.value = EnrollUiState.Enrolled(curso)
                    cargar()
                    // El muro solo descargaba lo posterior al último anuncio: los anuncios
                    // anteriores del curso nuevo exigen volver a descargar el muro.
                    postRepository.refrescar()
                }
                .onFailure { e ->
                    _enroll.value = if (codigoError(e) == "COURSE_NOT_FOUND") {
                        // El docente cerró la matrícula entre la búsqueda y la confirmación.
                        EnrollUiState.NotFound("El docente cerró la matrícula de este curso.")
                    } else {
                        EnrollUiState.Error(mensajeError(e), curso)
                    }
                }
        }
    }

    /** «Continuar» del diálogo de éxito. */
    fun terminarUnirse() {
        unirseAbierto = false
        _enroll.value = EnrollUiState.Idle
    }

    // ---------------- Docente ----------------

    /**
     * Abre o cierra la matrícula. Actualización optimista: el Switch cambia al instante y,
     * si el servidor falla, vuelve a su posición con un aviso.
     */
    fun cambiarMatricula(curso: StudentEnrollment, abierta: Boolean) {
        val id = curso.course_catalog_id
        if (id in _ocupados.value) return
        _ocupados.update { it + id }
        actualizarCurso(id) { it.copy(classCodeEnable = abierta) }
        viewModelScope.launch {
            cursoDocenteRepository.cambiarMatricula(id, abierta)
                .onSuccess { aplicarCodigo(it) }
                .onFailure { e ->
                    actualizarCurso(id) { it.copy(classCodeEnable = curso.classCodeEnable) }
                    _mensajes.send("No se pudo ${if (abierta) "abrir" else "cerrar"} la matrícula. ${mensajeError(e)}")
                }
            _ocupados.update { it - id }
        }
    }

    /** Código nuevo: el anterior deja de funcionar (no es optimista: el código lo genera el servidor). */
    fun regenerarCodigo(curso: StudentEnrollment) {
        val id = curso.course_catalog_id
        if (id in _ocupados.value) return
        _ocupados.update { it + id }
        viewModelScope.launch {
            cursoDocenteRepository.regenerarCodigo(id)
                .onSuccess { nuevo ->
                    aplicarCodigo(nuevo)
                    nuevo.classCode?.let { _regenerado.value = CodigoRegenerado(curso, it) }
                }
                .onFailure { e -> _mensajes.send("No se pudo regenerar el código. ${mensajeError(e)}") }
            _ocupados.update { it - id }
        }
    }

    fun cerrarRegenerado() {
        _regenerado.value = null
    }

    fun avisar(mensaje: String) {
        viewModelScope.launch { _mensajes.send(mensaje) }
    }

    /** Vuelta del formulario «Nuevo curso»: recarga la lista y resalta el curso creado. */
    fun onCursoCreado(courseCatalogId: String) {
        _resaltado.value = courseCatalogId
        cargar()
    }

    fun limpiarResaltado() {
        _resaltado.value = null
    }

    private fun aplicarCodigo(c: CodigoClase) = actualizarCurso(c.courseCatalogId) {
        it.copy(classCode = c.classCode, classCodeEnable = c.classCodeEnable)
    }

    private fun actualizarCurso(id: String, cambio: (StudentEnrollment) -> StudentEnrollment) = _estado.update { e ->
        if (e is CursosUiState.Contenido) {
            e.copy(cursos = e.cursos.map { if (it.course_catalog_id == id) cambio(it) else it })
        } else e
    }

    private fun codigoError(e: Throwable): String? = (e as? BackendException)?.errorData?.code

    private fun mensajeError(e: Throwable): String = when (codigoError(e)) {
        null -> "No se pudo conectar con el servidor. Revisa tu conexión."
        else -> (e as BackendException).errorData.message
    }

    private companion object {
        const val TAG = "CourseViewModel"
    }
}
