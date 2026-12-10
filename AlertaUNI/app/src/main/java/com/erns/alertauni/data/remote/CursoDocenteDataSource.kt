package com.erns.alertauni.data.remote

import com.erns.alertauni.common.callBackend
import com.erns.alertauni.data.model.CodigoClase
import com.erns.alertauni.data.model.CodigoClaseRequest
import com.erns.alertauni.data.model.CrearCursoRequest
import com.erns.alertauni.data.model.CursoCatalogo
import com.erns.alertauni.data.model.StudentEnrollment
import com.erns.alertauni.data.model.SupabaseListResponse
import com.erns.alertauni.data.model.SupabaseSimpleResponse
import com.erns.alertauni.data.remote.api.ApiConstants
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import javax.inject.Inject

/** Edge Functions de gestión de cursos del docente (Parte 1, ahora con backend real). */
class CursoDocenteDataSource @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    suspend fun catalogo(): List<CursoCatalogo> =
        supabaseClient.functions.callBackend(ApiConstants.COURSE_LIST)
            .body<SupabaseListResponse<CursoCatalogo>>().data

    suspend fun crear(request: CrearCursoRequest): StudentEnrollment =
        supabaseClient.functions.callBackend(ApiConstants.COURSE_CREATE, request)
            .body<SupabaseSimpleResponse<StudentEnrollment>>().data

    suspend fun codigo(request: CodigoClaseRequest): CodigoClase =
        supabaseClient.functions.callBackend(ApiConstants.COURSE_CODE, request)
            .body<SupabaseSimpleResponse<CodigoClase>>().data
}
