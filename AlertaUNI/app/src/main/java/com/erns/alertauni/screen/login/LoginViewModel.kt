package com.erns.alertauni.screen.login

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.erns.alertauni.data.model.BackendException
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.BuildConfig
import com.erns.alertauni.data.model.GoogleAccountRequest
import com.erns.alertauni.data.remote.DeviceTokenDataSource
import com.erns.alertauni.data.repository.AuthRepository
import com.erns.alertauni.sync.TokenScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val application: Application,
    private val authRepository: AuthRepository,
    private val dataStoreHelper: DataStoreHelper,
    private val tokenScheduler: TokenScheduler,
    private val deviceTokens: DeviceTokenDataSource
) : AndroidViewModel(application) {
    private val TAG = "LoginViewModel"

    sealed class AuthState {
        object Loading : AuthState()
        object Unauthenticated : AuthState()
        object IncompleteProfile : AuthState() // Correo no registrado en AlertaUNI
        object Authenticated : AuthState()     // Flujo completo
        data class Error(val message: String) : AuthState()
    }

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState
    private val _googleAccountRequest = MutableStateFlow<GoogleAccountRequest?>(null)
    val googleAccountRequest: StateFlow<GoogleAccountRequest?> = _googleAccountRequest.asStateFlow()
    private val _rememberMe = MutableStateFlow(false)
    val rememberMe: StateFlow<Boolean> = _rememberMe.asStateFlow()

    val userTypeMenu = mapOf(
        "PROFESSOR" to "Docente",
        "STUDENT" to "Estudiante"
    )

    init {
        viewModelScope.launch {
            dataStoreHelper.clearUserType()
        }
    }

    fun startSessionWithGoogle(context: Context) {
        Log.d(TAG, "Iniciando sesión con Google...")
        val credentialManager = CredentialManager.create(context)

        // 1. Configurar las opciones de Google ID
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false) // <-- ¡Cámbialo a FALSE para que no falle en el emulador!
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(false) // Evita que parpadee seleccionando una cuenta automáticamente si hay varias
            .build()

        // 2. Crear la solicitud general
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        // 3. Ejecutar la solicitud dentro de una corrutina
        viewModelScope.launch {
            try {
                val result = credentialManager.getCredential(
                    context = context,
                    request = request
                )

                // 4. Extraer la credencial de Google
                val googleIdTokenCredential =
                    GoogleIdTokenCredential.createFrom(result.credential.data)

                val googleIdToken = googleIdTokenCredential.idToken
                val firstname = googleIdTokenCredential.givenName ?: ""
                val surname = googleIdTokenCredential.familyName ?: ""

                authRepository.signInSupaWithGoogle(googleIdToken).onSuccess {
                    val email = it.email ?: ""
                    dataStoreHelper.saveEmail(email)
                    dataStoreHelper.saveUserUid(it.id)   // clave de cuenta en Room
                    dataStoreHelper.setFirstname(firstname)
                    dataStoreHelper.setSurname(surname)
                    authRepository.checkProfile().onSuccess { profile ->
                        Log.d(TAG, "Success check profile user_email: ${profile.user_email}")
                        Log.d(TAG, "Success check profile user_type: ${profile.user_type}")

                        dataStoreHelper.setUserType(profile.user_type)
                        // Asocia este teléfono a la cuenta para recibir avisos (Worker con red).
                        tokenScheduler.programarRegistro()
                        _authState.value = AuthState.Authenticated

                    }.onFailure {
                        Log.e(TAG, "Fail check profile: ${it.message}")
                        val code = (it as? BackendException)?.errorData?.code
                        _authState.value = if (code == "PROFILE_NOT_FOUND" || code == "PROFILE_INCOMPLETE") {
                            // Correo no precargado: el rol lo define el backend, no el usuario.
                            AuthState.IncompleteProfile
                        } else {
                            authRepository.signOut()
                            AuthState.Error("No se pudo verificar tu cuenta. Revisa tu conexión e inténtalo de nuevo.")
                        }
                    }

                }.onFailure { e ->
                    Log.e(TAG, "Error signing in with Google $e")
                    _authState.value = AuthState.Unauthenticated
                }

            } catch (e: NoCredentialException) {
                Log.e(TAG, "No credential found", e)
                _authState.value = AuthState.Unauthenticated
            } catch (e: GetCredentialException) {
                e.printStackTrace()
            }
        }
    }

    fun getUserInfo() {
        viewModelScope.launch {
            val googleAccountRequest = GoogleAccountRequest(
                email = dataStoreHelper.getEmail(),
                firstname = dataStoreHelper.getFirstname(),
                surname = dataStoreHelper.getSurname(),
                user_type = dataStoreHelper.getUserType()
            )
            _googleAccountRequest.value = googleAccountRequest
        }

    }

    /** Vuelve al estado inicial una vez que la pantalla consumió el resultado. */
    fun resetAuthState() {
        _authState.value = AuthState.Unauthenticated
    }

    /**
     * Cierra la sesión de Supabase y limpia la credencial de Google elegida,
     * para que el selector de cuentas vuelva a aparecer en el próximo intento.
     */
    fun signOut(context: Context, onDone: () -> Unit) {
        viewModelScope.launch {
            desvincularToken() // antes del signOut: el servidor necesita la sesión para saber de quién es
            authRepository.signOut()
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo limpiar la credencial: ${e.message}")
            }
            dataStoreHelper.clearUserType()
            dataStoreHelper.clearUserUid()
            _authState.value = AuthState.Unauthenticated
            onDone()
        }
    }

    private fun checkSession2() {
        viewModelScope.launch {
            val remember = dataStoreHelper.getRememberMe()
            _rememberMe.value = remember
        }
    }

    fun setRememberMe(value: Boolean) {
        _rememberMe.value = value
        viewModelScope.launch(Dispatchers.IO) {
            dataStoreHelper.saveRememberMe(value)
        }
    }


    /**
     * Al cerrar sesión este teléfono deja de recibir los avisos de la cuenta: se borra el
     * token en el servidor y además se invalida en Firebase (si no hubo red, FCM lo
     * rechazará en el próximo envío y el servidor lo eliminará). Si otra cuenta inicia
     * sesión sin cerrar la anterior, register_device_token reasigna el token a la nueva.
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
}
