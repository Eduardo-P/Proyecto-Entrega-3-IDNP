package com.erns.alertauni.screen.post.nuevo

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.common.FechaBackend
import com.erns.alertauni.data.local.DraftEntity
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.model.CourseCatalogRequest
import com.erns.alertauni.data.model.Prioridad
import com.erns.alertauni.data.model.StudentEntity
import com.erns.alertauni.data.repository.BorradorNuevo
import com.erns.alertauni.data.repository.ContactRepository
import com.erns.alertauni.data.repository.DraftRepository
import com.erns.alertauni.data.repository.NuevoAnuncio
import com.erns.alertauni.data.repository.PostRepository
import com.erns.alertauni.domain.muro.Destinatarios
import com.erns.alertauni.domain.muro.FechaAmigable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/** Igual que el CHECK de post.content y service-post-add (antes 280: la app cortaba lo que el servidor sí acepta). */
const val MAX_CONTENIDO = 2000

/** Tiempo sin teclear tras el cual se guarda el borrador automáticamente. */
const val DEBOUNCE_BORRADOR_MS = 1_200L

/** Datos que escribe el docente (también es lo que se guarda como borrador). */
data class DatosAnuncio(
    val privado: Boolean = false,
    val cursoId: String? = null,
    /** Estudiantes elegidos para un privado (uno o varios), en el orden en que se eligieron. */
    val estudianteIds: List<String> = emptyList(),
    val prioridad: Int = Prioridad.MEDIA,
    val titulo: String = "",
    val contenido: String = "",
    val permitirComentarios: Boolean = true
) {
    /** Sin título ni contenido no vale la pena guardar un borrador. */
    val sinTexto: Boolean get() = titulo.isBlank() && contenido.isBlank()
}

enum class Campo { CURSO, ESTUDIANTE, TITULO, CONTENIDO }

/** Barra fija junto al botón que dice quién recibirá el anuncio (mq01, mq02, mq17). */
data class ResumenDestinatario(val titulo: String, val detalle: String, val tono: Tono) {
    enum class Tono { PUBLICO, PRIVADO, NEUTRO, ERROR }
}

/** Borrador anterior que se ofrece recuperar al abrir un formulario vacío. */
data class OfertaBorrador(val id: Long, val titulo: String, val editado: String)

data class FormUiState(
    val datos: DatosAnuncio = DatosAnuncio(),
    val cursos: List<CatalogCourseEntity> = emptyList(),
    val estudiantes: List<StudentEntity> = emptyList(),
    val cargandoEstudiantes: Boolean = false,
    val intentoEnviar: Boolean = false,
    val enviando: Boolean = false,
    val confirmandoPrivado: Boolean = false,
    val confirmandoDescartar: Boolean = false,
    val errores: Map<Campo, String> = emptyMap(),
    val resumen: ResumenDestinatario = ResumenDestinatario("", "", ResumenDestinatario.Tono.NEUTRO),
    val textoBoton: String = "Publicar",
    /** Borrador que respalda este formulario (null = aún no se guardó nada). */
    val borradorId: Long? = null,
    /** «Borrador guardado · 10:42» (null = nada guardado todavía). */
    val avisoGuardado: String? = null,
    val ofertaBorrador: OfertaBorrador? = null
) {
    val curso: CatalogCourseEntity? get() = cursos.firstOrNull { it.id == datos.cursoId }
    /** Elegidos que siguen matriculados en el curso (en el orden de la lista del curso). */
    val seleccionados: List<StudentEntity> get() = datos.estudianteIds.toSet().let { ids -> estudiantes.filter { it.student_id in ids } }
    fun error(campo: Campo): String? = if (intentoEnviar) errores[campo] else null
}

sealed interface FormEvento {
    /** Se pulsó Enviar: el anuncio quedó como pendiente (lo publica WorkManager). */
    data class Enviado(val clientUuid: String, val mensaje: String) : FormEvento
    data class Error(val mensaje: String) : FormEvento
    data class Salir(val mensaje: String? = null) : FormEvento
}

