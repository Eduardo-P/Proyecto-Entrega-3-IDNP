package com.erns.alertauni.data.remote

import com.erns.alertauni.common.callBackend
import com.erns.alertauni.data.model.DeviceTokenRequest
import com.erns.alertauni.data.remote.api.ApiConstants
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Token FCM del dispositivo: se obtiene de Firebase y se asocia (o desasocia) al usuario
 * actual en la tabla device_token mediante service-device-token. El servidor envía los
 * avisos a los tokens de los destinatarios de cada anuncio.
 */
class DeviceTokenDataSource @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    suspend fun tokenActual(): String = FirebaseMessaging.getInstance().token.esperar()

    suspend fun registrar(token: String) {
        supabaseClient.functions.callBackend(ApiConstants.DEVICE_TOKEN, DeviceTokenRequest(token, "register"))
    }

    suspend fun desregistrar(token: String) {
        supabaseClient.functions.callBackend(ApiConstants.DEVICE_TOKEN, DeviceTokenRequest(token, "unregister"))
    }

    /** Invalida el token en Firebase: si el servidor no se enteró del cierre de sesión, FCM lo rechazará y el servidor lo borrará. */
    suspend fun borrarTokenLocal() {
        FirebaseMessaging.getInstance().deleteToken().esperar()
    }
}

/** Espera una Task de Play Services sin bloquear el hilo (sin añadir la dependencia coroutines-play-services). */
private suspend fun <T> Task<T>.esperar(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { t ->
        if (t.isSuccessful) cont.resume(t.result)
        else cont.resumeWithException(t.exception ?: IllegalStateException("Tarea de Firebase cancelada"))
    }
}
