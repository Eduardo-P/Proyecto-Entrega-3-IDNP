package com.erns.alertauni

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.erns.alertauni.navigation.AperturaDesdeNotificacion
import com.erns.alertauni.navigation.MainAppNavigation
import com.erns.alertauni.ui.theme.AlertaUNITheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Abierta desde una notificación con la app cerrada: FCM pone post_id en los extras.
        // Si se recrea (rotación), savedInstanceState != null y no se repite la navegación.
        if (savedInstanceState == null) AperturaDesdeNotificacion.recibir(intent)
        // Un solo grafo de navegación (la base llamaba a MainAppNavigation() dos veces:
        // dos NavHost superpuestos, dos ViewModels y dobles descargas).
        setContent {
            AlertaUNITheme {
                MainAppNavigation()
            }
        }
    }

    /** App ya abierta (launchMode singleTop): la notificación tocada llega aquí. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AperturaDesdeNotificacion.recibir(intent)
    }
}
