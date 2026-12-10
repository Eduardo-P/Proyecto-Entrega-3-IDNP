package com.erns.alertauni.services

import android.util.Log
import com.erns.alertauni.data.local.NotificacionDao
import com.erns.alertauni.data.model.NotificacionEntity
import com.erns.alertauni.data.di.IoDispatcher
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.erns.alertauni.sync.TokenScheduler
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Recibe los mensajes de FCM.
 *
 * El servidor envía mensajes con bloque `notification` + `data` (post_id) y prioridad alta:
 *  - App en segundo plano o cerrada: Android muestra la notificación solo (canal "anuncios")
 *    y al tocarla abre MainActivity con `post_id` en los extras. Este servicio no se ejecuta.
 *  - App en primer plano: llega a onMessageReceived y la notificación se arma aquí.
 */
@AndroidEntryPoint
class MiFirebaseService : FirebaseMessagingService() {

    @Inject lateinit var dataStoreHelper: DataStoreHelper
    @Inject lateinit var tokenScheduler: TokenScheduler
    @Inject lateinit var notificacionDao: NotificacionDao
    @Inject @IoDispatcher lateinit var io: CoroutineDispatcher

    /** Vive lo que vive el servicio; se cancela en onDestroy. */
    private val scope by lazy { CoroutineScope(SupervisorJob() + io) }

    /** Firebase rota el token (reinstalación, borrado de datos…): se vuelve a registrar en el servidor. */
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Firebase entregó un token nuevo: se programa su registro")
        scope.launch { dataStoreHelper.saveFCMToken(token) }
        tokenScheduler.programarRegistro()
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        val data = remoteMessage.data
        val titulo = remoteMessage.notification?.title ?: data["title"] ?: return
        val resumen = remoteMessage.notification?.body ?: data["body"].orEmpty()
        val postId = data[Notificaciones.EXTRA_POST_ID]?.toLongOrNull()
        Log.d(TAG, "Aviso recibido en primer plano: anuncio $postId")

        Notificaciones.mostrarAnuncio(this, titulo, resumen, postId)
        // Historial local de avisos (tabla `notificaciones` de la app base).
        scope.launch {
            notificacionDao.insertar(
                NotificacionEntity(
                    cursoId = titulo,
                    mensaje = resumen,
                    fecha = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                )
            )
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "FCM"
    }
}
