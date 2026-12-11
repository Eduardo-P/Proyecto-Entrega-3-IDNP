package com.erns.alertauni.domain.muro

import java.util.Locale

/** Presentación de nombres de personas. */
object Nombres {
    private val PARTICULAS = setOf("de", "del", "la", "las", "los", "y", "da", "van", "von")
    private val ES = Locale.forLanguageTag("es-PE")

    /**
     * «EDUARDO SEBASTIAN PORTUGAL» → «Eduardo Sebastian Portugal»; «maría de la cruz» →
     * «María de la Cruz». El nombre de autor viene de la cuenta de Google y algunas cuentas
     * lo guardan todo en mayúsculas: en un mismo hilo se veía distinto de los demás.
     * Si ya mezcla mayúsculas y minúsculas se respeta tal cual (p. ej. «McDonald»).
     */
    fun formatoTitulo(nombre: String): String {
        val limpio = nombre.trim().replace(Regex("\\s+"), " ")
        // Estudiante que aún no inició sesión: se muestra su correo, que no es un nombre.
        if ('@' in limpio) return limpio
        val letras = limpio.filter { it.isLetter() }
        if (letras.isEmpty()) return limpio
        val todoIgual = letras == letras.uppercase(ES) || letras == letras.lowercase(ES)
        if (!todoIgual) return limpio
        return limpio.lowercase(ES).split(" ").mapIndexed { i, palabra ->
            if (i > 0 && palabra in PARTICULAS) palabra
            else palabra.replaceFirstChar { it.titlecase(ES) }
        }.joinToString(" ")
    }
}
