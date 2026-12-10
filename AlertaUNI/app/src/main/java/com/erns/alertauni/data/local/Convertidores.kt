package com.erns.alertauni.data.local

import androidx.room.TypeConverter
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Listas de texto (ids y nombres de los destinatarios de un anuncio privado) guardadas
 * como un arreglo JSON en una columna TEXT. Son listas cortas que siempre se leen
 * completas con su anuncio: una tabla aparte en Room no aportaría nada.
 */
class Convertidores {
    private val serializador = ListSerializer(String.serializer())

    @TypeConverter
    fun deLista(lista: List<String>): String = Json.encodeToString(serializador, lista)

    @TypeConverter
    fun aLista(json: String): List<String> =
        runCatching { Json.decodeFromString(serializador, json) }.getOrDefault(emptyList())
}
