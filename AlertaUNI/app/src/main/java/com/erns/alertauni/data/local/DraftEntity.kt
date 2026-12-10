package com.erns.alertauni.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * BORRADOR: anuncio que el docente está redactando y que todavía NO envió.
 * Se guarda solo (debounce mientras escribe), sobrevive a cerrar la app y
 * nunca se publica automáticamente. Al pulsar Enviar el borrador se elimina
 * y el anuncio pasa a la tabla `pending_post` (otro estado, otra tabla).
 *
 * Portado de la Parte 2; la cuenta ahora es el uid de Supabase (antes, el correo).
 */
@Entity(tableName = "drafts", indices = [Index("cuenta")])
data class DraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cuenta: String,
    val privado: Boolean,
    val cursoId: String?,
    val cursoCodigo: String?,
    /** Estudiantes elegidos (anuncio privado para uno o varios). */
    val estudianteIds: List<String> = emptyList(),
    val estudianteNombres: List<String> = emptyList(),
    val prioridad: Int,
    val titulo: String,
    val contenido: String,
    val permitirComentarios: Boolean,
    val creadoEn: Long,
    val editadoEn: Long
)

@Dao
interface DraftDao {
    @Query("SELECT * FROM drafts WHERE cuenta = :cuenta ORDER BY editadoEn DESC")
    fun observar(cuenta: String): Flow<List<DraftEntity>>

    @Query("SELECT COUNT(*) FROM drafts WHERE cuenta = :cuenta")
    fun contar(cuenta: String): Flow<Int>

    @Query("SELECT * FROM drafts WHERE id = :id AND cuenta = :cuenta")
    suspend fun obtener(id: Long, cuenta: String): DraftEntity?

    @Insert
    suspend fun insertar(draft: DraftEntity): Long

    @Update
    suspend fun actualizar(draft: DraftEntity): Int

    @Query("DELETE FROM drafts WHERE id = :id AND cuenta = :cuenta")
    suspend fun eliminar(id: Long, cuenta: String): Int
}
