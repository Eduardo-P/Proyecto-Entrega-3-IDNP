package com.erns.alertauni.data.remote

import com.erns.alertauni.common.callBackend
import com.erns.alertauni.data.model.AllowCommentsRequest
import com.erns.alertauni.data.model.ArchivePostRequest
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.model.PostIdRequest
import com.erns.alertauni.data.model.SupabaseSimpleResponse
import com.erns.alertauni.data.model.PostEntity
import com.erns.alertauni.data.model.PostsRequest
import com.erns.alertauni.data.model.PublishPostRequest
import com.erns.alertauni.data.model.PublishPostResponse
import com.erns.alertauni.data.model.SupabaseListResponse
import com.erns.alertauni.data.remote.api.ApiConstants
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import javax.inject.Inject

/** Llamadas de red de anuncios. Funciones suspend: no bloquean el hilo que las llama. */
class PostDataSource @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    /** Publica (idempotente por client_uuid). */
    suspend fun publish(request: PublishPostRequest): PublishPostResponse =
        supabaseClient.functions.callBackend(ApiConstants.ADD_POST_PUBLIC, request).body()

    /** Anuncios del usuario; con `since`, solo los creados después. */
    suspend fun fetchPosts(since: String? = null): List<PostEntity> =
        supabaseClient.functions.callBackend(ApiConstants.GET_POSTS, PostsRequest(since))
            .body<SupabaseListResponse<PostEntity>>().data

    /** Archiva o restaura (solo el autor). Devuelve la fila actualizada del muro. */
    suspend fun setArchived(postId: Long, archived: Boolean): PostEntity =
        supabaseClient.functions.callBackend(ApiConstants.ARCHIVE_POST, ArchivePostRequest(postId, archived))
            .body<SupabaseSimpleResponse<PostEntity>>().data

    /** Habilita o deshabilita comentarios (solo el autor). Devuelve la fila actualizada. */
    suspend fun setAllowComments(postId: Long, allow: Boolean): PostEntity =
        supabaseClient.functions.callBackend(ApiConstants.POST_COMMENTS, AllowCommentsRequest(postId, allow))
            .body<SupabaseSimpleResponse<PostEntity>>().data

    /** Un anuncio por id (llegada por realtime o notificación). */
    suspend fun fetchPost(postId: Long): PostEntity =
        supabaseClient.functions.callBackend(ApiConstants.GET_POST, PostIdRequest(postId))
            .body<SupabaseSimpleResponse<PostEntity>>().data

    suspend fun fetchCourseCatalog(): List<CatalogCourseEntity> =
        supabaseClient.functions.callBackend(ApiConstants.GET_COURSE_CATALOG)
            .body<SupabaseListResponse<CatalogCourseEntity>>().data
}
