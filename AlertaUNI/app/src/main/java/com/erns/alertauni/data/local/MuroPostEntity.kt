package com.erns.alertauni.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Copia local de un anuncio YA PUBLICADO (confirmado por el servidor).
 * Room es la fuente única de verdad del muro: la UI observa esta tabla y
 * el repositorio la alimenta con lo que descarga y con los eventos realtime.
 *
 * `cuenta` = uid de Supabase de la sesión: la misma fila de anuncio puede
 * existir para dos cuentas que usan el mismo teléfono, y cada una ve solo
 * la suya (PK compuesta y todas las consultas filtran por cuenta).
 */
@Entity(
    tableName = "muro_post",
    primaryKeys = ["cuenta", "postId"],
    indices = [Index(value = ["cuenta", "createdAtMillis"])]
)
data class MuroPostEntity(
    val cuenta: String,
    val postId: Long,
    val courseCatalogId: String,
    val courseCode: String,
    val courseName: String,
    val authorId: String,
    val authorName: String,
    val title: String,
    val content: String,
    val allowComments: Boolean,
    val countComments: Int,
    val isPrivate: Boolean,
    /** Estudiantes destinatarios de un privado (uno o varios); vacío si es público. */
    val receiverIds: List<String> = emptyList(),
    val receiverNames: List<String> = emptyList(),
    /** 1 alta, 2 media, 3 baja. */
    val priority: Int,
    /** ISO-8601; null = activo. */
    val archivedAt: String?,
    /** created_at del servidor en milisegundos: orden del muro. */
    val createdAtMillis: Long,
    /** Texto de fecha que entrega el servidor ("published"). */
    val published: String,
    val clientUuid: String?
)

@Dao
interface MuroPostDao {

    /** Muro de la cuenta, más recientes primero. Room vuelve a emitir con cada cambio. */
    @Query("SELECT * FROM muro_post WHERE cuenta = :cuenta ORDER BY createdAtMillis DESC, postId DESC")
    fun observar(cuenta: String): Flow<List<MuroPostEntity>>

    @Query("SELECT * FROM muro_post WHERE cuenta = :cuenta AND postId = :postId")
    suspend fun obtener(cuenta: String, postId: Long): MuroPostEntity?

    @Query("SELECT * FROM muro_post WHERE cuenta = :cuenta AND postId = :postId")
    fun observarUno(cuenta: String, postId: Long): Flow<MuroPostEntity?>

    @Query("SELECT MAX(createdAtMillis) FROM muro_post WHERE cuenta = :cuenta")
    suspend fun ultimoCreado(cuenta: String): Long?

    @Upsert
    suspend fun upsert(posts: List<MuroPostEntity>)

    @Upsert
    suspend fun upsert(post: MuroPostEntity)

    @Query("DELETE FROM muro_post WHERE cuenta = :cuenta AND postId NOT IN (:conservar)")
    suspend fun borrarExcepto(cuenta: String, conservar: List<Long>)

    @Query("DELETE FROM muro_post WHERE cuenta = :cuenta")
    suspend fun borrarCuenta(cuenta: String)

    @Query("DELETE FROM muro_post WHERE cuenta = :cuenta AND postId = :postId")
    suspend fun borrar(cuenta: String, postId: Long)

    /** El contador de comentarios no es una columna de post: se ajusta al ver los comentarios. */
    @Query("UPDATE muro_post SET countComments = :total WHERE cuenta = :cuenta AND postId = :postId")
    suspend fun actualizarConteoComentarios(cuenta: String, postId: Long, total: Int)

    /**
     * Descarga completa: deja en Room exactamente lo que devolvió el servidor
     * para esa cuenta (agrega nuevos, actualiza cambios y quita lo que ya no
     * es visible, p. ej. archivado para un estudiante). Atómico: la UI nunca
     * ve el muro a medio reemplazar.
     */
    @Transaction
    suspend fun reemplazarCuenta(cuenta: String, posts: List<MuroPostEntity>) {
        if (posts.isEmpty()) {
            borrarCuenta(cuenta)
        } else {
            upsert(posts)
            borrarExcepto(cuenta, posts.map { it.postId })
        }
    }
}
