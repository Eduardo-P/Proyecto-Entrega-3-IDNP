package com.erns.alertauni.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Envía UN anuncio pendiente (identificado por su client_uuid).
 *
 * CoroutineWorker: doWork es suspend y corre en Dispatchers.Default por
 * defecto; las llamadas de Room y red son suspend y no bloquean.
 * WorkManager lo ejecuta solo con red (Constraints) y lo vuelve a lanzar si
 * el proceso muere, si se reinicia el teléfono o si devolvemos retry().
 */
@HiltWorker
class PublicarAnuncioWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val publicador: PublicadorPendientes
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val clientUuid = inputData.getString(KEY_CLIENT_UUID) ?: return Result.failure()
        Log.d(TAG, "Intento #${runAttemptCount + 1} de enviar $clientUuid")

        return when (val r = publicador.enviar(clientUuid)) {
            is ResultadoEnvio.Enviado -> Result.success()
            is ResultadoEnvio.Omitido -> {
                Log.d(TAG, "Omitido $clientUuid: ${r.motivo}")
                Result.success()
            }
            is ResultadoEnvio.Fallido -> {
                Log.w(TAG, "Rechazado $clientUuid: ${r.motivo}")
                Result.failure()
            }
            is ResultadoEnvio.Reintentar -> {
                if (runAttemptCount + 1 >= MAX_INTENTOS) {
                    publicador.marcarAgotado(clientUuid, r.motivo)
                    Result.failure()
                } else {
                    Log.d(TAG, "Reintento programado para $clientUuid: ${r.motivo}")
                    Result.retry()
                }
            }
        }
    }

    companion object {
        const val TAG = "PublicarAnuncioWorker"
        const val KEY_CLIENT_UUID = "client_uuid"
        /** Con backoff exponencial desde 15 s, 8 intentos cubren ~1 h de errores del servidor. */
        const val MAX_INTENTOS = 8
    }
}
