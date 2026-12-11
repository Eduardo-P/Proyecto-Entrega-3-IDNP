package com.erns.alertauni.data.remote

import android.util.Log
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import javax.inject.Inject
import javax.inject.Singleton

/** Columnas de `public.post` que llegan en un evento realtime (fila cruda, sin vistas). */
@Serializable
data class PostRealtime(
    val post_id: Long,
    val title: String = "",
    val content: String = "",
    val priority: Int = 2,
    val allow_comments: Boolean = true,
    val archived_at: String? = null
)

/** Solo el anuncio al que pertenece un comentario (para el contador del muro). */
@Serializable
data class ComentarioDePost(val post_id: Long)

/** Columnas de `public.comment`: traen autor y correo, no hace falta pedir nada más. */
@Serializable
data class ComentarioRealtime(
    val comment_id: Long,
    val post_id: Long,
    val author_name: String? = null,
    val email: String? = null,
    val content: String,
    val created_at: String
)

sealed interface CambioPost {
    /** El canal quedó suscrito (también tras reconectar): momento de ponerse al día. */
    data object Suscrito : CambioPost
    data class Nuevo(val postId: Long) : CambioPost
    data class Actualizado(val post: PostRealtime) : CambioPost
    /** Alguien comentó un anuncio visible: cambia su contador en el muro. */
    data class Comentado(val postId: Long) : CambioPost
}

sealed interface EventoComentario {
    data object Suscrito : EventoComentario
    data class Nuevo(val comentario: ComentarioRealtime) : EventoComentario
}

/**
 * Suscripciones Supabase Realtime (Postgres Changes).
 *
 * Privacidad: no se filtra en el cliente. Al unirse al canal, supabase-kt envía el JWT
 * de la sesión y Realtime evalúa la política RLS SELECT de cada fila para ESE usuario
 * antes de entregar el evento: un estudiante nunca recibe privados ajenos.
 *
 * Ciclo de vida: cada función devuelve un Flow frío. El canal se crea al empezar a
 * recolectar y se libera con `removeChannel` en el `finally` cuando el recolector se
 * cancela (el usuario sale de la pantalla, la app pasa a segundo plano o se destruye el
 * ViewModel). Así es imposible olvidar la desuscripción.
 */
@Singleton
class RealtimeDataSource @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    /**
     * Inserciones y cambios de anuncios visibles para el usuario (la RLS decide cuáles),
     * más los comentarios nuevos de esos anuncios: el muro muestra «N comentarios» y sin
     * este evento el número quedaba viejo mientras la app seguía abierta.
     */
    fun cambiosDePosts(): Flow<CambioPost> = canal("muro", CambioPost.Suscrito) { canal ->
        merge(
            canal.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "post" }
                .map { CambioPost.Nuevo(it.decodeRecord<PostRealtime>().post_id) },
            canal.postgresChangeFlow<PostgresAction.Update>(schema = "public") { table = "post" }
                .map { CambioPost.Actualizado(it.decodeRecord<PostRealtime>()) },
            canal.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "comment" }
                .map { CambioPost.Comentado(it.decodeRecord<ComentarioDePost>().post_id) }
        )
    }

    /** Comentarios nuevos de UN anuncio (filtro post_id=eq.X en el servidor). */
    fun comentariosNuevos(postId: Long): Flow<EventoComentario> =
        canal("comentarios-$postId", EventoComentario.Suscrito) { canal ->
            canal.postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                table = "comment"
                filter("post_id", FilterOperator.EQ, postId)
            }.map { EventoComentario.Nuevo(it.decodeRecord<ComentarioRealtime>()) }
        }

    private fun <T> canal(nombre: String, suscrito: T, eventos: (RealtimeChannel) -> Flow<T>): Flow<T> =
        channelFlow {
            val canal = supabaseClient.channel(nombre)
            // postgresChangeFlow debe declararse ANTES de subscribe (va en el mensaje de unión).
            val flujo = eventos(canal)
            launch { flujo.collect { send(it) } }
            try {
                // Si el servidor no confirma (sin red, token inválido) se lanza excepción
                // y el que recolecta decide reintentar; nunca se queda colgado.
                // withTimeoutOrNull y no withTimeout: TimeoutCancellationException es una
                // CancellationException y terminaría el Flow en silencio, sin reintento.
                withTimeoutOrNull(TIEMPO_SUSCRIPCION_MS) { canal.subscribe(blockUntilSubscribed = true) }
                    ?: throw IllegalStateException("El canal '$nombre' no confirmó la suscripción")
                Log.d(TAG, "Canal '$nombre' suscrito")
                send(suscrito)
                awaitCancellation()
            } finally {
                // NonCancellable: la corrutina ya está cancelada; sin esto removeChannel
                // (que es suspend) no llegaría a ejecutarse.
                withContext(NonCancellable) {
                    runCatching { supabaseClient.realtime.removeChannel(canal) }
                    Log.d(TAG, "Canal '$nombre' liberado (removeChannel)")
                }
            }
        }

    private companion object {
        const val TAG = "Realtime"
        const val TIEMPO_SUSCRIPCION_MS = 15_000L
    }
}
