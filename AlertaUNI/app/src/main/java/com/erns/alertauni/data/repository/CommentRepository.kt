package com.erns.alertauni.data.repository

import com.erns.alertauni.data.model.CommentEntity
import kotlinx.coroutines.flow.Flow

/** Evento de la pantalla de comentarios en vivo. */
sealed interface ComentarioEnVivo {
    /** Canal suscrito (también tras reconectar): conviene volver a pedir la lista. */
    data object Suscrito : ComentarioEnVivo
    data class Nuevo(val comentario: CommentEntity) : ComentarioEnVivo
}

interface CommentRepository {
    /** Descarga inicial: solo cuando el usuario entra a los comentarios de ESE anuncio (3.5). */
    suspend fun getComments(postId: Long): Result<List<CommentEntity>>

    /** Publica y devuelve el comentario creado por el servidor. */
    suspend fun sendComment(postId: Long, content: String): Result<CommentEntity>

    /** Comentarios nuevos del anuncio en tiempo real; al cancelar el Flow se libera el canal. */
    fun comentariosEnVivo(postId: Long): Flow<ComentarioEnVivo>

    /** Ajusta el contador de comentarios del anuncio en el muro local. */
    suspend fun actualizarConteo(postId: Long, total: Int)
}
