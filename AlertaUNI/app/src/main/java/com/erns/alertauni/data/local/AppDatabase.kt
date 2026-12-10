package com.erns.alertauni.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.erns.alertauni.data.model.NotificacionEntity

/**
 * Base local de la app.
 *
 * - v2: `notificaciones` (proyecto base).
 * - v3: `muro_post` (anuncios publicados), `drafts` (borradores) y
 *       `pending_post` (pendientes de envío).
 * - v4: un anuncio privado puede ir a VARIOS estudiantes: `receiverId/receiverName`
 *       (muro_post, pending_post) y `estudianteId/estudianteNombre` (drafts) pasan a
 *       listas JSON `receiverIds/receiverNames` y `estudianteIds/estudianteNombres`.
 *
 * Cada cambio de versión lleva una Migration real; nunca se usa
 * fallbackToDestructiveMigration, para no borrar notificaciones ni
 * borradores ni, sobre todo, anuncios pendientes que aún no llegaron al servidor.
 */
@Database(
    entities = [
        NotificacionEntity::class,
        MuroPostEntity::class,
        DraftEntity::class,
        PendingPostEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(Convertidores::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun notificacionDao(): NotificacionDao
    abstract fun muroPostDao(): MuroPostDao
    abstract fun draftDao(): DraftDao
    abstract fun pendingPostDao(): PendingPostDao

    companion object {
        const val NOMBRE = "notificaciones-db"

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `muro_post` (`cuenta` TEXT NOT NULL, `postId` INTEGER NOT NULL, " +
                        "`courseCatalogId` TEXT NOT NULL, `courseCode` TEXT NOT NULL, `courseName` TEXT NOT NULL, " +
                        "`authorId` TEXT NOT NULL, `authorName` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, `allowComments` INTEGER NOT NULL, `countComments` INTEGER NOT NULL, " +
                        "`isPrivate` INTEGER NOT NULL, `receiverId` TEXT, `receiverName` TEXT, " +
                        "`priority` INTEGER NOT NULL, `archivedAt` TEXT, `createdAtMillis` INTEGER NOT NULL, " +
                        "`published` TEXT NOT NULL, `clientUuid` TEXT, PRIMARY KEY(`cuenta`, `postId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_muro_post_cuenta_createdAtMillis` " +
                        "ON `muro_post` (`cuenta`, `createdAtMillis`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `drafts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`cuenta` TEXT NOT NULL, `privado` INTEGER NOT NULL, `cursoId` TEXT, `cursoCodigo` TEXT, " +
                        "`estudianteId` TEXT, `estudianteNombre` TEXT, `prioridad` INTEGER NOT NULL, " +
                        "`titulo` TEXT NOT NULL, `contenido` TEXT NOT NULL, `permitirComentarios` INTEGER NOT NULL, " +
                        "`creadoEn` INTEGER NOT NULL, `editadoEn` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_cuenta` ON `drafts` (`cuenta`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_post` (`clientUuid` TEXT NOT NULL, `cuenta` TEXT NOT NULL, " +
                        "`courseCatalogId` TEXT NOT NULL, `courseCode` TEXT NOT NULL, `courseName` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `priority` INTEGER NOT NULL, " +
                        "`allowComments` INTEGER NOT NULL, `isPrivate` INTEGER NOT NULL, `receiverId` TEXT, " +
                        "`receiverName` TEXT, `estado` TEXT NOT NULL, `intentos` INTEGER NOT NULL, " +
                        "`ultimoError` TEXT, `serverPostId` INTEGER, `creadoEn` INTEGER NOT NULL, " +
                        "`actualizadoEn` INTEGER NOT NULL, PRIMARY KEY(`clientUuid`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pending_post_cuenta_estado` " +
                        "ON `pending_post` (`cuenta`, `estado`)"
                )
            }
        }

        /** Valor de una columna de texto como arreglo JSON de un elemento (o vacío si es NULL). */
        private fun lista(col: String) =
            "CASE WHEN $col IS NULL OR $col = '' THEN '[]' ELSE " +
                "'[\"' || replace(replace($col, '\\', '\\\\'), '\"', '\\\"') || '\"]' END"

        /**
         * v3 → v4: de un destinatario a una lista. SQLite (Android < 14) no permite quitar
         * columnas, así que cada tabla se recrea y se copian sus filas convirtiendo el valor
         * único en un arreglo JSON. Se conservan pendientes y borradores (nada se pierde).
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE `muro_post_new` (`cuenta` TEXT NOT NULL, `postId` INTEGER NOT NULL, " +
                        "`courseCatalogId` TEXT NOT NULL, `courseCode` TEXT NOT NULL, `courseName` TEXT NOT NULL, " +
                        "`authorId` TEXT NOT NULL, `authorName` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, `allowComments` INTEGER NOT NULL, `countComments` INTEGER NOT NULL, " +
                        "`isPrivate` INTEGER NOT NULL, `receiverIds` TEXT NOT NULL, `receiverNames` TEXT NOT NULL, " +
                        "`priority` INTEGER NOT NULL, `archivedAt` TEXT, `createdAtMillis` INTEGER NOT NULL, " +
                        "`published` TEXT NOT NULL, `clientUuid` TEXT, PRIMARY KEY(`cuenta`, `postId`))"
                )
                db.execSQL(
                    "INSERT INTO `muro_post_new` SELECT cuenta, postId, courseCatalogId, courseCode, courseName, " +
                        "authorId, authorName, title, content, allowComments, countComments, isPrivate, " +
                        "${lista("receiverId")}, ${lista("receiverName")}, priority, archivedAt, createdAtMillis, " +
                        "published, clientUuid FROM `muro_post`"
                )
                db.execSQL("DROP TABLE `muro_post`")
                db.execSQL("ALTER TABLE `muro_post_new` RENAME TO `muro_post`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_muro_post_cuenta_createdAtMillis` " +
                        "ON `muro_post` (`cuenta`, `createdAtMillis`)"
                )

                db.execSQL(
                    "CREATE TABLE `drafts_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`cuenta` TEXT NOT NULL, `privado` INTEGER NOT NULL, `cursoId` TEXT, `cursoCodigo` TEXT, " +
                        "`estudianteIds` TEXT NOT NULL, `estudianteNombres` TEXT NOT NULL, `prioridad` INTEGER NOT NULL, " +
                        "`titulo` TEXT NOT NULL, `contenido` TEXT NOT NULL, `permitirComentarios` INTEGER NOT NULL, " +
                        "`creadoEn` INTEGER NOT NULL, `editadoEn` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `drafts_new` SELECT id, cuenta, privado, cursoId, cursoCodigo, " +
                        "${lista("estudianteId")}, ${lista("estudianteNombre")}, prioridad, titulo, contenido, " +
                        "permitirComentarios, creadoEn, editadoEn FROM `drafts`"
                )
                db.execSQL("DROP TABLE `drafts`")
                db.execSQL("ALTER TABLE `drafts_new` RENAME TO `drafts`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drafts_cuenta` ON `drafts` (`cuenta`)")

                db.execSQL(
                    "CREATE TABLE `pending_post_new` (`clientUuid` TEXT NOT NULL, `cuenta` TEXT NOT NULL, " +
                        "`courseCatalogId` TEXT NOT NULL, `courseCode` TEXT NOT NULL, `courseName` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `content` TEXT NOT NULL, `priority` INTEGER NOT NULL, " +
                        "`allowComments` INTEGER NOT NULL, `isPrivate` INTEGER NOT NULL, `receiverIds` TEXT NOT NULL, " +
                        "`receiverNames` TEXT NOT NULL, `estado` TEXT NOT NULL, `intentos` INTEGER NOT NULL, " +
                        "`ultimoError` TEXT, `serverPostId` INTEGER, `creadoEn` INTEGER NOT NULL, " +
                        "`actualizadoEn` INTEGER NOT NULL, PRIMARY KEY(`clientUuid`))"
                )
                db.execSQL(
                    "INSERT INTO `pending_post_new` SELECT clientUuid, cuenta, courseCatalogId, courseCode, courseName, " +
                        "title, content, priority, allowComments, isPrivate, ${lista("receiverId")}, " +
                        "${lista("receiverName")}, estado, intentos, ultimoError, serverPostId, creadoEn, " +
                        "actualizadoEn FROM `pending_post`"
                )
                db.execSQL("DROP TABLE `pending_post`")
                db.execSQL("ALTER TABLE `pending_post_new` RENAME TO `pending_post`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pending_post_cuenta_estado` " +
                        "ON `pending_post` (`cuenta`, `estado`)"
                )
            }
        }

        val MIGRACIONES = arrayOf(MIGRATION_2_3, MIGRATION_3_4)

        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Única instancia en el proceso (la usan Hilt, el Worker y MiFirebaseService). */
        @JvmStatic
        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    NOMBRE
                ).addMigrations(*MIGRACIONES).build().also { INSTANCE = it }
            }
        }
    }
}
