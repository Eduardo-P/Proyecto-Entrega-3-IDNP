package com.erns.alertauni.data.repository

import com.erns.alertauni.data.local.MuroPostEntity
import com.erns.alertauni.data.local.PendingPostEntity
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.remote.CambioPost
import kotlinx.coroutines.flow.Flow

/** Datos de un anuncio que el docente acaba de enviar. */
data class NuevoAnuncio(
    val courseCatalogId: String,
    val courseCode: String,
    val courseName: String,
    val title: String,
    val content: String,
    val priority: Int = 2,
    val allowComments: Boolean = true,
    val isPrivate: Boolean = false,
    /** Estudiantes elegidos para un privado (uno o varios). */
    val receiverIds: List<String> = emptyList(),
    val receiverNames: List<String> = emptyList()
)

interface PostRepository {
    /** Muro de la cuenta actual desde Room, más recientes primero. */
    fun observarMuro(): Flow<List<MuroPostEntity>>

    /** Anuncios enviados que el servidor aún no confirmó (PENDIENTE/ENVIANDO/ERROR). */
    fun observarPendientes(): Flow<List<PendingPostEntity>>

    /** Descarga completa de los anuncios del usuario y reemplazo atómico en Room. */
    suspend fun refrescar(): Result<Unit>

    /** Descarga solo los creados después del más reciente en Room. Devuelve cuántos llegaron. */
    suspend fun descargarNuevos(): Result<Int>

    /**
     * Suscripción realtime del muro: cada evento se aplica en Room (y la UI, que observa
     * Room, se actualiza sola). Vive mientras se recolecte; al cancelarse libera el canal.
     */
    fun muroEnVivo(): Flow<CambioPost>

    /** Un anuncio del muro local (cabecera de la pantalla de comentarios). */
    fun observarPost(postId: Long): Flow<MuroPostEntity?>

    /**
     * Trae UN anuncio del servidor y lo guarda en Room. Con `soloSiFalta` no llama a la
     * red si ya está (p. ej. al abrir sus comentarios desde el muro).
     */
    suspend fun actualizarPost(postId: Long, soloSiFalta: Boolean = false): Result<Unit>

    /**
     * Al pulsar Enviar: guarda el anuncio como pendiente, elimina el borrador
     * (si venía de uno) y programa su envío con WorkManager. Devuelve el client_uuid.
     */
    suspend fun encolarAnuncio(anuncio: NuevoAnuncio, borradorId: Long? = null): String

    /** Vuelve a poner en cola un pendiente con ERROR. */
    suspend fun reintentarPendiente(clientUuid: String)

    /** El docente descarta un pendiente que aún no se envió. */
    suspend fun descartarPendiente(clientUuid: String)

    /** Reprograma los pendientes de la cuenta (tras iniciar sesión o abrir el muro). */
    suspend fun reanudarPendientes()

    /** Archiva/restaura en el servidor y guarda en Room la fila que devuelve. */
    suspend fun setArchivado(postId: Long, archivado: Boolean): Result<Unit>

    /** Habilita/deshabilita comentarios en el servidor y actualiza Room. */
    suspend fun setComentariosHabilitados(postId: Long, habilitados: Boolean): Result<Unit>

    suspend fun getCourseCatalog(): Result<List<CatalogCourseEntity>>
}
