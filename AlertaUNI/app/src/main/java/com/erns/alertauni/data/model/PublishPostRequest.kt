package com.erns.alertauni.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Cuerpo de service-post-add. `client_uuid` hace idempotente el envío. */
@Serializable
data class PublishPostRequest(
    @SerialName("client_uuid") val clientUuid: String,
    @SerialName("course_catalog_id") val courseCatalogId: String,
    @SerialName("title") val title: String,
    @SerialName("content") val content: String,
    @SerialName("priority") val priority: Int,
    @SerialName("allow_comments") val allowComments: Boolean,
    @SerialName("is_private") val isPrivate: Boolean,
    /** Estudiantes de un anuncio privado (uno o varios); vacío si es público. */
    @SerialName("receivers") val receivers: List<String> = emptyList()
)

/** Respuesta de service-post-add: `duplicate = true` si ya existía (reintento). */
@Serializable
data class PublishPostResponse(
    @SerialName("success") val success: Boolean,
    @SerialName("duplicate") val duplicate: Boolean = false,
    @SerialName("data") val data: PostEntity
)

/** Cuerpo de service-posts: `since` (ISO-8601) para descarga incremental. */
@Serializable
data class ArchivePostRequest(
    @SerialName("post_id") val postId: Long,
    @SerialName("archived") val archived: Boolean
)

@Serializable
data class AllowCommentsRequest(
    @SerialName("post_id") val postId: Long,
    @SerialName("allow_comments") val allowComments: Boolean
)

@Serializable
data class PostIdRequest(@SerialName("post_id") val postId: Long)

@Serializable
data class PostsRequest(
    @SerialName("since") val since: String? = null
)
