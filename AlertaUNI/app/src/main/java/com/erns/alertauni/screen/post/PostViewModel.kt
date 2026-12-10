package com.erns.alertauni.screen.post

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.common.FechaBackend
import com.erns.alertauni.data.di.DefaultDispatcher
import com.erns.alertauni.data.local.MuroPostEntity
import com.erns.alertauni.data.local.PendingPostEntity
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.Prioridad
import com.erns.alertauni.data.model.CourseCatalogRequest
import com.erns.alertauni.data.repository.ContactRepository
import com.erns.alertauni.data.repository.DraftRepository
import com.erns.alertauni.data.repository.PostRepository
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.erns.alertauni.domain.muro.FechaAmigable
import com.erns.alertauni.domain.muro.FiltroMuro
import com.erns.alertauni.domain.muro.GrupoFecha
import com.erns.alertauni.domain.muro.TextoBusqueda
import com.erns.alertauni.domain.muro.filtrar
import com.erns.alertauni.domain.muro.isArchived
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import javax.inject.Inject

/** Anuncio listo para mostrar: textos calculados aquí, no en la interfaz. */
data class AnuncioUi(
    val post: MuroPostEntity,
    val fecha: String,
    val fechaArchivado: String?,
    val coincidenciasTitulo: List<IntRange>,
    val coincidenciasContenido: List<IntRange>
)

data class GrupoAnuncios(val grupo: GrupoFecha?, val anuncios: List<AnuncioUi>)

sealed interface MuroUiState {
    data object Cargando : MuroUiState
    data class Error(val mensaje: String) : MuroUiState
    /** El usuario todavía no tiene anuncios publicados (puede tener pendientes). */
    data class MuroVacio(val pendientes: List<PendingPostEntity>) : MuroUiState
    data class SinResultados(
        val titulo: String,
        val detalle: String,
        val puedeQuitarFiltros: Boolean,
        val puedeBuscarEnArchivados: Boolean
    ) : MuroUiState
    data class Contenido(
        /** Enviados sin confirmar: sección propia arriba (solo en el muro principal). */
        val pendientes: List<PendingPostEntity>,
        val grupos: List<GrupoAnuncios>,
        /** «2 resultados para «práctica» en IDNP», o null si no hay búsqueda ni filtros. */
        val resumen: String?,
        val avisoArchivados: String?
    ) : MuroUiState
}

sealed interface MuroEvento {
    data class Archivado(val post: MuroPostEntity) : MuroEvento
    data class Mensaje(val texto: String) : MuroEvento
}

