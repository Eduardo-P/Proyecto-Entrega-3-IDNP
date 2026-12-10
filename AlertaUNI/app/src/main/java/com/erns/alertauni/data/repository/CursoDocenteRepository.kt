package com.erns.alertauni.data.repository

import com.erns.alertauni.data.di.IoDispatcher
import com.erns.alertauni.data.model.CodigoClase
import com.erns.alertauni.data.model.CodigoClaseRequest
import com.erns.alertauni.data.model.CrearCursoRequest
import com.erns.alertauni.data.model.CursoCatalogo
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.data.remote.CursoDocenteDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Crear cursos y gestionar su código de clase (solo docente; el servidor valida el rol). */
interface CursoDocenteRepository {
    suspend fun catalogo(): Result<List<CursoCatalogo>>
    suspend fun crear(request: CrearCursoRequest): Result<StudentEnrollment>
    suspend fun cambiarMatricula(courseCatalogId: String, abierta: Boolean): Result<CodigoClase>
    suspend fun regenerarCodigo(courseCatalogId: String): Result<CodigoClase>
}

class CursoDocenteRepositoryImpl @Inject constructor(
    private val dataSource: CursoDocenteDataSource,
    @IoDispatcher private val io: CoroutineDispatcher
) : CursoDocenteRepository {

    override suspend fun catalogo() = llamar { dataSource.catalogo() }

    override suspend fun crear(request: CrearCursoRequest) = llamar { dataSource.crear(request) }

    override suspend fun cambiarMatricula(courseCatalogId: String, abierta: Boolean) = llamar {
        dataSource.codigo(CodigoClaseRequest(courseCatalogId, if (abierta) "enable" else "disable"))
    }

    override suspend fun regenerarCodigo(courseCatalogId: String) = llamar {
        dataSource.codigo(CodigoClaseRequest(courseCatalogId, "regenerate"))
    }

    /** Red en IO; la cancelación se propaga (no se convierte en un fallo). */
    private suspend fun <T> llamar(bloque: suspend () -> T): Result<T> = withContext(io) {
        try {
            Result.success(bloque())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
