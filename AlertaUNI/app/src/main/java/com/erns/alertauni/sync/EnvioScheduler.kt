package com.erns.alertauni.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Programa el envío de un pendiente. Interfaz para poder reemplazarla en tests. */
interface EnvioScheduler {
    fun programar(clientUuid: String)
    fun cancelar(clientUuid: String)
}

/**
 * WorkManager garantiza que el envío se ejecute aunque el usuario cierre la
 * app o reinicie el teléfono (persiste la cola en su propia base de datos):
 *  - Constraints(CONNECTED): no corre sin red; se dispara solo al volver.
 *  - enqueueUniqueWork(nombre por client_uuid, KEEP): un solo trabajo por
 *    anuncio aunque se programe varias veces.
 *  - Backoff exponencial ante errores transitorios del servidor.
 */
@Singleton
class WorkManagerEnvioScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) : EnvioScheduler {

    override fun programar(clientUuid: String) {
        val request = OneTimeWorkRequestBuilder<PublicarAnuncioWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .setInputData(workDataOf(PublicarAnuncioWorker.KEY_CLIENT_UUID to clientUuid))
            .addTag(PublicarAnuncioWorker.TAG)
            .build()

        WorkManager.getInstance(context)
            .enqueueUniqueWork(nombreUnico(clientUuid), ExistingWorkPolicy.KEEP, request)
    }

    override fun cancelar(clientUuid: String) {
        WorkManager.getInstance(context).cancelUniqueWork(nombreUnico(clientUuid))
    }

    private fun nombreUnico(clientUuid: String) = "publicar_anuncio_$clientUuid"
}
