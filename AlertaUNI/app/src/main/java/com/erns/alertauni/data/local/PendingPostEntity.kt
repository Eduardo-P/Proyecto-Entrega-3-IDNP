package com.erns.alertauni.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Estados de un anuncio que el docente ya envió y el servidor aún no confirma. */
object EstadoEnvio {
    const val PENDIENTE = "PENDIENTE"   // en cola, esperando red / turno del Worker
    const val ENVIANDO = "ENVIANDO"     // el Worker está llamando al servidor
    const val ENVIADO = "ENVIADO"       // el servidor lo confirmó: ya está en muro_post
    const val ERROR = "ERROR"           // rechazo definitivo (p. ej. datos inválidos); no se reintenta solo
}

/**
 * PENDIENTE DE ENVÍO (outbox): el docente pulsó Enviar. A diferencia del
 * borrador, aquí el contenido ya no se edita: está esperando que el
 * servidor lo confirme.
 *
 * `clientUuid` (PK) se genera en el teléfono al pulsar Enviar y viaja en
 * cada intento: el servidor tiene `post.client_uuid UNIQUE`, así que un
 * reintento después de un corte nunca crea un segundo anuncio.
 */
@Entity(tableName = "pending_post", indices = [Index(value = ["cuenta", "estado"])])
data class PendingPostEntity(
    @PrimaryKey val clientUuid: String,
    val cuenta: String,
    val courseCatalogId: String,
    val courseCode: String,
    val courseName: String,
    val title: String,
    val content: String,
    val priority: Int,
    val allowComments: Boolean,
    val isPrivate: Boolean,
    val receiverIds: List<String> = emptyList(),
    val receiverNames: List<String> = emptyList(),
    val estado: String = EstadoEnvio.PENDIENTE,
    val intentos: Int = 0,
    val ultimoError: String? = null,
    val serverPostId: Long? = null,
    val creadoEn: Long,
    val actualizadoEn: Long
)

@Dao
interface PendingPostDao {

    /** Lo que el muro muestra como "pendiente de envío" (todo salvo ENVIADO). */
    @Query(
        "SELECT * FROM pending_post WHERE cuenta = :cuenta AND estado != 'ENVIADO' " +
            "ORDER BY creadoEn DESC"
    )
    fun observarNoEnviados(cuenta: String): Flow<List<PendingPostEntity>>

    @Query("SELECT * FROM pending_post WHERE clientUuid = :clientUuid")
    suspend fun obtener(clientUuid: String): PendingPostEntity?

    /** Pendientes que deberían tener un Worker en cola (para reanudar tras iniciar sesión). */
    @Query("SELECT * FROM pending_post WHERE cuenta = :cuenta AND estado IN ('PENDIENTE', 'ENVIANDO')")
    suspend fun porReanudar(cuenta: String): List<PendingPostEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(pending: PendingPostEntity)

    @Query("UPDATE pending_post SET estado = :estado, actualizadoEn = :ahora WHERE clientUuid = :clientUuid")
    suspend fun cambiarEstado(clientUuid: String, estado: String, ahora: Long)

    @Query(
        "UPDATE pending_post SET estado = :estado, intentos = intentos + 1, ultimoError = :error, " +
            "actualizadoEn = :ahora WHERE clientUuid = :clientUuid"
    )
    suspend fun registrarFallo(clientUuid: String, estado: String, error: String?, ahora: Long)

    @Query("DELETE FROM pending_post WHERE clientUuid = :clientUuid AND cuenta = :cuenta AND estado != 'ENVIANDO'")
    suspend fun descartar(clientUuid: String, cuenta: String): Int

    @Query("DELETE FROM pending_post WHERE estado = 'ENVIADO' AND actualizadoEn < :antesDe")
    suspend fun limpiarEnviados(antesDe: Long)

    @Upsert
    suspend fun upsertMuro(post: MuroPostEntity)

    @Query(
        "UPDATE pending_post SET estado = 'ENVIADO', serverPostId = :postId, ultimoError = NULL, " +
            "actualizadoEn = :ahora WHERE clientUuid = :clientUuid"
    )
    suspend fun marcarEnviadoSolo(clientUuid: String, postId: Long, ahora: Long)

    /**
     * Confirmación del servidor: en UNA transacción el anuncio real entra al
     * muro y el pendiente pasa a ENVIADO. La UI nunca ve el anuncio dos veces
     * (como pendiente y como publicado) ni ninguna vez.
     */
    @Transaction
    suspend fun confirmarEnvio(clientUuid: String, post: MuroPostEntity, ahora: Long) {
        upsertMuro(post)
        marcarEnviadoSolo(clientUuid, post.postId, ahora)
    }
}
