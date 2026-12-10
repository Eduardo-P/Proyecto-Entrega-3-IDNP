package com.erns.alertauni.data.repository

import com.erns.alertauni.data.local.CatalogoCache
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.CourseCatalogRequest
import com.erns.alertauni.data.model.StudentEntity
import com.erns.alertauni.data.remote.ContactDataSource
import com.erns.alertauni.domain.manager.DataStoreHelper
import javax.inject.Inject

class ContactRepositoryImpl @Inject constructor(
    private val contactDataSource: ContactDataSource,
    private val cache: CatalogoCache,
    private val dataStoreHelper: DataStoreHelper
) : ContactRepository {

    /** Primero el servidor; sin conexión, la última lista guardada de ese curso. */
    override suspend fun getStudentsByCourse(courseCatalogRequest: CourseCatalogRequest): Result<List<StudentEntity>> {
        val cuenta = dataStoreHelper.getUserUid()
        val cursoId = courseCatalogRequest.courseCatalogId.orEmpty()
        return try {
            val lista = contactDataSource.callStudentByCourseEndpoint(courseCatalogRequest).data
            if (cuenta.isNotBlank() && cursoId.isNotBlank()) cache.guardarEstudiantes(cuenta, cursoId, lista)
            Result.success(lista)
        } catch (e: Exception) {
            val copia = if (e !is BackendException && cuenta.isNotBlank()) cache.leerEstudiantes(cuenta, cursoId) else null
            if (copia != null) Result.success(copia) else Result.failure(e)
        }
    }
}
