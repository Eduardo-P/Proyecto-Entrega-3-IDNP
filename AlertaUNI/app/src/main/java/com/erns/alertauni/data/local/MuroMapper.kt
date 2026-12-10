package com.erns.alertauni.data.local

import com.erns.alertauni.data.model.PostEntity
import java.time.OffsetDateTime

/** Convierte el anuncio del servidor a la fila de Room de una cuenta. */
fun PostEntity.toMuro(cuenta: String): MuroPostEntity = MuroPostEntity(
    cuenta = cuenta,
    postId = id.toLong(),
    courseCatalogId = courseCatalogId,
    courseCode = courseCode,
    courseName = courseName.orEmpty(),
    authorId = authorId,
    authorName = authorName.orEmpty(),
    title = title,
    content = content,
    allowComments = allowComments,
    countComments = countComments,
    isPrivate = isPrivate,
    receiverIds = receivers.map { it.studentId },
    receiverNames = receivers.map { it.name },
    priority = priority,
    archivedAt = archivedAt,
    createdAtMillis = isoAMillis(createdAt),
    published = date,
    clientUuid = clientUuid
)

/** created_at de Postgres ("2026-12-09T22:10:00.123456+00:00") → epoch ms. */
fun isoAMillis(iso: String): Long =
    runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrDefault(0L)
