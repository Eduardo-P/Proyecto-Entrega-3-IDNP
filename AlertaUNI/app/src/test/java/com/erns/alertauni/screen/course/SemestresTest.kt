package com.erns.alertauni.screen.course

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SemestresTest {

    @Test
    fun primerSemestre_ofreceElActualYElSegundo() {
        assertEquals(listOf("2026A", "2026B"), NuevoCursoViewModel.semestresDisponibles(LocalDate.of(2026, 3, 15)))
    }

    @Test
    fun segundoSemestre_ofreceElActualYElDelAnioSiguiente() {
        assertEquals(listOf("2026B", "2027A"), NuevoCursoViewModel.semestresDisponibles(LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun julioYaEsSegundoSemestre() {
        assertEquals("2026B", NuevoCursoViewModel.semestresDisponibles(LocalDate.of(2026, 7, 1)).first())
    }
}
