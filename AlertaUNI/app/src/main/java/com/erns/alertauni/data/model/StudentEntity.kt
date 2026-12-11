package com.erns.alertauni.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StudentEntity(
    @SerialName("course_catalog_id") val course_catalog_id: String,
    @SerialName("student_id") val student_id: String,
    @SerialName("codigo") val codigo: String,
    @SerialName("firstname") val firstname: String = "",
    @SerialName("surname") val surname: String = "",
    @SerialName("email") val email: String
) {
    /**
     * El nombre lo toma la BD de la cuenta de Google en el primer inicio de sesión;
     * hasta entonces está vacío y se muestra el correo (nunca un nombre inventado).
     */
    private val sinNombre: Boolean get() = firstname.isBlank() && surname.isBlank()

    /** «Nombre Apellidos», o el correo si aún no tiene nombre. */
    val nombre: String get() = if (sinNombre) email else "$firstname $surname".trim()

    /** «Apellidos, Nombre» para listas ordenadas por apellido, o el correo. */
    val nombreLista: String
        get() = when {
            sinNombre -> email
            surname.isBlank() -> firstname
            firstname.isBlank() -> surname
            else -> "$surname, $firstname"
        }

    /** Solo el nombre de pila (p. ej. «Enviar a Edysson»), o el correo. */
    val nombrePila: String get() = firstname.ifBlank { nombre }
}
