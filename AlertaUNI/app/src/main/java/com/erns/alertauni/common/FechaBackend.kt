package com.erns.alertauni.common

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Fechas del backend. Acepta los dos formatos que entrega:
 *  - ISO-8601 con zona (`created_at`: "2026-12-09T22:10:00.123+00:00");
 *  - texto `yyyy-MM-dd HH:mm:ss` en UTC (`published`, `published_date` de las vistas).
 * Para mostrar se convierte a la zona horaria del teléfono (en Perú, America/Lima).
 * Antes estaba fija en Lima: con el teléfono en otra zona, las horas de la app no
 * coincidían con su reloj. Adaptado de la Parte 2.
 */
object FechaBackend {
    val ZONA_SERVIDOR: ZoneId = ZoneOffset.UTC
    /** Getter (no valor fijo): si el usuario cambia la zona del teléfono, se respeta al instante. */
    val ZONA_LOCAL: ZoneId get() = ZoneId.systemDefault()
    private val FORMATO: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** Convierte el texto del backend a fecha local. Devuelve null si el formato no es válido. */
    fun parse(texto: String?): ZonedDateTime? {
        if (texto.isNullOrBlank()) return null
        val t = texto.trim()
        runCatching { return OffsetDateTime.parse(t).atZoneSameInstant(ZONA_LOCAL) }
        return runCatching {
            LocalDateTime.parse(t.take(19).replace('T', ' '), FORMATO)
                .atZone(ZONA_SERVIDOR)
                .withZoneSameInstant(ZONA_LOCAL)
        }.getOrNull()
    }

    fun deMillis(millis: Long): ZonedDateTime? =
        if (millis <= 0L) null else Instant.ofEpochMilli(millis).atZone(ZONA_LOCAL)

    fun ahoraLocal(): ZonedDateTime = ZonedDateTime.now(ZONA_LOCAL)
}
