package com.erns.alertauni.data.repository

import com.erns.alertauni.data.di.IoDispatcher
import com.erns.alertauni.data.local.MuroPostDao
import com.erns.alertauni.data.model.CommentEntity
import com.erns.alertauni.data.model.CommentRequest
import com.erns.alertauni.data.model.CommentResponse
import com.erns.alertauni.data.remote.CommentDataSource
import com.erns.alertauni.data.remote.ComentarioRealtime
import com.erns.alertauni.data.remote.EventoComentario
import com.erns.alertauni.data.remote.RealtimeDataSource
import com.erns.alertauni.domain.manager.DataStoreHelper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Los comentarios NO se guardan en Room: se piden al entrar a su pantalla y luego
 * llegan por realtime mientras está abierta (descarga mínima, 3.5).
 */
class CommentRepositoryImpl @Inject constructor(
    private val commentDataSource: CommentDataSource,
    private val realtime: RealtimeDataSource,
    private val muroDao: MuroPostDao,
    private val dataStoreHelper: DataStoreHelper,
    @IoDispatcher private val io: CoroutineDispatcher
) : CommentRepository {

    override suspend fun getComments(postId: Long): Result<List<CommentEntity>> = withContext(io) {
        // La base devolvía error con la lista vacía: «sin comentarios» es un resultado válido.
        runCatching {
            val miCorreo = dataStoreHelper.getEmail()
            commentDataSource.listar(postId).map { it.toEntity(miCorreo) }
        }
    }

    override suspend fun sendComment(postId: Long, content: String): Result<CommentEntity> =
        withContext(io) {
            runCatching {
                val creado = commentDataSource.enviar(
                    CommentRequest(post_id = postId.toString(), content = content, is_private = false)
                )
                creado.toEntity(dataStoreHelper.getEmail())
            }
        }

    override fun comentariosEnVivo(postId: Long): Flow<ComentarioEnVivo> =
        realtime.comentariosNuevos(postId).map { evento ->
            when (evento) {
                EventoComentario.Suscrito -> ComentarioEnVivo.Suscrito
                is EventoComentario.Nuevo -> ComentarioEnVivo.Nuevo(evento.comentario.toEntity(dataStoreHelper.getEmail()))
            }
        }

    override suspend fun actualizarConteo(postId: Long, total: Int) = withContext(io) {
        val cuenta = dataStoreHelper.getUserUid()
        if (cuenta.isNotBlank()) muroDao.actualizarConteoComentarios(cuenta, postId, total)
    }

    private fun CommentResponse.toEntity(miCorreo: String) = CommentEntity(
        id = id,
        postId = post_id,
        authorName = author_name,
        content = content,
        email = email,
        isMine = email.isNotBlank() && email.equals(miCorreo, ignoreCase = true),
        publishedDate = published_date
    )

    private fun ComentarioRealtime.toEntity(miCorreo: String) = CommentEntity(
        id = comment_id.toInt(),
        postId = post_id.toInt(),
        authorName = author_name.orEmpty(),
        content = content,
        email = email.orEmpty(),
        isMine = !email.isNullOrBlank() && email.equals(miCorreo, ignoreCase = true),
        publishedDate = created_at
    )
}
