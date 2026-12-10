package com.erns.alertauni.sync

import android.util.Log
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * Deja lista la sesión de Supabase para llamar al servidor desde segundo plano
 * (Workers de envío de anuncios y de registro del token FCM).
 *
 *  1. App cerrada → el Worker corre en un proceso nuevo y supabase-kt carga la sesión
 *     guardada al iniciar: basta esperar a que termine (awaitInitialization).
 *  2. App en segundo plano con el proceso vivo → supabase-kt 2.5 (onStop del ciclo de
 *     vida del proceso) detiene el auto-refresh y deja el estado en LoadingFromStorage;
 *     solo lo recarga al volver a primer plano. Sin este paso, awaitInitialization
 *     esperaría para siempre. Se recarga aquí, sin arrancar el auto-refresh.
 *  3. Si el token vence en menos de un minuto (p. ej. más de 1 h en segundo plano),
 *     se renueva antes de llamar.
 */
class SesionBackend @Inject constructor(
    private val supabaseClient: SupabaseClient
) {
    /** Usuario con sesión válida, o null si no hay sesión (cerró sesión / nunca entró). */
    suspend fun lista(): UserInfo? {
        val auth = supabaseClient.auth
        val inicializada = withTimeoutOrNull(ESPERA_SESION_MS) { auth.awaitInitialization() } != null
        if (!inicializada) {
            Log.d(TAG, "Sesión no cargada (app en segundo plano): se recarga desde el almacenamiento")
            auth.loadFromStorage(autoRefresh = false)
        }
        val sesion = auth.currentSessionOrNull() ?: return null
        if (sesion.expiresAt <= Clock.System.now() + 60.seconds) {
            Log.d(TAG, "Token por vencer: se renueva antes de llamar")
            auth.refreshCurrentSession()
        }
        return auth.currentUserOrNull()
    }

    companion object {
        private const val TAG = "SesionBackend"

        /** Espera máxima a que supabase-kt cargue la sesión en un proceso recién iniciado. */
        const val ESPERA_SESION_MS = 3_000L
    }
}
