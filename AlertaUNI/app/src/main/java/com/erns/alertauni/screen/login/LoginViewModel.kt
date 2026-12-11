package com.erns.alertauni.screen.login

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.erns.alertauni.BuildConfig
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.GoogleAccountRequest
import com.erns.alertauni.data.repository.AuthRepository
import com.erns.alertauni.domain.manager.CierreSesion
import com.erns.alertauni.domain.manager.DataStoreHelper
import com.erns.alertauni.sync.SesionBackend
import com.erns.alertauni.sync.TokenScheduler
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LoginViewModel @Inject constructor(
    application: Application,
    private val authRepository: AuthRepository,
    private val dataStoreHelper: DataStoreHelper,
    private val tokenScheduler: TokenScheduler,
    private val sesionBackend: SesionBackend,
    private val cierreSesion: CierreSesion
) : AndroidViewModel(application) {
    private val TAG = "LoginViewModel"

    sealed class AuthState {
        /** Al abrir: se comprueba si hay una sesión recordada. */
        object Loading : AuthState()
        object Unauthenticated : AuthState()
        /** Se eligió la cuenta y se está verificando con el servidor: botón deshabilitado. */
        object Verificando : AuthState()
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

    init {
        viewModelScope.launch { restaurarSesion() }
    }

    /**
     * «Recordar cuenta»: si estaba marcada y supabase-kt conserva la sesión de la misma
     * cuenta, se entra sin volver a elegir la cuenta de Google. Si no, se olvida el rol
     * guardado y se muestra el botón de inicio de sesión (comportamiento de la base).
     */
    private suspend fun restaurarSesion() {
        val recordar = dataStoreHelper.getRememberMe()
        _rememberMe.value = recordar
        if (recordar) {
            val usuario = try {
                sesionBackend.lista()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo recuperar la sesión guardada: ${e.message}")
                null
            }
            if (usuario != null && usuario.id == dataStoreHelper.getUserUid()) {
                Log.d(TAG, "Sesión recordada: se entra sin elegir la cuenta")
                completarIngreso(sinConexionUsaGuardado = true)
                return
            }
        }
        dataStoreHelper.clearUserType()
        _authState.value = AuthState.Unauthenticated
    }

    fun startSessionWithGoogle(context: Context) {
        if (_authState.value == AuthState.Verificando) return // evita dos selectores seguidos
        Log.d(TAG, "Iniciando sesión con Google...")
        val credentialManager = CredentialManager.create(context)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false) // false: en el emulador no hay cuentas autorizadas previas
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setAutoSelectEnabled(false) // con varias cuentas, que el usuario elija
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        viewModelScope.launch {
            try {
                val result = credentialManager.getCredential(context = context, request = request)
                _authState.value = AuthState.Verificando

                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(result.credential.data)
                val firstname = googleIdTokenCredential.givenName ?: ""
                val surname = googleIdTokenCredential.familyName ?: ""

                authRepository.signInSupaWithGoogle(googleIdTokenCredential.idToken)
                    .onSuccess {
                        dataStoreHelper.saveEmail(it.email ?: "")
                        dataStoreHelper.saveUserUid(it.id)   // clave de cuenta en Room
                        dataStoreHelper.setFirstname(firstname)
                        dataStoreHelper.setSurname(surname)
                        completarIngreso(sinConexionUsaGuardado = false)
                    }
                    .onFailure { e ->
                        Log.e(TAG, "Error al iniciar sesión en Supabase: $e")
                        _authState.value = AuthState.Error(
                            "No se pudo iniciar sesión. Revisa tu conexión e inténtalo de nuevo."
                        )
                    }
            } catch (e: GetCredentialCancellationException) {
                // El usuario cerró el selector de cuentas: no es un error, no se avisa.
                Log.d(TAG, "Selector de cuentas cancelado")
                _authState.value = AuthState.Unauthenticated
            } catch (e: NoCredentialException) {
                Log.e(TAG, "No hay cuentas de Google en el teléfono", e)
                _authState.value = AuthState.Error(
                    "No hay ninguna cuenta de Google en este teléfono. Agrega una desde Ajustes."
                )
            } catch (e: GetCredentialException) {
                Log.e(TAG, "Error de Google al elegir la cuenta", e)
                _authState.value = AuthState.Error(
                    "Google no pudo completar el inicio de sesión. Inténtalo de nuevo."
                )
            }
        }
    }

    /**
     * Pide el rol al servidor y deja la cuenta lista. Al restaurar una sesión recordada
     * sin conexión se usa el rol guardado: el muro se muestra desde Room.
     */
    private suspend fun completarIngreso(sinConexionUsaGuardado: Boolean) {
        _authState.value = AuthState.Verificando
        authRepository.checkProfile()
            .onSuccess { profile ->
                Log.d(TAG, "Perfil verificado: user_type=${profile.user_type}")
                dataStoreHelper.setUserType(profile.user_type)
                // Asocia este teléfono a la cuenta para recibir avisos (Worker con red).
                tokenScheduler.programarRegistro()
                _authState.value = AuthState.Authenticated
            }
            .onFailure {
                Log.e(TAG, "Fail check profile: ${it.message}")
                val code = (it as? BackendException)?.errorData?.code
                val guardado = dataStoreHelper.getUserType()
                _authState.value = when {
                    // Correo no precargado: el rol lo define el backend, no el usuario.
                    code == "PROFILE_NOT_FOUND" || code == "PROFILE_INCOMPLETE" -> AuthState.IncompleteProfile
                    sinConexionUsaGuardado && it !is BackendException && !guardado.isNullOrEmpty() ->
                        AuthState.Authenticated
                    else -> {
                        authRepository.signOut()
                        AuthState.Error("No se pudo verificar tu cuenta. Revisa tu conexión e inténtalo de nuevo.")
                    }
                }
            }
    }

    fun getUserInfo() {
        viewModelScope.launch {
            _googleAccountRequest.value = GoogleAccountRequest(
                email = dataStoreHelper.getEmail(),
                firstname = dataStoreHelper.getFirstname(),
                surname = dataStoreHelper.getSurname(),
                user_type = dataStoreHelper.getUserType()
            )
        }
    }

    /** Vuelve al estado inicial una vez que la pantalla consumió el resultado. */
    fun resetAuthState() {
        _authState.value = AuthState.Unauthenticated
    }

    /** Desde la pantalla de perfil incompleto («Usar otra cuenta»). */
    fun signOut(context: Context, onDone: () -> Unit) {
        viewModelScope.launch {
            cierreSesion.cerrar(context)
            _authState.value = AuthState.Unauthenticated
            onDone()
        }
    }

    fun setRememberMe(value: Boolean) {
        _rememberMe.value = value
        viewModelScope.launch(Dispatchers.IO) {
            dataStoreHelper.saveRememberMe(value)
        }
    }
}
