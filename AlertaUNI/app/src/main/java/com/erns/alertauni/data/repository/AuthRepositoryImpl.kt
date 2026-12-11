package com.erns.alertauni.data.repository

import android.util.Log
import com.erns.alertauni.common.AppEvent
import com.erns.alertauni.common.AppEventManager
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.UserProfile
import com.erns.alertauni.data.remote.AuthDataSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import io.github.jan.supabase.gotrue.providers.Google
import io.github.jan.supabase.gotrue.providers.builtin.IDToken
import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val supabaseClient: SupabaseClient,
    private val authDataSource: AuthDataSource
) : AuthRepository {

    override suspend fun signInSupaWithGoogle(googleIdToken: String): Result<UserInfo> {
        return try {
            supabaseClient.auth.signInWith(IDToken) {
                idToken = googleIdToken
                provider = Google
            }
            // 2. If it didn't throw an error, your session is now active!
            // Grab the fully parsed user details profile (ID, email, metadata, etc.)
            val user = supabaseClient.auth.currentUserOrNull()
                ?: throw Exception("Session created, but user data is missing")
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun checkProfile(): Result<UserProfile> {
        return try {
            val success = authDataSource.callCheckProfileEndpoint()
            Result.success(success.data)
        } catch (e: BackendException) {
            if (e.errorData.code == "PROFILE_NOT_FOUND") {
                // Disparamos el evento global de navegación asíncronamente
                AppEventManager.emit(AppEvent.NavigateToCompleteProfile)
            }
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * signOut avisa al servidor; sin red o con red lenta podría tardar mucho y dejar al
     * usuario esperando en el muro. Con un límite de 3 s, si no responde se borra la
     * sesión local igual (el servidor la invalidará al expirar).
     */
    override suspend fun signOut() {
        try {
            withTimeoutOrNull(3_000) { supabaseClient.auth.signOut() }
                ?: run {
                    Log.w("AuthRepository", "signOut sin respuesta: se borra la sesión local")
                    supabaseClient.auth.clearSession()
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuthRepository", "signOut: ${e.message}")
            runCatching { supabaseClient.auth.clearSession() }
        }
    }


}