/**
 * Formulario único de publicación (portado de la Parte 2, adaptado).
 *
 * Cambios respecto a la Parte 2:
 *  - **Borrador automático:** no hay botón «Guardar borrador». Un `debounce` sobre los
 *    datos del formulario guarda en Room cuando el docente deja de escribir; al salir de
 *    la pantalla (atrás o app en segundo plano) se guarda en el acto. Nunca se publica solo.
 *  - **Enviar** no llama a la red: inserta el anuncio en `pending_post`, borra el borrador
 *    (en la misma transacción) y WorkManager lo publica cuando haya conexión.
 *
 * Un anuncio privado puede ir a uno o varios estudiantes del curso: todos lo ven, ven a
 * quiénes va y comparten sus comentarios con el docente (decisión del equipo).
 *
 * Argumentos opcionales de navegación: cursoId y estudianteId (atajo desde Contactos)
 * y borradorId (continuar un borrador).
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class NuevoAnuncioViewModel @Inject constructor(
    private val postRepository: PostRepository,
    private val contactRepository: ContactRepository,
    private val draftRepository: DraftRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val TAG = "NuevoAnuncioVM"

    private val _ui = MutableStateFlow(FormUiState())
    val ui: StateFlow<FormUiState> = _ui.asStateFlow()

    private val _eventos = Channel<FormEvento>(Channel.BUFFERED)
    val eventos: Flow<FormEvento> = _eventos.receiveAsFlow()

    private var cargaEstudiantes: Job? = null

    /**
     * Guardado del borrador y envío se excluyen mutuamente: así un guardado automático
     * que llega tarde nunca vuelve a crear el borrador de un anuncio ya enviado.
     */
    private val mutex = Mutex()
    private var enviado = false
    /** Últimos datos persistidos (para no reescribir lo mismo). */
    private var datosGuardados: DatosAnuncio? = null
    /** El guardado automático arranca cuando el formulario terminó de inicializarse. */
    private val listo = MutableStateFlow(false)

    init {
        val borradorInicial = savedStateHandle.get<String>(ARG_BORRADOR)?.toLongOrNull()
        val cursoInicial = savedStateHandle.get<String>(ARG_CURSO)?.takeIf { it.isNotBlank() }
        val estudianteInicial = savedStateHandle.get<String>(ARG_ESTUDIANTE)?.takeIf { it.isNotBlank() }

        viewModelScope.launch {
            if (borradorInicial != null) {
                cargarBorrador(borradorInicial)
            } else {
                if (estudianteInicial != null) {
                    actualizar { it.copy(privado = true, cursoId = cursoInicial, estudianteIds = listOf(estudianteInicial)) }
                } else if (cursoInicial != null) {
                    actualizar { it.copy(cursoId = cursoInicial) }
                } else {
                    recalcular()
                }
                _ui.value.datos.cursoId?.let { cargarEstudiantes(it) }
                ofrecerBorradorReciente()
            }
            listo.value = true
        }

        viewModelScope.launch {
            postRepository.getCourseCatalog().onSuccess { cursos ->
                _ui.update { it.copy(cursos = cursos) }
                // Con un solo curso, se elige solo (un paso menos).
                if (_ui.value.datos.cursoId == null && cursos.size == 1) onCurso(cursos.first().id)
                else recalcular()
            }.onFailure {
                _eventos.send(FormEvento.Error("No se pudieron cargar tus cursos. Revisa tu conexión."))
            }
        }

        // ---- Borrador automático ----
        // debounce: cada cambio reinicia el temporizador; solo cuando el docente deja de
        // escribir DEBOUNCE_BORRADOR_MS se guarda. Evita escribir en Room en cada tecla.
        viewModelScope.launch {
            listo.first { it }
            _ui.map { it.datos }
                .distinctUntilChanged()
                .filter { it != datosGuardados }
                .debounce(DEBOUNCE_BORRADOR_MS)
                .collect { guardarBorrador(it) }
        }
    }

    // ---------------- Edición ----------------

    fun onPrivado(privado: Boolean) = actualizar { it.copy(privado = privado) }

    /** Al cambiar de curso se borran los estudiantes elegidos (pertenecían al curso anterior). */
    fun onCurso(cursoId: String) {
        if (cursoId == _ui.value.datos.cursoId) return
        actualizar { it.copy(cursoId = cursoId, estudianteIds = emptyList()) }
        cargarEstudiantes(cursoId)
    }

    /** Selección confirmada en la hoja inferior (reemplaza la anterior). */
    fun onEstudiantes(ids: List<String>) = actualizar { it.copy(estudianteIds = ids.distinct()) }

    /** Quita a un estudiante desde el campo del formulario (sin reabrir la hoja). */
    fun onQuitarEstudiante(id: String) = actualizar { it.copy(estudianteIds = it.estudianteIds - id) }
    fun onPrioridad(prioridad: Int) = actualizar { it.copy(prioridad = prioridad) }
    fun onTitulo(titulo: String) = actualizar { it.copy(titulo = titulo.take(120)) }
    fun onContenido(contenido: String) = actualizar { it.copy(contenido = contenido.take(MAX_CONTENIDO)) }
    fun onPermitirComentarios(permitir: Boolean) = actualizar { it.copy(permitirComentarios = permitir) }

    private fun cargarEstudiantes(cursoId: String) {
        cargaEstudiantes?.cancel()
        _ui.update { it.copy(cargandoEstudiantes = true, estudiantes = emptyList()) }
        // Sin esto el resumen quedaba calculado con la lista vacía: «los 0 estudiantes».
        recalcular()
        cargaEstudiantes = viewModelScope.launch {
            contactRepository.getStudentsByCourse(CourseCatalogRequest(cursoId))
                .onSuccess { lista ->
                    _ui.update {
                        it.copy(
                            estudiantes = lista.sortedWith(compareBy(ORDEN_ES) { e -> e.nombreLista }),
                            cargandoEstudiantes = false
                        )
                    }
                    recalcular()
                }
                .onFailure {
                    _ui.update { it.copy(cargandoEstudiantes = false) }
                    _eventos.send(FormEvento.Error("No se pudo cargar la lista de estudiantes"))
                    recalcular()
                }
        }
    }

    // ---------------- Borradores automáticos ----------------

    private suspend fun cargarBorrador(id: Long) {
        val d = draftRepository.obtener(id)
        if (d == null) {
            _eventos.send(FormEvento.Error("No se encontró el borrador"))
            recalcular()
            return
        }
        aplicarBorrador(d)
    }

    private fun aplicarBorrador(d: DraftEntity) {
        val datos = DatosAnuncio(
            privado = d.privado,
            cursoId = d.cursoId,
            estudianteIds = d.estudianteIds,
            prioridad = d.prioridad,
            titulo = d.titulo,
            contenido = d.contenido,
            permitirComentarios = d.permitirComentarios
        )
        datosGuardados = datos
        val cursoCambia = datos.cursoId != _ui.value.datos.cursoId
        _ui.update {
            it.copy(borradorId = d.id, ofertaBorrador = null, avisoGuardado = textoGuardado(d.editadoEn))
        }
        actualizar { datos }
        if (cursoCambia) datos.cursoId?.let { cargarEstudiantes(it) }
    }

    /** Formulario nuevo: si hay un borrador anterior, se ofrece recuperarlo (no se impone). */
    private suspend fun ofrecerBorradorReciente() {
        val reciente = runCatching { draftRepository.observarBorradores().first().firstOrNull() }.getOrNull()
            ?: return
        val ahora = FechaBackend.ahoraLocal()
        val editado = Instant.ofEpochMilli(reciente.editadoEn).atZone(FechaBackend.ZONA_LOCAL)
        _ui.update {
            it.copy(
                ofertaBorrador = OfertaBorrador(
                    id = reciente.id,
                    titulo = reciente.titulo.ifBlank { "(sin título)" },
                    editado = FechaAmigable.formatear(editado, ahora).replaceFirstChar { c -> c.lowercase() }
                )
            )
        }
    }

    fun onRecuperarBorrador() {
        val oferta = _ui.value.ofertaBorrador ?: return
        viewModelScope.launch {
            mutex.withLock {
                // Si ya se había empezado a escribir algo nuevo, ese borrador se conserva aparte.
                cargarBorrador(oferta.id)
            }
        }
    }

    fun onIgnorarBorrador() = _ui.update { it.copy(ofertaBorrador = null) }

    /**
     * Guarda (crea o actualiza) el borrador. NonCancellable: si la pantalla se cierra
     * a mitad del guardado, la escritura en Room termina igual y no se pierde el id.
     */
    private suspend fun guardarBorrador(datos: DatosAnuncio) = withContext(NonCancellable) {
        mutex.withLock {
            if (enviado || datos == datosGuardados) return@withLock
            val s = _ui.value
            if (datos.sinTexto) {
                // El docente borró todo el texto: el borrador ya no tiene sentido.
                s.borradorId?.let { runCatching { draftRepository.eliminar(it) } }
                datosGuardados = datos
                _ui.update { it.copy(borradorId = null, avisoGuardado = null) }
                return@withLock
            }
            runCatching {
                draftRepository.guardar(
                    s.borradorId,
                    BorradorNuevo(
                        privado = datos.privado,
                        cursoId = datos.cursoId,
                        cursoCodigo = s.cursos.firstOrNull { it.id == datos.cursoId }?.courseCode,
                        estudianteIds = datos.estudianteIds,
                        // Nombres para la lista de borradores (se muestran sin volver a pedir el curso).
                        estudianteNombres = datos.estudianteIds.mapNotNull { id ->
                            s.estudiantes.firstOrNull { it.student_id == id }?.let { nombreCompleto(it) }
                        },
                        prioridad = datos.prioridad,
                        titulo = datos.titulo,
                        contenido = datos.contenido,
                        permitirComentarios = datos.permitirComentarios
                    )
                )
            }.onSuccess { id ->
                datosGuardados = datos
                _ui.update {
                    it.copy(borradorId = id, avisoGuardado = textoGuardado(System.currentTimeMillis()), ofertaBorrador = null)
                }
                Log.d(TAG, "Borrador $id guardado automáticamente")
            }.onFailure {
                Log.w(TAG, "No se pudo guardar el borrador: ${it.message}")
            }
        }
    }

    /**
     * Guardado inmediato, sin esperar al debounce. Se llama cuando la pantalla deja de
     * estar visible (ON_STOP: botón de inicio, otra app, pantalla apagada) y al pulsar atrás.
     */
    fun guardarAhora() {
        if (!listo.value) return
        viewModelScope.launch { guardarBorrador(_ui.value.datos) }
    }

    /** Atrás: el borrador ya está guardado (o se guarda ahora); no hace falta preguntar. */
    fun onVolver() {
        viewModelScope.launch {
            if (listo.value) guardarBorrador(_ui.value.datos)
            val mensaje = if (_ui.value.borradorId != null) "Borrador guardado. Lo encontrarás en «Borradores»." else null
            _eventos.send(FormEvento.Salir(mensaje))
        }
    }

    fun onPedirDescartar() = _ui.update { it.copy(confirmandoDescartar = true) }
    fun onCancelarDescartar() = _ui.update { it.copy(confirmandoDescartar = false) }

    /** Descarte explícito: elimina el borrador y cierra sin publicar nada. */
    fun onDescartar() {
        _ui.update { it.copy(confirmandoDescartar = false) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                mutex.withLock {
                    enviado = true // a partir de aquí no se guarda nada más
                    _ui.value.borradorId?.let { runCatching { draftRepository.eliminar(it) } }
                }
            }
            _eventos.send(FormEvento.Salir("Borrador descartado"))
        }
    }

    // ---------------- Envío ----------------

    /** Nunca es un botón que "no hace nada": si falta algo, muestra los errores. */
    fun onEnviar() {
        val s = _ui.value
        if (s.enviando) return
        if (s.errores.isNotEmpty()) {
            _ui.update { it.copy(intentoEnviar = true) }
            recalcular()
            return
        }
        // Confirmación solo para privados: es donde equivocarse de destinatario es costoso.
        if (s.datos.privado) _ui.update { it.copy(confirmandoPrivado = true) } else enviar()
    }

    fun onCancelarConfirmacion() = _ui.update { it.copy(confirmandoPrivado = false) }

    fun onConfirmarPrivado() {
        _ui.update { it.copy(confirmandoPrivado = false) }
        enviar()
    }

    private fun enviar() {
        val s = _ui.value
        val curso = s.curso ?: return
        val elegidos = if (s.datos.privado) s.seleccionados.takeIf { it.isNotEmpty() } ?: return else emptyList()
        _ui.update { it.copy(enviando = true) }
        viewModelScope.launch {
            val resultado = withContext(NonCancellable) {
                mutex.withLock {
                    runCatching {
                        // Inserta el pendiente y borra el borrador en una sola transacción.
                        postRepository.encolarAnuncio(
                            NuevoAnuncio(
                                courseCatalogId = curso.id,
                                courseCode = curso.courseCode,
                                courseName = curso.courseName,
                                title = s.datos.titulo,
                                content = s.datos.contenido,
                                priority = s.datos.prioridad,
                                allowComments = s.datos.permitirComentarios,
                                isPrivate = s.datos.privado,
                                receiverIds = elegidos.map { it.student_id },
                                receiverNames = elegidos.map { nombreCompleto(it) }
                            ),
                            borradorId = s.borradorId
                        )
                    }.onSuccess { enviado = true }
                }
            }
            resultado.onSuccess { clientUuid ->
                val destino = when (elegidos.size) {
                    0 -> "para ${alumnos(s.estudiantes.size)} de ${curso.codigoConGrupo}"
                    1 -> "solo para ${nombreCompleto(elegidos[0])}"
                    else -> "solo para ${alumnos(elegidos.size)}"
                }
                _eventos.send(FormEvento.Enviado(clientUuid, "Enviando anuncio $destino"))
            }.onFailure {
                Log.w(TAG, "No se pudo encolar el anuncio: ${it.message}")
                _ui.update { st -> st.copy(enviando = false) }
                _eventos.send(FormEvento.Error("No se pudo guardar el anuncio para enviarlo"))
            }
        }
    }

    // ---------------- Derivados ----------------

    private fun actualizar(cambio: (DatosAnuncio) -> DatosAnuncio) {
        _ui.update { it.copy(datos = cambio(it.datos)) }
        recalcular()
    }

    private fun recalcular() {
        _ui.update { s ->
            val errores = validar(s)
            s.copy(errores = errores, resumen = resumen(s, errores), textoBoton = textoBoton(s))
        }
    }

    private fun textoGuardado(millis: Long): String {
        val hora = Instant.ofEpochMilli(millis).atZone(FechaBackend.ZONA_LOCAL)
        return "Borrador guardado automáticamente · ${FechaAmigable.hora(hora)}"
    }

    private fun validar(s: FormUiState): Map<Campo, String> = buildMap {
        if (s.datos.cursoId == null) put(Campo.CURSO, "Elige el curso")
        // Con la lista ya cargada solo cuentan los elegidos que siguen matriculados (un borrador
        // antiguo puede traer a alguien que ya no está en el curso).
        val sinElegidos = s.datos.estudianteIds.isEmpty() || (!s.cargandoEstudiantes && s.seleccionados.isEmpty())
        if (s.datos.privado && sinElegidos) put(Campo.ESTUDIANTE, "Elige al menos un estudiante que recibirá el anuncio")
        if (s.datos.titulo.isBlank()) put(Campo.TITULO, "El título es obligatorio")
        if (s.datos.contenido.isBlank()) put(Campo.CONTENIDO, "Escribe el contenido del anuncio")
    }

    private fun resumen(s: FormUiState, errores: Map<Campo, String>): ResumenDestinatario {
        val curso = s.curso
        val elegidos = s.seleccionados
        if (s.intentoEnviar && errores.isNotEmpty()) {
            val falta = if (Campo.CURSO in errores || Campo.ESTUDIANTE in errores) "Falta elegir el destinatario" else "Faltan datos del anuncio"
            val n = errores.size
            return ResumenDestinatario(
                falta,
                "Completa ${if (n == 1) "el campo marcado" else "los $n campos marcados"} para poder ${if (s.datos.privado) "enviar" else "publicar"}.",
                ResumenDestinatario.Tono.ERROR
            )
        }
        return when {
            curso == null -> ResumenDestinatario(
                "Elige un curso", "Así verás quién recibirá el anuncio.", ResumenDestinatario.Tono.NEUTRO
            )
            s.datos.privado && elegidos.size == 1 -> ResumenDestinatario(
                "Lo recibirá solo: ${nombreCompleto(elegidos[0])}",
                "Ningún otro estudiante del curso lo verá.",
                ResumenDestinatario.Tono.PRIVADO
            )
            s.datos.privado && elegidos.isNotEmpty() -> ResumenDestinatario(
                "Lo recibirán ${alumnos(elegidos.size)}: ${Destinatarios.texto(elegidos.map { nombreCorto(it) })}",
                if (elegidos.size == s.estudiantes.size) "Elegiste a todo el curso: también podrías publicarlo como público."
                else "Solo ellos verán el anuncio y compartirán los comentarios contigo.",
                ResumenDestinatario.Tono.PRIVADO
            )
            s.datos.privado -> ResumenDestinatario(
                "Elige a los estudiantes",
                "Un anuncio privado lo reciben solo los estudiantes de ${curso.codigoConGrupo} que elijas (uno o varios).",
                ResumenDestinatario.Tono.PRIVADO
            )
            else -> ResumenDestinatario(
                if (s.cargandoEstudiantes) "Lo recibirán los estudiantes de ${curso.codigoConGrupo}"
                else "Lo recibirán los ${alumnos(s.estudiantes.size)} de ${curso.codigoConGrupo}",
                "Todos los matriculados lo verán en su muro.",
                ResumenDestinatario.Tono.PUBLICO
            )
        }
    }

    private fun textoBoton(s: FormUiState): String {
        val elegidos = s.seleccionados
        return when {
            s.datos.privado && elegidos.size == 1 -> "Enviar a ${nombreCorto(elegidos[0])}"
            s.datos.privado && elegidos.size > 1 -> "Enviar a ${alumnos(elegidos.size)}"
            s.datos.privado -> "Enviar anuncio privado"
            s.curso != null && !s.cargandoEstudiantes && s.estudiantes.isNotEmpty() -> "Publicar para ${alumnos(s.estudiantes.size)}"
            else -> "Publicar"
        }
    }

    companion object {
        const val ARG_CURSO = "cursoId"
        const val ARG_ESTUDIANTE = "estudianteId"
        const val ARG_BORRADOR = "borradorId"

        /** Orden alfabético en español (Á junto a A, Ñ después de N). */
        val ORDEN_ES: java.text.Collator = java.text.Collator.getInstance(java.util.Locale("es", "PE"))

        fun nombreCompleto(e: StudentEntity) = e.nombre
        fun nombreCorto(e: StudentEntity) =
            if (e.firstname.isBlank() && e.surname.isBlank()) e.email
            else "${e.firstname} ${e.surname.substringBefore(' ')}".trim()
        fun alumnos(n: Int) = if (n == 1) "1 estudiante" else "$n estudiantes"
    }
}
