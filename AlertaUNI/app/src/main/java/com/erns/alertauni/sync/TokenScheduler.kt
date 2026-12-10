package com.erns.alertauni.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Programa el registro del token FCM: un único trabajo (REPLACE: si llega otro token
 * u otro inicio de sesión, vale el último), solo con red y con reintentos crecientes.
 */
@Singleton
class TokenScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun programarRegistro() {
        val request = OneTimeWorkRequestBuilder<RegistrarTokenWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .addTag(RegistrarTokenWorker.TAG)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelar() {
        WorkManager.getInstance(context).cancelUniqueWork(NOMBRE)
    }

    private companion object {
        const val NOMBRE = "registrar_token_fcm"
    }
}
