package com.erns.alertauni.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Curso del catálogo (tabla course) para elegirlo al crear un grupo. */
@Serializable
data class CursoCatalogo(
    @SerialName("course_id") val courseId: String,
    @SerialName("code") val code: String,
    @SerialName("name") val name: String
)

@Serializable
data class CursoNuevo(
    @SerialName("code") val code: String,
    @SerialName("name") val name: String
)

/** Cuerpo de service-course-create: course_id de un curso existente o new_course. */
@Serializable
data class CrearCursoRequest(
    @SerialName("course_id") val courseId: String? = null,
    @SerialName("new_course") val nuevoCurso: CursoNuevo? = null,
    @SerialName("semester") val semestre: String,
    @SerialName("group_type") val grupo: String,
    @SerialName("course_type") val tipo: String,
    @SerialName("enrollment_open") val matriculaAbierta: Boolean
)

/** Cuerpo de service-course-code. action: enable, disable o regenerate. */
@Serializable
data class CodigoClaseRequest(
    @SerialName("course_catalog_id") val courseCatalogId: String,
    @SerialName("action") val accion: String
)

@Serializable
data class CodigoClase(
    @SerialName("course_catalog_id") val courseCatalogId: String,
    @SerialName("class_code") val classCode: String? = null,
    @SerialName("class_code_enable") val classCodeEnable: Boolean
)
