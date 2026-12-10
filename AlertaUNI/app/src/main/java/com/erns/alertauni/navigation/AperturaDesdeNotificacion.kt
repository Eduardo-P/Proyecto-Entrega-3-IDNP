package com.erns.alertauni.navigation

import android.content.Intent
import com.erns.alertauni.services.Notificaciones
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Anuncio que el usuario quiere abrir al tocar una notificación.
 *
 * MainActivity lo deja aquí (onCreate / onNewIntent) y el menú principal navega a él en
 * cuanto existe: si la app estaba cerrada, eso ocurre después de iniciar sesión; si estaba
 * abierta o en segundo plano, de inmediato. Es estado de un solo uso: se consume al navegar.
 */
object AperturaDesdeNotificacion {
    private val _postId = MutableStateFlow<Long?>(null)
    val postId: StateFlow<Long?> = _postId.asStateFlow()

    /** Lee `post_id` del Intent (el que arma la app o el que entrega FCM con la app cerrada). */
    fun recibir(intent: Intent?) {
        val id = intent?.getStringExtra(Notificaciones.EXTRA_POST_ID)?.toLongOrNull() ?: return
        _postId.value = id
        // Se quita del Intent para que una recreación de la Activity no vuelva a abrirlo.
        intent.removeExtra(Notificaciones.EXTRA_POST_ID)
    }

    fun consumir() {
        _postId.value = null
    }
}
