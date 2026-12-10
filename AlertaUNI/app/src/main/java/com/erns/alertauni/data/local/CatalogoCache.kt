package com.erns.alertauni.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.erns.alertauni.data.model.CatalogCourseEntity
import com.erns.alertauni.data.model.StudentEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.catalogoStore: DataStore<Preferences> by preferencesDataStore(name = "catalogo_cache")

/**
 * Última copia de los cursos del docente y de los estudiantes de cada curso, por cuenta.
 *
 * Por qué: para que «Enviar sin conexión» funcione, el formulario debe poder elegir
 * curso y estudiante aunque no haya red. Los repositorios piden primero al servidor
 * (y guardan aquí la respuesta); si falla la conexión, usan esta copia.
 * Es una caché de lectura pequeña (JSON en DataStore): no hace falta una tabla de Room.
 */
@Singleton
class CatalogoCache @Inject constructor(
    @ApplicationContext context: Context
) {
    private val store = context.catalogoStore
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun guardarCursos(cuenta: String, cursos: List<CatalogCourseEntity>) {
        store.edit { it[claveCursos(cuenta)] = json.encodeToString(cursos) }
    }

    suspend fun leerCursos(cuenta: String): List<CatalogCourseEntity>? =
        store.data.first()[claveCursos(cuenta)]?.let { runCatching { json.decodeFromString<List<CatalogCourseEntity>>(it) }.getOrNull() }

    suspend fun guardarEstudiantes(cuenta: String, cursoId: String, estudiantes: List<StudentEntity>) {
        store.edit { it[claveEstudiantes(cuenta, cursoId)] = json.encodeToString(estudiantes) }
    }

    suspend fun leerEstudiantes(cuenta: String, cursoId: String): List<StudentEntity>? =
        store.data.first()[claveEstudiantes(cuenta, cursoId)]?.let { runCatching { json.decodeFromString<List<StudentEntity>>(it) }.getOrNull() }

    private fun claveCursos(cuenta: String) = stringPreferencesKey("cursos_$cuenta")
    private fun claveEstudiantes(cuenta: String, cursoId: String) = stringPreferencesKey("estudiantes_${cuenta}_$cursoId")
}
