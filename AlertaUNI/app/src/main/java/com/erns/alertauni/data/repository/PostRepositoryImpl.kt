package com.erns.alertauni.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.erns.alertauni.common.AppEvent
import com.erns.alertauni.common.AppEventManager
import com.erns.alertauni.data.di.IoDispatcher
import com.erns.alertauni.data.local.AppDatabase
import com.erns.alertauni.data.local.CatalogoCache
import com.erns.alertauni.data.local.EstadoEnvio
import com.erns.alertauni.data.local.MuroPostDao
import com.erns.alertauni.data.local.MuroPostEntity
import com.erns.alertauni.data.local.PendingPostDao
import com.erns.alertauni.data.local.PendingPostEntity
import com.erns.alertauni.data.local.toMuro
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.model.PostEntity
import com.erns.alertauni.data.remote.CambioPost
import com.erns.alertauni.data.remote.PostDataSource
import com.erns.alertauni.data.remote.RealtimeDataSource
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.erns.alertauni.sync.EnvioScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * Repositorio del muro. Room es la fuente única de verdad:
 *  - la UI observa `muro_post` y `pending_post` (Flow), nunca la respuesta de red;
 *  - la red solo escribe en Room (descarga completa, incremental o confirmación de envío).
 *
 * Todo el trabajo de E/S corre en el dispatcher IO inyectado (Dispatchers.IO).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PostRepositoryImpl @Inject constructor(
    private val db: AppDatabase,
    private val muroDao: MuroPostDao,
    private val pendingDao: PendingPostDao,
    private val postDataSource: PostDataSource,
    private val dataStoreHelper: DataStoreHelper,
    private val scheduler: EnvioScheduler,
    private val catalogoCache: CatalogoCache,
    private val realtime: RealtimeDataSource,
    @IoDispatcher private val io: CoroutineDispatcher
) : PostRepository {

    private val TAG = "PostRepository"

    // flatMapLatest: si cambia la cuenta (otro login), se cancela la consulta
    // anterior y se observa la de la nueva cuenta. Sin sesión → lista vacía.
    override fun observarMuro(): Flow<List<MuroPostEntity>> =
        dataStoreHelper.userUidFlow.flatMapLatest { cuenta ->
            if (cuenta.isBlank()) flowOf(emptyList()) else muroDao.observar(cuenta)
        }

    override fun observarPendientes(): Flow<List<PendingPostEntity>> =
        dataStoreHelper.userUidFlow.flatMapLatest { cuenta ->
            if (cuenta.isBlank()) flowOf(emptyList()) else pendingDao.observarNoEnviados(cuenta)
        }

    /** Momento de la última descarga completa: evita repetirla al suscribirse justo después. */
    @Volatile private var ultimoRefrescoMs = 0L

    /**
     * La descarga inicial y la puesta al día que sigue a la suscripción del canal corren
     * a la vez al abrir el muro. Sin este candado las dos descargaban el muro completo,
     * porque la marca de "descarga reciente" se escribe al terminar la primera.
     */
    private val refrescoMutex = Mutex()

    override suspend fun refrescar(): Result<Unit> = refrescoMutex.withLock { refrescarSinCandado() }

    private suspend fun refrescarSinCandado(): Result<Unit> = withContext(io) {
        runCatching {
            val cuenta = cuentaActual()
            val posts = postDataSource.fetchPosts()
            muroDao.reemplazarCuenta(cuenta, posts.map { it.toMuro(cuenta) })
            ultimoRefrescoMs = System.currentTimeMillis()
            // Limpieza: pendientes ya confirmados hace más de un día.
            pendingDao.limpiarEnviados(System.currentTimeMillis() - UN_DIA_MS)
            Log.d(TAG, "Muro descargado: ${posts.size} anuncios para la cuenta")
            Unit
        }.also { r -> r.exceptionOrNull()?.let { avisarSiPerfilNoExiste(it) } }
    }

    override suspend fun descargarNuevos(): Result<Int> = withContext(io) {
        runCatching {
            val cuenta = cuentaActual()
            val desde = muroDao.ultimoCreado(cuenta)?.let { Instant.ofEpochMilli(it).toString() }
            val nuevos = postDataSource.fetchPosts(since = desde)
            // Room guarda milisegundos y el servidor microsegundos: `created_at > since`
            // también devuelve el más reciente que ya tenemos. Se cuentan solo los nuevos.
            val yaEstaban = nuevos.count { muroDao.obtener(cuenta, it.id.toLong()) != null }
            muroDao.upsert(nuevos.map { it.toMuro(cuenta) })
            nuevos.size - yaEstaban
        }.also { r -> r.exceptionOrNull()?.let { avisarSiPerfilNoExiste(it) } }
    }

    override fun muroEnVivo(): Flow<CambioPost> =
        realtime.cambiosDePosts().onEach { cambio -> aplicarCambio(cambio) }

    /**
     * Aplica un evento realtime en Room. Un fallo puntual (p. ej. al pedir el anuncio)
     * se registra y no corta la suscripción.
     */
    private suspend fun aplicarCambio(cambio: CambioPost) = withContext(io) {
        runCatching {
            val cuenta = cuentaActual()
            when (cambio) {
                // Tras suscribirse (o reconectar) el muro se pone al día con lo que pasó
                // mientras no había canal: anuncios nuevos, pero también contadores de
                // comentarios, archivados o cierres de comentarios. Eso último solo lo trae
                // la descarga completa (una petición). Si se acaba de hacer (p. ej. al
                // iniciar sesión) basta con pedir los creados después del más reciente.
                // El candado espera a que termine una descarga en curso antes de decidir.
                CambioPost.Suscrito -> refrescoMutex.withLock {
                    if (System.currentTimeMillis() - ultimoRefrescoMs < REFRESCO_RECIENTE_MS) {
                        descargarNuevos()
                            .onSuccess { if (it > 0) Log.d(TAG, "Realtime: $it anuncios recuperados al reconectar") }
                    } else {
                        refrescarSinCandado().onSuccess { Log.d(TAG, "Realtime: muro puesto al día al reconectar") }
                    }
                }

                // Comentario nuevo en un anuncio del muro: se vuelve a pedir SOLO ese anuncio,
                // que trae el conteo exacto del servidor (sumar 1 fallaría con el comentario
                // propio, que ya se contó al enviarlo).
                is CambioPost.Comentado ->
                    if (muroDao.obtener(cuenta, cambio.postId) != null) {
                        muroDao.upsert(postDataSource.fetchPost(cambio.postId).toMuro(cuenta))
                        Log.d(TAG, "Realtime: contador de comentarios del anuncio ${cambio.postId} actualizado")
                    }

                is CambioPost.Nuevo -> {
                    // El evento trae la fila cruda; el muro necesita curso y destinatario:
                    // se pide SOLO ese anuncio (no se vuelve a descargar todo el muro).
                    if (muroDao.obtener(cuenta, cambio.postId) == null) {
                        muroDao.upsert(postDataSource.fetchPost(cambio.postId).toMuro(cuenta))
                        Log.d(TAG, "Realtime: anuncio ${cambio.postId} incorporado al muro")
                    }
                }

                is CambioPost.Actualizado -> {
                    val r = cambio.post
                    val local = muroDao.obtener(cuenta, r.post_id)
                    val esEstudiante = dataStoreHelper.getUserType() == "STUDENT"
                    when {
                        // El estudiante no ve archivados (igual que service-posts).
                        esEstudiante && r.archived_at != null -> muroDao.borrar(cuenta, r.post_id)
                        local != null -> muroDao.upsert(
                            local.copy(
                                title = r.title.ifBlank { local.title },
                                content = r.content.ifBlank { local.content },
                                priority = r.priority,
                                allowComments = r.allow_comments,
                                archivedAt = r.archived_at
                            )
                        )
                        // Restaurado y aún no está en Room (p. ej. un estudiante): se pide.
                        else -> muroDao.upsert(postDataSource.fetchPost(r.post_id).toMuro(cuenta))
                    }
                    Log.d(TAG, "Realtime: anuncio ${r.post_id} actualizado")
                }
            }
        }.onFailure {
            if (it is CancellationException) throw it // salir de la pantalla no es un error
            Log.w(TAG, "Realtime: no se pudo aplicar $cambio: ${it.message}")
        }
    }

    override fun observarPost(postId: Long): Flow<MuroPostEntity?> =
        dataStoreHelper.userUidFlow.flatMapLatest { cuenta ->
            if (cuenta.isBlank()) flowOf(null) else muroDao.observarUno(cuenta, postId)
        }

    override suspend fun actualizarPost(postId: Long, soloSiFalta: Boolean): Result<Unit> =
        withContext(io) {
            runCatching {
                val cuenta = cuentaActual()
                if (soloSiFalta && muroDao.obtener(cuenta, postId) != null) return@runCatching
                muroDao.upsert(postDataSource.fetchPost(postId).toMuro(cuenta))
            }
        }

    override suspend fun encolarAnuncio(anuncio: NuevoAnuncio, borradorId: Long?): String =
        withContext(io) {
            val cuenta = cuentaActual()
            val ahora = System.currentTimeMillis()
            val clientUuid = UUID.randomUUID().toString()
            // Transacción: el borrador desaparece y el pendiente aparece a la vez.
            // Nunca queda el mismo anuncio como borrador Y como pendiente.
            db.withTransaction {
                pendingDao.insertar(
                    PendingPostEntity(
                        clientUuid = clientUuid,
                        cuenta = cuenta,
                        courseCatalogId = anuncio.courseCatalogId,
                        courseCode = anuncio.courseCode,
                        courseName = anuncio.courseName,
                        title = anuncio.title.trim(),
                        content = anuncio.content.trim(),
                        priority = anuncio.priority,
                        allowComments = anuncio.allowComments,
                        isPrivate = anuncio.isPrivate,
                        receiverIds = if (anuncio.isPrivate) anuncio.receiverIds else emptyList(),
                        receiverNames = if (anuncio.isPrivate) anuncio.receiverNames else emptyList(),
                        creadoEn = ahora,
                        actualizadoEn = ahora
                    )
                )
                if (borradorId != null) db.draftDao().eliminar(borradorId, cuenta)
            }
            scheduler.programar(clientUuid)
            Log.d(TAG, "Anuncio en cola como pendiente: $clientUuid")
            clientUuid
        }

    override suspend fun reintentarPendiente(clientUuid: String) = withContext(io) {
        val p = pendingDao.obtener(clientUuid) ?: return@withContext
        if (p.cuenta != cuentaActual() || p.estado == EstadoEnvio.ENVIADO) return@withContext
        pendingDao.cambiarEstado(clientUuid, EstadoEnvio.PENDIENTE, System.currentTimeMillis())
        scheduler.programar(clientUuid)
    }

    override suspend fun descartarPendiente(clientUuid: String) = withContext(io) {
        val borradas = pendingDao.descartar(clientUuid, cuentaActual())
        if (borradas > 0) scheduler.cancelar(clientUuid)
    }

    override suspend fun reanudarPendientes() = withContext(io) {
        val cuenta = dataStoreHelper.getUserUid()
        if (cuenta.isBlank()) return@withContext
        // KEEP en enqueueUniqueWork: si el trabajo ya está en cola no se duplica.
        pendingDao.porReanudar(cuenta).forEach { scheduler.programar(it.clientUuid) }
    }

    override suspend fun setArchivado(postId: Long, archivado: Boolean): Result<Unit> =
        actualizarOptimista(
            postId,
            local = { it.copy(archivedAt = if (archivado) Instant.now().toString() else null) },
            servidor = { postDataSource.setArchived(postId, archivado) }
        )

    override suspend fun setComentariosHabilitados(postId: Long, habilitados: Boolean): Result<Unit> =
        actualizarOptimista(
            postId,
            local = { it.copy(allowComments = habilitados) },
            servidor = { postDataSource.setAllowComments(postId, habilitados) }
        )

    /**
     * Acciones de gestión con actualización optimista:
     *  1. se escribe el cambio en Room → la UI responde al instante (el Flow emite);
     *  2. se confirma en el servidor (la fuente real) y se guarda la fila que devuelve;
     *  3. si el servidor falla, se restaura la fila original en Room.
     */
    private suspend fun actualizarOptimista(
        postId: Long,
        local: (MuroPostEntity) -> MuroPostEntity,
        servidor: suspend () -> PostEntity
    ): Result<Unit> = withContext(io) {
        val cuenta = runCatching { cuentaActual() }.getOrElse { return@withContext Result.failure(it) }
        val original = muroDao.obtener(cuenta, postId)
        original?.let { muroDao.upsert(local(it)) }
        runCatching { muroDao.upsert(servidor().toMuro(cuenta)) }
            .onFailure { e ->
                original?.let { muroDao.upsert(it) }
                Log.w(TAG, "Acción sobre el anuncio $postId revertida: ${e.message}")
            }
    }

    /** Primero el servidor; sin conexión, la última lista guardada (para enviar offline). */
    override suspend fun getCourseCatalog(): Result<List<CatalogCourseEntity>> = withContext(io) {
        val cuenta = dataStoreHelper.getUserUid()
        runCatching { postDataSource.fetchCourseCatalog() }
            .onSuccess { if (cuenta.isNotBlank()) catalogoCache.guardarCursos(cuenta, it) }
            .recoverCatching { e ->
                if (e is BackendException || cuenta.isBlank()) throw e
                catalogoCache.leerCursos(cuenta) ?: throw e
            }
    }

    private suspend fun cuentaActual(): String {
        val cuenta = dataStoreHelper.getUserUid()
        check(cuenta.isNotBlank()) { "No hay una sesión iniciada" }
        return cuenta
    }

    private suspend fun avisarSiPerfilNoExiste(e: Throwable) {
        if (e is BackendException && e.errorData.code == "PROFILE_NOT_FOUND") {
            AppEventManager.emit(AppEvent.NavigateToCompleteProfile)
        }
        Log.w(TAG, "Fallo de sincronización: ${e.message}")
    }

    private companion object {
        const val UN_DIA_MS = 24 * 60 * 60 * 1000L
        const val REFRESCO_RECIENTE_MS = 15_000L
    }
}
