package com.erns.alertauni.data.repository

import com.erns.alertauni.data.di.IoDispatcher
import com.erns.alertauni.data.local.DraftDao
import com.erns.alertauni.data.local.DraftEntity
import com.erns.alertauni.domain.manager.DataStoreHelper
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Contenido de un borrador (sin cuenta ni fechas: las pone el repositorio). */
data class BorradorNuevo(
    val privado: Boolean,
    val cursoId: String?,
    val cursoCodigo: String?,
    val estudianteIds: List<String>,
    val estudianteNombres: List<String>,
    val prioridad: Int,
    val titulo: String,
    val contenido: String,
    val permitirComentarios: Boolean
) {
    /** Un borrador sin texto no vale la pena guardarlo. */
    val estaVacio: Boolean get() = titulo.isBlank() && contenido.isBlank()
}

interface DraftRepository {
    fun observarBorradores(): Flow<List<DraftEntity>>
    fun contarBorradores(): Flow<Int>
    suspend fun obtener(id: Long): DraftEntity?
    /** Crea (id = null) o actualiza un borrador de la cuenta actual. Devuelve su id. */
    suspend fun guardar(id: Long?, borrador: BorradorNuevo): Long
    suspend fun eliminar(id: Long)
    /** Vuelve a insertar un borrador eliminado (acción "Deshacer"). */
    suspend fun restaurar(draft: DraftEntity)
}

/**
 * Borradores en Room, aislados por cuenta (uid de Supabase).
 * Portado de la Parte 2; antes la cuenta era el correo, ahora el uid, igual
 * que el muro y los pendientes.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class DraftRepositoryImpl @Inject constructor(
    private val dao: DraftDao,
    private val dataStoreHelper: DataStoreHelper,
    @IoDispatcher private val io: CoroutineDispatcher
) : DraftRepository {

    override fun observarBorradores(): Flow<List<DraftEntity>> =
        dataStoreHelper.userUidFlow.flatMapLatest { cuenta ->
            if (cuenta.isBlank()) flowOf(emptyList()) else dao.observar(cuenta)
        }

    override fun contarBorradores(): Flow<Int> =
        dataStoreHelper.userUidFlow.flatMapLatest { cuenta ->
            if (cuenta.isBlank()) flowOf(0) else dao.contar(cuenta)
        }

    override suspend fun obtener(id: Long): DraftEntity? = withContext(io) {
        dao.obtener(id, cuentaActual())
    }

    override suspend fun guardar(id: Long?, borrador: BorradorNuevo): Long = withContext(io) {
        val cuenta = cuentaActual()
        val ahora = System.currentTimeMillis()
        val existente = id?.let { dao.obtener(it, cuenta) }
        val entidad = DraftEntity(
            id = existente?.id ?: 0,
            cuenta = cuenta,
            privado = borrador.privado,
            cursoId = borrador.cursoId,
            cursoCodigo = borrador.cursoCodigo,
            estudianteIds = borrador.estudianteIds,
            estudianteNombres = borrador.estudianteNombres,
            prioridad = borrador.prioridad,
            titulo = borrador.titulo,
            contenido = borrador.contenido,
            permitirComentarios = borrador.permitirComentarios,
            creadoEn = existente?.creadoEn ?: ahora,
            editadoEn = ahora
        )
        if (existente != null) {
            dao.actualizar(entidad)
            existente.id
        } else {
            dao.insertar(entidad)
        }
    }

    override suspend fun eliminar(id: Long) = withContext(io) {
        dao.eliminar(id, cuentaActual())
        Unit
    }

    override suspend fun restaurar(draft: DraftEntity) = withContext(io) {
        if (draft.cuenta == cuentaActual()) dao.insertar(draft)
        Unit
    }

    private suspend fun cuentaActual(): String {
        val cuenta = dataStoreHelper.getUserUid()
        check(cuenta.isNotBlank()) { "No hay una sesión iniciada" }
        return cuenta
    }
}
