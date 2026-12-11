package com.erns.alertauni.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
data class CatalogCourseEntity(
    @SerialName("course_catalog_id") val id: String,
    @SerialName("course_code") val courseCode: String,
    @SerialName("course_name")val courseName: String,
    // Opcionales (vacíos en la caché anterior): distinguen dos grupos del mismo curso.
    @SerialName("semester") val semester: String = "",
    @SerialName("group_type") val groupType: String = ""
) {
    /** «Grupo B · 2026B», o "" si el servidor no lo envió. */
    val grupoYSemestre: String
        get() = listOfNotNull(
            groupType.takeIf { it.isNotBlank() }?.let { "Grupo $it" },
            semester.takeIf { it.isNotBlank() }
        ).joinToString(" · ")

    /** «IDNP grupo B» para los resúmenes («Lo recibirán los 5 estudiantes de IDNP grupo B»). */
    val codigoConGrupo: String
        get() = if (groupType.isBlank()) courseCode else "$courseCode grupo $groupType"
}
