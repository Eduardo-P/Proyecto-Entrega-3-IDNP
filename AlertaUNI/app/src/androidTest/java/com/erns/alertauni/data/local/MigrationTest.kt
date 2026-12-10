package com.erns.alertauni.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migraciones 2→3 y 3→4. La 2→3 debe crear las tablas nuevas EXACTAMENTE como Room las
 * espera (lo valida runMigrationsAndValidate contra schemas/3.json) y
 * conservar las notificaciones que ya tenía el usuario.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val nombre = "migracion-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @Test
    fun migra2a3ConservandoNotificaciones() {
        helper.createDatabase(nombre, 2).use { db ->
            db.execSQL(
                "INSERT INTO notificaciones (cursoId, mensaje, fecha) " +
                    "VALUES ('IDNP26A', 'Aviso previo', '2026-12-01 10:00')"
            )
        }

        helper.runMigrationsAndValidate(nombre, 3, true, AppDatabase.MIGRATION_2_3).use { db ->
            db.query("SELECT mensaje FROM notificaciones").use { c ->
                assertEquals(1, c.count)
                c.moveToFirst()
                assertEquals("Aviso previo", c.getString(0))
            }
        }
    }

    /**
     * 3→4: el destinatario único pasa a lista. Un pendiente privado y un borrador que el
     * usuario tenía antes de actualizar la app deben seguir ahí, con su estudiante como
     * lista de un elemento (incluido un nombre con comillas, que debe quedar en JSON válido).
     */
    @Test
    fun migra3a4ConservandoPendientesYBorradores() {
        helper.createDatabase(nombre, 3).use { db ->
            db.execSQL(
                "INSERT INTO pending_post (clientUuid, cuenta, courseCatalogId, courseCode, courseName, title, " +
                    "content, priority, allowComments, isPrivate, receiverId, receiverName, estado, intentos, " +
                    "creadoEn, actualizadoEn) VALUES ('u-1', 'doc', 'IDNP26A', 'IDNP', 'Intro', 'Privado', 'Texto', " +
                    "1, 1, 1, 'est-1', 'Ana \"Anita\" Pérez', 'PENDIENTE', 0, 1, 1)"
            )
            db.execSQL(
                "INSERT INTO pending_post (clientUuid, cuenta, courseCatalogId, courseCode, courseName, title, " +
                    "content, priority, allowComments, isPrivate, receiverId, receiverName, estado, intentos, " +
                    "creadoEn, actualizadoEn) VALUES ('u-2', 'doc', 'IDNP26A', 'IDNP', 'Intro', 'Público', 'Texto', " +
                    "2, 1, 0, NULL, NULL, 'PENDIENTE', 0, 2, 2)"
            )
            db.execSQL(
                "INSERT INTO drafts (cuenta, privado, cursoId, cursoCodigo, estudianteId, estudianteNombre, prioridad, " +
                    "titulo, contenido, permitirComentarios, creadoEn, editadoEn) VALUES " +
                    "('doc', 1, 'IDNP26A', 'IDNP', 'est-2', 'Luis Gómez', 2, 'Borrador', 'C', 1, 1, 1)"
            )
            db.execSQL(
                "INSERT INTO muro_post (cuenta, postId, courseCatalogId, courseCode, courseName, authorId, authorName, " +
                    "title, content, allowComments, countComments, isPrivate, receiverId, receiverName, priority, " +
                    "archivedAt, createdAtMillis, published, clientUuid) VALUES ('doc', 5, 'IDNP26A', 'IDNP', 'Intro', " +
                    "'doc', 'Docente', 'T', 'C', 1, 0, 1, 'est-1', 'Ana Pérez', 1, NULL, 10, 'hoy', NULL)"
            )
        }

        helper.runMigrationsAndValidate(nombre, 4, true, AppDatabase.MIGRATION_3_4).close()

        // Se lee con Room (mismos convertidores que la app) para comprobar el JSON.
        val room = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java, nombre
        ).addMigrations(*AppDatabase.MIGRACIONES).allowMainThreadQueries().build()
        try {
            kotlinx.coroutines.runBlocking {
                val privado = room.pendingPostDao().obtener("u-1")!!
                assertEquals(listOf("est-1"), privado.receiverIds)
                assertEquals(listOf("Ana \"Anita\" Pérez"), privado.receiverNames)
                val publico = room.pendingPostDao().obtener("u-2")!!
                assertEquals(emptyList<String>(), publico.receiverIds)
                val borrador = room.draftDao().observar("doc").first().single()
                assertEquals(listOf("est-2"), borrador.estudianteIds)
                assertEquals(listOf("Luis Gómez"), borrador.estudianteNombres)
                val muro = room.muroPostDao().obtener("doc", 5)!!
                assertEquals(listOf("Ana Pérez"), muro.receiverNames)
            }
        } finally {
            room.close()
        }
    }

    @Test
    fun roomAbreLaBaseMigradaConLasMigracionesDeLaApp() {
        helper.createDatabase(nombre, 2).close()
        val db = Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java,
            nombre
        ).addMigrations(*AppDatabase.MIGRACIONES).build()
        db.openHelper.writableDatabase   // falla si falta una migración o el esquema no coincide
        db.close()
    }
}
