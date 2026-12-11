package com.erns.alertauni.domain.manager

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.erns.alertauni.data.remote.DeviceTokenDataSource
import com.erns.alertauni.data.repository.AuthRepository
import com.erns.alertauni.sync.TokenScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Cierre de sesión completo, usado desde el menú de la cuenta (cabecera) y desde la
 * pantalla de perfil incompleto:
 *  1. Este teléfono deja de recibir los avisos de la cuenta (token FCM fuera del servidor).
 *  2. Se cierra la sesión de Supabase (la que «Recordar cuenta» restauraría).
 *  3. Se limpia la credencial de Google elegida, para que el selector vuelva a aparecer.
 *  4. Se olvidan el rol y la cuenta guardados.
 */
class CierreSesion @Inject constructor(
    private val authRepository: AuthRepository,
    private val dataStoreHelper: DataStoreHelper,
    private val tokenScheduler: TokenScheduler,
    private val deviceTokens: DeviceTokenDataSource
) {
    suspend fun cerrar(context: Context) {
        desvincularToken() // antes del signOut: el servidor necesita la sesión para saber de quién es
        authRepository.signOut()
        dataStoreHelper.clearUserType()
        dataStoreHelper.clearUserUid()
        Log.d(TAG, "Sesión local cerrada")
        limpiarCredencial(context)
    }

    /**
     * Va al final y con límite de tiempo: en algunos teléfonos los Servicios de Google
     * atienden clearCredentialState con una actividad invisible y la respuesta no llega
     * hasta que el usuario toca la pantalla; sin límite, la app se quedaba en el muro.
     * No es imprescindible: el inicio de sesión usa setAutoSelectEnabled(false), así que
     * el selector de cuentas aparece igual.
     */
    private suspend fun limpiarCredencial(context: Context) {
        try {
            withTimeoutOrNull(2_000) {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } ?: Log.w(TAG, "La credencial de Google no respondió a tiempo; se continúa")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo limpiar la credencial: ${e.message}")
        }
    }

    /**
     * Se borra el token en el servidor y además se invalida en Firebase (si no hubo red,
     * FCM lo rechazará en el próximo envío y el servidor lo eliminará). Si otra cuenta
     * inicia sesión sin cerrar la anterior, register_device_token reasigna el token.
     */
    private suspend fun desvincularToken() {
        tokenScheduler.cancelar()
        val token = dataStoreHelper.getFCMToken()
        try {
            if (token.isNotEmpty()) {
                withTimeoutOrNull(5_000) { deviceTokens.desregistrar(token) }
                    ?: Log.w(TAG, "Sin respuesta al desregistrar el token")
            }
            deviceTokens.borrarTokenLocal()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo desvincular el token: ${e.message}")
        }
        dataStoreHelper.clearFCMToken()
    }

    private companion object {
        const val TAG = "CierreSesion"
    }
}
