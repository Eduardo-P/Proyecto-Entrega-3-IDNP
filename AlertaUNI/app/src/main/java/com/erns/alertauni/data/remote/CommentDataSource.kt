package com.erns.alertauni.data.remote

import com.erns.alertauni.common.callBackend
import com.erns.alertauni.data.model.CommentDto
import com.erns.alertauni.data.model.CommentRequest
import com.erns.alertauni.data.model.CommentResponse
import com.erns.alertauni.data.model.SupabaseListResponse
import com.erns.alertauni.data.model.SupabaseSimpleResponse
import com.erns.alertauni.data.remote.api.ApiConstants
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import javax.inject.Inject

class CommentDataSource @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    /** Publica y devuelve el comentario creado (con su id, para no duplicarlo con el evento realtime). */
    suspend fun enviar(request: CommentRequest): CommentResponse =
        supabaseClient.functions.callBackend(ApiConstants.ADD_COMMENT, request)
            .body<SupabaseSimpleResponse<CommentResponse>>().data

    /** Comentarios de un anuncio en orden cronológico (el servidor ordena). */
    suspend fun listar(postId: Long): List<CommentResponse> =
        supabaseClient.functions.callBackend(ApiConstants.GET_COMMENTS, CommentDto(post_id = postId.toInt()))
            .body<SupabaseListResponse<CommentResponse>>().data
}
