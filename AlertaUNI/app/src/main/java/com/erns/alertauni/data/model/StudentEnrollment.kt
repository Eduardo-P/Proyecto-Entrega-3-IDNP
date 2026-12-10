package com.erns.alertauni.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudentEnrollment(
    @SerialName("course_catalog_id") val course_catalog_id: String,
    @SerialName("course_id") val courseId: String,
    @SerialName("course_code") val courseCode: String,
    @SerialName("course_name") val courseName: String,
    @SerialName("semester") val semester: String,
    @SerialName("course_type") val courseType: String,
    @SerialName("group_type") val groupType: String,
    @SerialName("firstname") val firstname: String,
    @SerialName("surname") val surname: String,
    @SerialName("email") val email: String,
    // Solo para el docente (service-student-enrollment / service-course-create): código de
    // clase, si la matrícula está abierta y cuántos estudiantes tiene el grupo.
    @SerialName("class_code") val classCode: String? = null,
    @SerialName("class_code_enable") val classCodeEnable: Boolean? = null,
    @SerialName("students") val students: Int? = null
)