/**
 * Muro (portado de la Parte 2 y adaptado). Diferencias clave con la Parte 2:
 *  - la lista NO viene de la respuesta de red sino de Room (Flow): descargas, envíos
 *    confirmados por WorkManager y acciones de gestión escriben en Room y el muro se
 *    actualiza solo;
 *  - archivar y habilitar/deshabilitar comentarios llaman al backend real
 *    (service-post-archive / service-post-comments); antes se simulaban en el teléfono.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class PostViewModel @Inject constructor(
    private val repository: PostRepository,
    private val dataStoreHelper: DataStoreHelper,
    draftRepository: DraftRepository,
    private val contactRepository: ContactRepository,
    @DefaultDispatcher private val default: CoroutineDispatcher
) : ViewModel() {
    private val TAG = "PostViewModel"

    /** Estado de la descarga (la lista en sí siempre es la de Room). */
    private sealed interface Sync {
        data object Cargando : Sync
        data object Listo : Sync
        data class Error(val mensaje: String) : Sync
    }

    private val _sync = MutableStateFlow<Sync>(Sync.Cargando)

    /** Filtro inmediato (lo que muestran el campo de texto y los chips). */
    private val _filtro = MutableStateFlow(FiltroMuro())
    val filtro: StateFlow<FiltroMuro> = _filtro.asStateFlow()

    /** El texto se aplica con debounce para no filtrar en cada pulsación. */
    private val textoAplicado: Flow<String> =
        _filtro.map { it.texto }.distinctUntilChanged().debounce(250).onStart { emit("") }

    /** Anuncio a resaltar: client_uuid del recién enviado (pendiente → publicado). */
    private val _resaltado = MutableStateFlow<String?>(null)
    val resaltado: StateFlow<String?> = _resaltado.asStateFlow()

    val borradores: StateFlow<Int> = draftRepository.contarBorradores()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    /** Docente (gestiona sus anuncios) o estudiante (solo lee). */
    private val _esDocente = MutableStateFlow(true)
    val esDocente: StateFlow<Boolean> = _esDocente.asStateFlow()

    private val muro = repository.observarMuro()
    private val pendientes = repository.observarPendientes()

    val cursos: StateFlow<List<String>> = muro
        .map { lista -> lista.map { it.courseCode }.distinct().sorted() }
        .flowOn(default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // combine: cualquier cambio en Room (nuevo anuncio, envío confirmado, archivado),
    // en los filtros o en la descarga recalcula el estado. flowOn(Default): filtrar,
    // buscar sin tildes y agrupar por fecha es trabajo de CPU, fuera del hilo principal.
    private val estado: Flow<MuroUiState> =
        combine(muro, pendientes, _sync, _filtro, textoAplicado) { posts, pend, sync, filtro, texto ->
            construirEstado(posts, pend, sync, filtro.copy(texto = texto))
        }.flowOn(default)

    /**
     * Tiempo real del muro (3.1). Cada evento se guarda en Room y la lista se actualiza
     * sola por el Flow de Room; aquí solo se mantiene viva la suscripción. Si el canal
     * cae (sin red), se reintenta con espera creciente: 2, 4, 8, 16 y 32 s.
     */
    private val enVivo: Flow<Any> = repository.muroEnVivo()
        .retryWhen { e, intento ->
            val espera = 2_000L shl min(intento.toInt(), 4)
            Log.w(TAG, "Realtime del muro sin conexión (${e.message}); reintento en ${espera / 1000} s")
            delay(espera)
            true
        }

    // La suscripción realtime va DENTRO del Flow que observa la pantalla: con
    // WhileSubscribed(5 s) + collectAsStateWithLifecycle, el canal existe solo mientras
    // el muro está visible (y 5 s más, para no reabrirlo al rotar). Al salir del muro o
    // pasar la app a segundo plano se cancela y RealtimeDataSource hace removeChannel.
    val uiState: StateFlow<MuroUiState> = channelFlow {
        launch { enVivo.collect {} }
        estado.collect { send(it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MuroUiState.Cargando)

    private val _eventos = Channel<MuroEvento>(Channel.BUFFERED)
    val eventos: Flow<MuroEvento> = _eventos.receiveAsFlow()

    init {
        viewModelScope.launch {
            _username.value = dataStoreHelper.getFirstname() + " " + dataStoreHelper.getSurname()
            _esDocente.value = dataStoreHelper.getUserType() != "STUDENT"
        }
        recargar()
        // Si quedaron pendientes de una sesión anterior, vuelven a la cola de WorkManager.
        viewModelScope.launch { repository.reanudarPendientes() }
    }

    // ---------------- Carga ----------------

    /** Descarga tras el login (y al pulsar Reintentar). Sin red se muestra lo guardado en Room. */
    fun recargar() {
        viewModelScope.launch {
            if (_sync.value !is Sync.Listo) _sync.value = Sync.Cargando
            repository.refrescar()
                .onSuccess {
                    _sync.value = Sync.Listo
                    if (dataStoreHelper.getUserType() != "STUDENT") precargarCatalogo()
                }
                .onFailure { e ->
                    val detalle = if (e is BackendException) "${e.errorData.code} -> ${e.errorData.message}" else e.message
                    Log.d(TAG, "No se pudo actualizar el muro: $detalle")
                    _sync.value = Sync.Error("No se pudo conectar con el servidor. Revisa tu conexión e inténtalo de nuevo.")
                }
        }
    }

    /**
     * Guarda en el teléfono los cursos del docente y sus estudiantes (los repositorios
     * los cachean al descargarlos), para que el formulario funcione sin conexión.
     */
    private suspend fun precargarCatalogo() {
        repository.getCourseCatalog().onSuccess { cursos ->
            // En paralelo (async + awaitAll): un curso no espera a otro.
            coroutineScope {
                cursos.map { async { contactRepository.getStudentsByCourse(CourseCatalogRequest(it.id)) } }.awaitAll()
            }
        }
    }

    /** Vuelta del formulario: se limpian los filtros y se resalta lo recién enviado. */
    fun onEnviado(clientUuid: String, mensaje: String) {
        _filtro.value = FiltroMuro()
        _resaltado.value = clientUuid
        viewModelScope.launch { _eventos.send(MuroEvento.Mensaje(mensaje)) }
    }

    fun quitarResaltado() {
        _resaltado.value = null
    }

    // ---------------- Búsqueda y filtros ----------------

    fun onTexto(texto: String) = _filtro.update { it.copy(texto = texto) }
    fun onCurso(curso: String?) = _filtro.update { it.copy(curso = curso) }
    fun onTipo(privado: Boolean?) = _filtro.update { it.copy(privado = privado) }
    fun onPrioridad(prioridad: Int?) = _filtro.update { it.copy(prioridad = prioridad) }
    fun onArchivados(ver: Boolean) = _filtro.update { it.copy(archivados = ver) }
    fun quitarFiltros() = _filtro.update { it.limpio() }
    fun buscarEnArchivados() = _filtro.update { FiltroMuro(texto = it.texto, archivados = true) }

    // ---------------- Gestión (backend real) ----------------

    /** Archiva sin diálogo; el snackbar ofrece «Deshacer» (que restaura en el servidor). */
    fun archivar(post: MuroPostEntity) {
        viewModelScope.launch {
            repository.setArchivado(post.postId, true)
                .onSuccess { _eventos.send(MuroEvento.Archivado(post)) }
                .onFailure { avisarFallo("No se pudo archivar el anuncio", it) }
        }
    }

    fun restaurar(post: MuroPostEntity) {
        viewModelScope.launch {
            repository.setArchivado(post.postId, false)
                .onSuccess { _eventos.send(MuroEvento.Mensaje("«${post.title}» volvió al muro")) }
                .onFailure { avisarFallo("No se pudo restaurar el anuncio", it) }
        }
    }

    fun alternarComentarios(post: MuroPostEntity) {
        val habilitar = !post.allowComments
        viewModelScope.launch {
            repository.setComentariosHabilitados(post.postId, habilitar)
                .onSuccess {
                    _eventos.send(MuroEvento.Mensaje(if (habilitar) "Comentarios habilitados" else "Comentarios deshabilitados"))
                }
                .onFailure { avisarFallo("No se pudo cambiar el estado de los comentarios", it) }
        }
    }

    fun reintentarPendiente(clientUuid: String) {
        viewModelScope.launch { repository.reintentarPendiente(clientUuid) }
    }

    fun descartarPendiente(clientUuid: String) {
        viewModelScope.launch {
            repository.descartarPendiente(clientUuid)
            _eventos.send(MuroEvento.Mensaje("Anuncio descartado: no se enviará"))
        }
    }

    private suspend fun avisarFallo(mensaje: String, e: Throwable) {
        Log.d(TAG, "$mensaje: ${e.message}")
        val sinRed = e !is BackendException
        _eventos.send(MuroEvento.Mensaje(if (sinRed) "$mensaje: sin conexión" else mensaje))
    }

    // ---------------- Construcción del estado (Dispatchers.Default) ----------------

    private fun construirEstado(
        datos: List<MuroPostEntity>,
        pend: List<PendingPostEntity>,
        sync: Sync,
        filtro: FiltroMuro
    ): MuroUiState {
        // Sin nada en Room: depende de la descarga (cargando / error / de verdad vacío).
        if (datos.isEmpty() && pend.isEmpty()) {
            return when (sync) {
                Sync.Cargando -> MuroUiState.Cargando
                is Sync.Error -> MuroUiState.Error(sync.mensaje)
                Sync.Listo -> MuroUiState.MuroVacio(emptyList())
            }
        }
        val ahora = FechaBackend.ahoraLocal()
        val activos = datos.count { !it.isArchived }
        val archivados = datos.count { it.isArchived }
        val pendientesVisibles = if (filtro.archivados) emptyList() else pend

        if (!filtro.archivados && activos == 0 && !filtro.tieneCriterios) {
            return MuroUiState.MuroVacio(pendientesVisibles)
        }

        // Room ya entrega la lista ordenada por fecha desc (más recientes primero).
        val visibles = datos.filtrar(filtro)
        if (visibles.isEmpty() && pendientesVisibles.isEmpty()) return sinResultados(filtro, archivados)

        val anuncios = visibles.map { p ->
            val fecha = FechaBackend.deMillis(p.createdAtMillis) ?: FechaBackend.parse(p.published)
            AnuncioUi(
                post = p,
                fecha = FechaAmigable.formatear(fecha, ahora),
                fechaArchivado = p.archivedAt?.let { "Archivado el " + FechaAmigable.corta(FechaBackend.parse(it), ahora) },
                coincidenciasTitulo = TextoBusqueda.coincidencias(p.title, filtro.texto),
                coincidenciasContenido = TextoBusqueda.coincidencias(p.content, filtro.texto)
            ) to fecha
        }
        val grupos = if (filtro.archivados) {
            listOf(GrupoAnuncios(null, anuncios.map { it.first }))
        } else {
            anuncios.groupBy { FechaAmigable.grupo(it.second, ahora) }
                .toSortedMap()
                .map { (g, lista) -> GrupoAnuncios(g, lista.map { it.first }) }
        }
        return MuroUiState.Contenido(
            pendientes = pendientesVisibles,
            grupos = grupos,
            resumen = if (filtro.tieneCriterios) resumen(visibles.size, filtro) else null,
            avisoArchivados = if (filtro.archivados) {
                if (archivados == 1) "1 anuncio archivado · no aparece en el muro principal"
                else "$archivados anuncios archivados · no aparecen en el muro principal"
            } else null
        )
    }

    private fun sinResultados(f: FiltroMuro, archivados: Int): MuroUiState {
        val texto = f.texto.trim()
        return when {
            f.archivados && !f.tieneCriterios -> MuroUiState.SinResultados(
                titulo = "No hay anuncios archivados",
                detalle = "Los anuncios que archives desde el menú ⋮ aparecerán aquí.",
                puedeQuitarFiltros = false, puedeBuscarEnArchivados = false
            )
            else -> MuroUiState.SinResultados(
                titulo = if (texto.isNotEmpty()) "Sin resultados para «$texto»" else "Ningún anuncio coincide con los filtros",
                detalle = buildString {
                    append("No hay anuncios")
                    descripcionFiltros(f)?.let { append(" $it") }
                    if (texto.isNotEmpty()) append(" que contengan ese texto")
                    append(". Prueba otra palabra o quita filtros.")
                },
                puedeQuitarFiltros = true,
                puedeBuscarEnArchivados = !f.archivados && archivados > 0
            )
        }
    }

    private fun resumen(n: Int, f: FiltroMuro): String = buildString {
        append(if (n == 1) "1 resultado" else "$n resultados")
        if (f.texto.isNotBlank()) append(" para «${f.texto.trim()}»")
        descripcionFiltros(f)?.let { append(" · $it") }
    }

    private fun descripcionFiltros(f: FiltroMuro): String? = listOfNotNull(
        f.curso?.let { "en $it" },
        f.privado?.let { if (it) "privados" else "públicos" },
        f.prioridad?.let { "de prioridad ${Prioridad.etiqueta(it)}" }
    ).takeIf { it.isNotEmpty() }?.joinToString(" ")
}
