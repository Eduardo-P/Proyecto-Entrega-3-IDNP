package com.erns.alertauni.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class StudentEntityTest {
    private fun e(nombre: String, apellidos: String) =
        StudentEntity("IDNP-2026B-A", "id", "20260004", nombre, apellidos, "victorsalas899@gmail.com")

    @Test
    fun sinNombreSeMuestraElCorreo() {
        val sinNombre = e("", "")
        assertEquals("victorsalas899@gmail.com", sinNombre.nombre)
        assertEquals("victorsalas899@gmail.com", sinNombre.nombreLista)
        assertEquals("victorsalas899@gmail.com", sinNombre.nombrePila)
    }

    @Test
    fun conNombreDeGoogle() {
        val conNombre = e("Edysson", "Quispe")
        assertEquals("Edysson Quispe", conNombre.nombre)
        assertEquals("Quispe, Edysson", conNombre.nombreLista)
        assertEquals("Edysson", conNombre.nombrePila)
    }
}
