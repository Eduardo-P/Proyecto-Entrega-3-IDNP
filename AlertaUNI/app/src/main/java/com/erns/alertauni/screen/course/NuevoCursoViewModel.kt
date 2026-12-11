package com.erns.alertauni.screen.course

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.CrearCursoRequest
import com.erns.alertauni.data.model.CursoCatalogo
import com.erns.alertauni.data.model.CursoNuevo
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.data.repository.CursoDocenteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Cursos del catálogo para elegir: se piden al abrir el formulario. */
sealed interface CatalogoUiState {
    data object Cargando : CatalogoUiState
    data object Error : CatalogoUiState
    data class Lista(val cursos: List<CursoCatalogo>) : CatalogoUiState
}

enum class CampoCurso { CURSO, NOMBRE, ACRONIMO, GRUPO }

/**
 * Formulario «Nuevo curso» del docente (Parte 1: «el docente crea y configura el curso»).
 * Los campos son estado de Compose en el ViewModel (síncronos, sobreviven a la rotación);
 * la validación final la repite el servidor (service-course-create).
 */
@HiltViewModel
class NuevoCursoViewModel @Inject constructor(
    private val repository: CursoDocenteRepository
) : ViewModel() {

    private val _catalogo = MutableStateFlow<CatalogoUiState>(CatalogoUiState.Cargando)
    val catalogo: StateFlow<CatalogoUiState> = _catalogo.asStateFlow()

    private val _errores = Channel<String>(Channel.BUFFERED)
    val errores: Flow<String> = _errores.receiveAsFlow()

    /** true: curso que aún no existe (nombre + acrónimo); false: uno de la lista. */
    var cursoNuevo by mutableStateOf(false); private set
    var cursoId by mutableStateOf<String?>(null); private set
    var nombre by mutableStateOf(""); private set
    var acronimo by mutableStateOf(""); private set
    val semestres: List<String> = semestresDisponibles(LocalDate.now())
    var semestre by mutableStateOf(semestres.first()); private set
    var grupo by mutableStateOf<String?>(null); private set
    var tipo by mutableStateOf("TEORIA"); private set
    var matriculaAbierta by mutableStateOf(true); private set
    var enviando by mutableStateOf(false); private set
    var erroresCampos by mutableStateOf<Map<CampoCurso, String>>(emptyMap()); private set
    /** Curso creado: se muestra el diálogo con su código para compartirlo. */
    var creado by mutableStateOf<StudentEnrollment?>(null); private set

    init {
        cargarCatalogo()
    }

    fun cargarCatalogo() {
        _catalogo.value = CatalogoUiState.Cargando
        viewModelScope.launch {
            repository.catalogo()
                .onSuccess { _catalogo.value = CatalogoUiState.Lista(it) }
                .onFailure { _catalogo.value = CatalogoUiState.Error }
        }
    }

    fun onCursoNuevo(nuevo: Boolean) { cursoNuevo = nuevo; limpiar(CampoCurso.CURSO, CampoCurso.NOMBRE, CampoCurso.ACRONIMO) }
    fun onCurso(id: String) { cursoId = id; limpiar(CampoCurso.CURSO, CampoCurso.GRUPO) }
    fun onNombre(v: String) { nombre = v.take(120); limpiar(CampoCurso.NOMBRE) }
    /** Se guarda tal cual (el teclado ya propone mayúsculas); se normaliza al validar. */
    fun onAcronimo(v: String) { acronimo = v.take(10); limpiar(CampoCurso.ACRONIMO, CampoCurso.GRUPO) }
    fun onSemestre(v: String) { semestre = v; limpiar(CampoCurso.GRUPO) }
    fun onGrupo(v: String) { grupo = v; limpiar(CampoCurso.GRUPO) }
    fun onTipo(v: String) { tipo = v }
    fun onMatriculaAbierta(v: Boolean) { matriculaAbierta = v }

    fun error(campo: CampoCurso): String? = erroresCampos[campo]

    /** Acrónimo del curso elegido o escrito, para el resumen y el botón. */
    val acronimoActual: String?
        get() = if (cursoNuevo) acronimo.trim().uppercase().ifBlank { null }
        else (catalogo.value as? CatalogoUiState.Lista)?.cursos?.firstOrNull { it.courseId == cursoId }?.code

    fun crear() {
        if (enviando) return
        val acr = acronimo.trim().uppercase()
        val errores = buildMap {
            if (cursoNuevo) {
                if (nombre.trim().length < 3) put(CampoCurso.NOMBRE, "Escribe el nombre completo del curso")
                if (!ACRONIMO_RE.matches(acr)) put(CampoCurso.ACRONIMO, "De 2 a 10 letras o números, sin espacios (ej.: IS2)")
            } else if (cursoId == null) {
                put(CampoCurso.CURSO, "Elige el curso")
            }
            if (grupo == null) put(CampoCurso.GRUPO, "Elige el grupo")
        }
        // grupo ya se validó arriba; el smart cast evita el `!!`.
        val grupoElegido = grupo
        if (errores.isNotEmpty() || grupoElegido == null) {
            erroresCampos = errores
            return
        }
        enviando = true
        val request = CrearCursoRequest(
            courseId = if (cursoNuevo) null else cursoId,
            nuevoCurso = if (cursoNuevo) CursoNuevo(code = acr, name = nombre.trim()) else null,
            semestre = semestre,
            grupo = grupoElegido,
            tipo = tipo,
            matriculaAbierta = matriculaAbierta
        )
        viewModelScope.launch {
            repository.crear(request)
                .onSuccess { creado = it }
                .onFailure { e ->
                    val error = (e as? BackendException)?.errorData
                    when (error?.code) {
                        "COURSE_EXISTS" -> erroresCampos = mapOf(CampoCurso.ACRONIMO to error.message)
                        "GROUP_EXISTS" -> erroresCampos = mapOf(CampoCurso.GRUPO to "${error.message}. Elige otro grupo.")
                        null -> _errores.send("No se pudo conectar con el servidor. Revisa tu conexión.")
                        else -> _errores.send(error.message)
                    }
                }
            enviando = false
        }
    }

    private fun limpiar(vararg campos: CampoCurso) {
        if (campos.any { it in erroresCampos }) erroresCampos = erroresCampos - campos.toSet()
    }

    companion object {
        private val ACRONIMO_RE = Regex("^[A-Z][A-Z0-9]{1,9}$")

        /** Semestre en curso y el siguiente (UNSA: A = primer semestre, B = segundo). */
        fun semestresDisponibles(hoy: LocalDate): List<String> {
            val actualB = hoy.monthValue >= 7
            val actual = "${hoy.year}${if (actualB) "B" else "A"}"
            val siguiente = if (actualB) "${hoy.year + 1}A" else "${hoy.year}B"
            return listOf(actual, siguiente)
        }

        /** A–J en la lista (el servidor acepta A–Z: si algún día hace falta más, basta ampliar aquí). */
        val GRUPOS = ('A'..'J').map { it.toString() }
        val TIPOS = listOf("TEORIA" to "Teoría", "PRACTICA" to "Práctica", "LABORATORIO" to "Laboratorio")
    }
}
