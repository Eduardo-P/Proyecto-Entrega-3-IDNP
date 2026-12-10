package com.erns.alertauni.sync

import com.erns.alertauni.data.local.isoAMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClasificacionErroresTest {

    @Test
    fun erroresDeDatosOPermisoNoSeReintentan() {
        listOf("INVALID_DATA", "FORBIDDEN", "INVALID_REFERENCE", "CLIENT_UUID_CONFLICT", "PROFILE_NOT_FOUND")
            .forEach { assertTrue(it, PublicadorPendientes.esDefinitivo(it)) }
    }

    @Test
    fun erroresTransitoriosSeReintentan() {
        listOf("DB_ERROR", "INTERNAL", "INVALID_TOKEN", "NO_TOKEN", "HTTP_ERROR")
            .forEach { assertFalse(it, PublicadorPendientes.esDefinitivo(it)) }
    }

    @Test
    fun fechaDePostgresAMilisegundos() {
        assertEquals(1796875200000L, isoAMillis("2026-12-10T04:00:00+00:00"))
        assertEquals(1796875200123L, isoAMillis("2026-12-10T04:00:00.123456+00:00"))
        assertEquals(0L, isoAMillis("no es fecha"))
    }
}
