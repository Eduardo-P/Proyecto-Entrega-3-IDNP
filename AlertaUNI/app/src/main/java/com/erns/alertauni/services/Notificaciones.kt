package com.erns.alertauni.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.erns.alertauni.MainActivity
import com.erns.alertauni.R

/**
 * Canal y construcción de las notificaciones de anuncios.
 *
 * El id del canal ("anuncios") es el mismo que pone el servidor en
 * android.notification.channel_id: con la app cerrada Android muestra la notificación
 * en este canal sin ejecutar código nuestro, por eso el canal se crea al iniciar la app.
 */
object Notificaciones {
    const val CANAL_ANUNCIOS = "anuncios"
    /** Extra del Intent con el id del anuncio (FCM pone las claves de `data` como extras). */
    const val EXTRA_POST_ID = "post_id"
    private const val CANAL_BASE_OBSOLETO = "moodle_notificaciones"

    fun crearCanal(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val canal = NotificationChannel(CANAL_ANUNCIOS, "Anuncios", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Nuevos anuncios de tus cursos y mensajes privados de tus docentes"
        }
        manager.createNotificationChannel(canal)
        // El canal genérico de la app base ya no se usa.
        manager.deleteNotificationChannel(CANAL_BASE_OBSOLETO)
    }

    /**
     * Notificación con título y resumen; al tocarla abre MainActivity con el id del anuncio.
     * Se usa cuando la app está en primer plano (en segundo plano la muestra el sistema).
     */
    fun mostrarAnuncio(context: Context, titulo: String, resumen: String, postId: Long?) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            postId?.let { putExtra(EXTRA_POST_ID, it.toString()) }
            // Si la app ya está abierta, llega a onNewIntent en lugar de crear otra pantalla.
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val idNotificacion = postId?.toInt() ?: System.currentTimeMillis().toInt()
        val pendingIntent = PendingIntent.getActivity(
            context, idNotificacion, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notificacion = NotificationCompat.Builder(context, CANAL_ANUNCIOS)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(resumen)
            .setStyle(NotificationCompat.BigTextStyle().bigText(resumen))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        try {
            // Mismo id por anuncio: un aviso repetido del mismo anuncio reemplaza al anterior.
            NotificationManagerCompat.from(context).notify("post", idNotificacion, notificacion)
        } catch (_: SecurityException) {
            // Sin permiso POST_NOTIFICATIONS (Android 13+): no se muestra.
        }
    }
}
