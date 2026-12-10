package com.erns.alertauni.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.erns.alertauni.common.AppEvent
import com.erns.alertauni.common.AppEventManager
import com.erns.alertauni.data.di.IoDispatcher
import com.erns.alertauni.data.local.AppDatabase
import com.erns.alertauni.data.local.EstadoEnvio
import com.erns.alertauni.data.local.MuroPostDao
import com.erns.alertauni.data.local.MuroPostEntity
import com.erns.alertauni.data.local.PendingPostDao
import com.erns.alertauni.data.local.PendingPostEntity
import com.erns.alertauni.data.local.toMuro
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.remote.PostDataSource
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.erns.alertauni.sync.EnvioScheduler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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

    override suspend fun refrescar(): Result<Unit> = withContext(io) {
        runCatching {
            val cuenta = cuentaActual()
            val posts = postDataSource.fetchPosts()
            muroDao.reemplazarCuenta(cuenta, posts.map { it.toMuro(cuenta) })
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
            muroDao.upsert(nuevos.map { it.toMuro(cuenta) })
            nuevos.size
        }.also { r -> r.exceptionOrNull()?.let { avisarSiPerfilNoExiste(it) } }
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
                        receiverId = if (anuncio.isPrivate) anuncio.receiverId else null,
                        receiverName = if (anuncio.isPrivate) anuncio.receiverName else null,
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

    override suspend fun getCourseCatalog(): Result<List<CatalogCourseEntity>> = withContext(io) {
        runCatching { postDataSource.fetchCourseCatalog() }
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
    }
}
