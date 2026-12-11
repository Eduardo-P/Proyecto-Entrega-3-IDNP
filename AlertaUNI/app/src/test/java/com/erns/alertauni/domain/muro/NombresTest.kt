package com.erns.alertauni.domain.muro

import org.junit.Assert.assertEquals
import org.junit.Test

class NombresTest {
    @Test
    fun mayusculasPasanAFormatoTitulo() {
        assertEquals("Eduardo Sebastian Portugal", Nombres.formatoTitulo("EDUARDO SEBASTIAN PORTUGAL"))
        assertEquals("María de la Cruz", Nombres.formatoTitulo("maría de la cruz"))
        assertEquals("Ñique Ávila", Nombres.formatoTitulo("ÑIQUE  ÁVILA"))
    }

    @Test
    fun nombresMixtosSeRespetan() {
        assertEquals("Eduardo Sebastián Portugal", Nombres.formatoTitulo("Eduardo Sebastián Portugal"))
        assertEquals("Ana McDonald", Nombres.formatoTitulo("Ana McDonald"))
        assertEquals("", Nombres.formatoTitulo("  "))
    }

    @Test
    fun correoSeMuestraTalCual() {
        assertEquals("victorsalas899@gmail.com", Nombres.formatoTitulo("victorsalas899@gmail.com"))
    }
}
