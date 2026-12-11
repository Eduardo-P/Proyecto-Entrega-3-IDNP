package com.erns.alertauni.screen.post

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.common.FechaBackend
import com.erns.alertauni.data.local.MuroPostEntity
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.CommentEntity
import com.erns.alertauni.data.repository.ComentarioEnVivo
import com.erns.alertauni.data.repository.CommentRepository
import com.erns.alertauni.data.repository.PostRepository
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.erns.alertauni.domain.muro.FechaAmigable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlin.math.min

/** Límite del servidor (CHECK de comment.content y service-comment-add). */
const val MAX_COMENTARIO = 1000

/** Burbuja de chat ya formateada. `separador` = «Hoy», «Ayer»… cuando cambia el día. */
data class ComentarioUi(val comentario: CommentEntity, val hora: String, val separador: String?)

data class ComentariosUiState(
    val cargando: Boolean = true,
    val post: MuroPostEntity? = null,
    val fechaPost: String = "",
    val comentarios: List<ComentarioUi> = emptyList(),
    val esDocente: Boolean = false,
    /** Id del usuario: en un privado, el estudiante se ve como «ti» entre los destinatarios. */
    val miId: String = "",
    val enviando: Boolean = false,
    val error: String? = null
) {
    /** Comentarios cerrados: nadie escribe (tampoco el docente; decisión documentada). */
    val escrituraBloqueada: Boolean get() = post?.allowComments == false
    fun puedeEnviar(texto: String): Boolean = !escrituraBloqueada && !enviando && texto.isNotBlank()
}

/**
 * Comentarios de un anuncio.
 *  - Descarga inicial al entrar (y nunca antes: 3.5).
 *  - Luego, realtime de `comment` filtrado por post_id: los nuevos aparecen solos, abajo.
 *  - La lista se guarda por id: el comentario propio (respuesta del servidor) y su evento
 *    realtime tienen el mismo id, así que nunca se ve duplicado.
 */
