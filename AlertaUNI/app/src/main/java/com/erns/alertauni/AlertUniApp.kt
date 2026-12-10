package com.erns.alertauni

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * WorkManager se inicializa con la fábrica de Hilt para que los Workers
 * (@HiltWorker) reciban sus dependencias. Por eso en el manifiesto se quita
 * el inicializador automático de WorkManager.
 */
@HiltAndroidApp
class AlertUniApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
