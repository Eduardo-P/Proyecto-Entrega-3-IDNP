package com.erns.alertauni.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La migración 2→3 debe crear las tablas nuevas EXACTAMENTE como Room las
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