@HiltViewModel
class PostCommentViewModel @Inject constructor(
    private val repository: CommentRepository,
    private val postRepository: PostRepository,
    savedStateHandle: SavedStateHandle,
    private val dataStoreHelper: DataStoreHelper
) : ViewModel() {
    private val TAG = "CommentViewModel"

    val postId: Long = savedStateHandle.get<String>("postId")?.toLongOrNull()
        ?: throw IllegalArgumentException("Posts ID is required")

    /** Comentarios por id (ordenados): evita duplicados entre descarga, envío y realtime. */
    private val _porId = MutableStateFlow<Map<Int, CommentEntity>>(emptyMap())
    private val _estado = MutableStateFlow(ComentariosUiState())

    private val _mensajes = Channel<String>(Channel.BUFFERED)
    val mensajes: Flow<String> = _mensajes.receiveAsFlow()

    private var cargadoUnaVez = false

    /**
     * Suscripción realtime. Se reintenta si el canal cae; cada vez que vuelve a quedar
     * suscrito (salvo la primera) se vuelve a pedir la lista para no perder lo que llegó
     * mientras no había conexión.
     */
    private val enVivo: Flow<ComentarioEnVivo> = repository.comentariosEnVivo(postId)
        .retryWhen { e, intento ->
            val espera = 2_000L shl min(intento.toInt(), 4)
            Log.w(TAG, "Realtime de comentarios sin conexión (${e.message}); reintento en ${espera / 1000} s")
            delay(espera)
            true
        }

    // Igual que el muro: el canal vive dentro del Flow que observa la pantalla. Se libera
    // al salir (el ViewModel se destruye y cancela viewModelScope) o 5 s después de pasar
    // a segundo plano (collectAsStateWithLifecycle deja de observar).
    val ui: StateFlow<ComentariosUiState> = channelFlow {
        launch {
            enVivo.collect { evento ->
                when (evento) {
                    // Al (re)conectar se vuelve a pedir la lista: si ya estaba, recupera lo que
                    // llegó sin canal; si la primera carga falló (se entró sin red), la pantalla
                    // sale sola del error en vez de esperar a que el usuario pulse Reintentar.
                    ComentarioEnVivo.Suscrito ->
                        if (cargadoUnaVez || _estado.value.error != null) cargar()
                    is ComentarioEnVivo.Nuevo -> {
                        Log.d(TAG, "Realtime: comentario ${evento.comentario.id} recibido")
                        agregar(listOf(evento.comentario))
                    }
                }
            }
        }
        combine(_estado, _porId, postRepository.observarPost(postId)) { estado, porId, post ->
            val ahora = ZonedDateTime.now(FechaBackend.ZONA_LOCAL)
            estado.copy(
                post = post,
                fechaPost = post?.let { FechaAmigable.formatear(FechaBackend.parse(it.published), ahora) } ?: "",
                comentarios = formatear(porId.values.toList(), ahora)
            )
        }.collect { send(it) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ComentariosUiState())

    init {
        viewModelScope.launch {
            _estado.update {
                it.copy(
                    esDocente = dataStoreHelper.getUserType() != "STUDENT",
                    miId = dataStoreHelper.getUserUid()
                )
            }
        }
        // Si se abrió sin pasar por el muro (p. ej. desde una notificación), trae el anuncio.
        viewModelScope.launch { postRepository.actualizarPost(postId, soloSiFalta = true) }
        cargar()
    }

    fun cargar() {
        viewModelScope.launch {
            if (!cargadoUnaVez) _estado.update { it.copy(cargando = true, error = null) }
            repository.getComments(postId)
                .onSuccess { lista ->
                    cargadoUnaVez = true
                    _estado.update { it.copy(cargando = false, error = null) }
                    agregar(lista)
                }
                .onFailure {
                    Log.d(TAG, "Error al cargar comentarios: ${it.message}")
                    if (!cargadoUnaVez) {
                        _estado.update { s -> s.copy(cargando = false, error = "No se pudieron cargar los comentarios") }
                    }
                }
        }
    }

    /**
     * Texto de la entrada como estado de Compose (síncrono), no dentro del StateFlow combinado:
     * con el viaje combine → stateIn el TextField recibía valores atrasados y, al escribir rápido,
     * se perdían o desordenaban letras («Gracias profesor» llegó como «Graciaprofesor»).
     */
    var texto by mutableStateOf("")
        private set

    /** Recorta al límite del servidor: nunca se intenta enviar algo que se rechazará. */
    fun onTexto(nuevo: String) { texto = nuevo.take(MAX_COMENTARIO) }

    fun enviar() {
        val s = ui.value
        val contenido = texto.trim()
        if (!s.puedeEnviar(texto) || contenido.isEmpty()) return
        _estado.update { it.copy(enviando = true) }
        viewModelScope.launch {
            repository.sendComment(postId, contenido)
                .onSuccess { creado ->
                    // El texto se borra solo cuando el servidor confirmó: si falla, no se pierde.
                    texto = ""
                    _estado.update { it.copy(enviando = false) }
                    agregar(listOf(creado))
                }
                .onFailure { e ->
                    _estado.update { it.copy(enviando = false) }
                    if (e is BackendException && e.errorData.code == "COMMENTS_DISABLED") {
                        // Se cerraron mientras escribía: se actualiza el anuncio y se bloquea la entrada.
                        postRepository.actualizarPost(postId)
                        _mensajes.send("Los comentarios de este anuncio se cerraron")
                    } else {
                        Log.d(TAG, "No se pudo enviar: ${e.message}")
                        // BackendException = el servidor respondió y lo rechazó: no es la red.
                        _mensajes.send(
                            if (e is BackendException) "El servidor rechazó el comentario. Revísalo e inténtalo de nuevo."
                            else "No se pudo enviar el comentario. Revisa tu conexión."
                        )
                    }
                }
        }
    }

    /** Solo el docente: vuelve a abrir la escritura desde el propio aviso (mq20). */
    fun alternarComentarios() {
        val post = ui.value.post ?: return
        val habilitar = !post.allowComments
        viewModelScope.launch {
            postRepository.setComentariosHabilitados(postId, habilitar)
                .onSuccess { _mensajes.send(if (habilitar) "Comentarios habilitados" else "Comentarios deshabilitados") }
                .onFailure { _mensajes.send("No se pudo cambiar el estado de los comentarios") }
        }
    }

    private suspend fun agregar(nuevos: List<CommentEntity>) {
        _porId.update { actual -> actual + nuevos.associateBy { it.id } }
        // El muro muestra «N comentarios»: se ajusta con lo que hay realmente.
        repository.actualizarConteo(postId, _porId.value.size)
    }

    /** Orden cronológico por id (identidad creciente del servidor): el más nuevo, abajo. */
    private fun formatear(lista: List<CommentEntity>, ahora: ZonedDateTime): List<ComentarioUi> {
        var diaAnterior: String? = null
        return lista.sortedBy { it.id }.map { c ->
            val fecha = FechaBackend.parse(c.publishedDate)
            val dia = FechaAmigable.dia(fecha, ahora)
            val separador = if (dia != diaAnterior) dia else null
            diaAnterior = dia
            ComentarioUi(c, fecha?.let { FechaAmigable.hora(it) } ?: "", separador)
        }
    }
}
