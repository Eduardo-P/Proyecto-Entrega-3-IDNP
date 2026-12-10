package com.erns.alertauni.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.remote.DeviceTokenDataSource
import com.erns.alertauni.domain.manager.DataStoreHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/**
 * Asocia el token FCM de este teléfono al usuario con sesión (service-device-token).
 *
 * Se programa al iniciar sesión y cuando Firebase entrega un token nuevo (onNewToken).
 * Es un Worker y no una corrutina suelta porque onNewToken puede llegar sin red o con la
 * app cerrada: WorkManager lo ejecuta cuando haya conexión, aunque el proceso muera.
 */
@HiltWorker
class RegistrarTokenWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val sesion: SesionBackend,
    private val tokens: DeviceTokenDataSource,
    private val dataStoreHelper: DataStoreHelper
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = try {
        val usuario = sesion.lista()
        if (usuario == null) {
            // Sin sesión no hay a quién asociarlo: se registrará en el próximo inicio de sesión.
            Log.d(TAG, "Sin sesión: no se registra el token")
            Result.success()
        } else {
            val token = tokens.tokenActual()
            tokens.registrar(token)
            dataStoreHelper.saveFCMToken(token)
            Log.d(TAG, "Token FCM registrado para la cuenta actual")
            Result.success()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: BackendException) {
        Log.w(TAG, "El servidor rechazó el token: ${e.errorData.code}")
        if (PublicadorPendientes.esDefinitivo(e.errorData.code)) Result.failure() else Result.retry()
    } catch (e: Exception) {
        Log.d(TAG, "No se pudo registrar el token, se reintentará: ${e.message}")
        Result.retry()
    }

    companion object {
        const val TAG = "RegistrarTokenWorker"
    }
}
