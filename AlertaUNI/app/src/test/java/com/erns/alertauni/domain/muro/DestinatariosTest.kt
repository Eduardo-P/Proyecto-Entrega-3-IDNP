package com.erns.alertauni.domain.muro

import org.junit.Assert.assertEquals
import org.junit.Test

class DestinatariosTest {

    @Test
    fun unoDosYVarios() {
        assertEquals("Ana Pérez", Destinatarios.texto(listOf("Ana Pérez")))
        assertEquals("Ana Pérez y Luis Gómez", Destinatarios.texto(listOf("Ana Pérez", "Luis Gómez")))
        assertEquals("Ana, Luis y 3 más", Destinatarios.texto(listOf("Ana", "Luis", "Rosa", "Juan", "Eva")))
    }

    @Test
    fun conMaximoMayorSeListanTodos() {
        assertEquals("Ana, Luis y Rosa", Destinatarios.texto(listOf("Ana", "Luis", "Rosa"), max = 10))
    }

    @Test
    fun sinNombresUsaElTextoPorDefecto() {
        assertEquals("estudiante", Destinatarios.texto(emptyList()))
        assertEquals("sin elegir", Destinatarios.texto(listOf(" "), sinNombre = "sin elegir"))
    }

    @Test
    fun vistaDelEstudiante() {
        assertEquals("Solo para ti", Destinatarios.paraEstudiante(1))
        assertEquals("Para ti y 2 más", Destinatarios.paraEstudiante(3))
    }
}
