package com.erns.alertauni.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Anuncio tal como lo entrega el servidor (vista posts_view / get_posts_fun).
 * Es un DTO de red: la app lo convierte a MuroPostEntity (Room) antes de mostrarlo.
 */
@Serializable
data class PostEntity(
    @SerialName("post_id") val id: Int,
    @SerialName("author_name") val authorName: String? = "",
    @SerialName("author_type") val authorType: Int,
    @SerialName("course_code") val courseCode: String,
    @SerialName("course_name") val courseName: String? = "",
    @SerialName("title") val title: String,
    @SerialName("content") val content: String,
    @SerialName("allow_comments") val allowComments: Boolean,
    @SerialName("count_comments") val countComments: Int,
    @SerialName("is_private") val isPrivate: Boolean,
    @SerialName("published") val date: String,
    @SerialName("receiver_private") val receiverPrivate: String? = "",
    // Parte 3
    @SerialName("course_catalog_id") val courseCatalogId: String = "",
    @SerialName("author_id") val authorId: String = "",
    @SerialName("receiver_name") val receiverName: String? = null,
    @SerialName("priority") val priority: Int = 2,
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("client_uuid") val clientUuid: String? = null
)
