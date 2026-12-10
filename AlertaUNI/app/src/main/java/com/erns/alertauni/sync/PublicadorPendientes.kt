package com.erns.alertauni.sync

import io.github.jan.supabase.gotrue.user.UserInfo
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlin.time.Duration.Companion.seconds
import android.util.Log
import com.erns.alertauni.data.local.EstadoEnvio
import com.erns.alertauni.data.local.PendingPostDao
import com.erns.alertauni.data.local.toMuro
import com.erns.alertauni.data.model.BackendException
import com.erns.alertauni.data.model.PublishPostRequest
import com.erns.alertauni.data.remote.PostDataSource
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.gotrue.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Resultado de un intento de envío, que el Worker traduce a Result de WorkManager. */
sealed interface ResultadoEnvio {
    /** El servidor lo confirmó (o ya existía: reintento idempotente). */
    data class Enviado(val postId: Long, val duplicado: Boolean) : ResultadoEnvio
    /** Fallo transitorio (red, servidor): reintentar con backoff. */
    data class Reintentar(val motivo: String) : ResultadoEnvio
    /** Rechazo definitivo (datos inválidos, sin permiso): no reintentar solo. */
    data class Fallido(val motivo: String) : ResultadoEnvio
    /** Nada que hacer: no existe, ya enviado, en ERROR o es de otra cuenta. */
    data class Omitido(val motivo: String) : ResultadoEnvio
}

/**
 * Lógica de un intento de envío, separada del Worker para poder probarla.
 */
class PublicadorPendientes @Inject constructor(
    private val pendingDao: PendingPostDao,
    private val postDataSource: PostDataSource,
    private val supabaseClient: SupabaseClient
) {
    private val TAG = "PublicadorPendientes"

    /**
     * Deja lista la sesión de Supabase para llamar al servidor desde segundo plano.
     *
     *  1. App cerrada → el Worker corre en un proceso nuevo y supabase-kt carga la sesión
     *     guardada al iniciar: basta esperar a que termine (awaitInitialization).
     *  2. App en segundo plano con el proceso vivo → supabase-kt 2.5 (onStop del ciclo de
     *     vida del proceso) detiene el auto-refresh y deja el estado en LoadingFromStorage;
     *     solo lo recarga al volver a primer plano. Sin este paso, awaitInitialization
     *     esperaría para siempre y el anuncio nunca se enviaría. Se recarga aquí, sin
     *     arrancar el auto-refresh.
     *  3. Si el token vence en menos de un minuto (p. ej. más de 1 h en segundo plano),
     *     se renueva antes de llamar.
     */
    private suspend fun sesionLista(): UserInfo? {
        val auth = supabaseClient.auth
        val inicializada = withTimeoutOrNull(ESPERA_SESION_MS) { auth.awaitInitialization() } != null
        if (!inicializada) {
            Log.d(TAG, "Sesión no cargada (app en segundo plano): se recarga desde el almacenamiento")
            auth.loadFromStorage(autoRefresh = false)
        }
        val sesion = auth.currentSessionOrNull() ?: return null
        if (sesion.expiresAt <= Clock.System.now() + 60.seconds) {
            Log.d(TAG, "Token por vencer: se renueva antes de enviar")
            auth.refreshCurrentSession()
        }
        return auth.currentUserOrNull()
    }

    suspend fun enviar(clientUuid: String): ResultadoEnvio {
        val p = pendingDao.obtener(clientUuid)
            ?: return ResultadoEnvio.Omitido("no existe (descartado)")
        if (p.estado == EstadoEnvio.ENVIADO) return ResultadoEnvio.Omitido("ya enviado")
        if (p.estado == EstadoEnvio.ERROR) return ResultadoEnvio.Omitido("en ERROR: espera reintento manual")

        val usuario = try {
            sesionLista()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No se pudo renovar el token (sin red a mitad, etc.): se reintenta luego.
            return ResultadoEnvio.Reintentar("sesión no disponible: ${e.message}")
        }
        if (usuario == null || usuario.id != p.cuenta) {
            // Sesión cerrada o de otra cuenta: queda PENDIENTE y se reanuda
            // cuando su dueño vuelva a iniciar sesión (reanudarPendientes).
            return ResultadoEnvio.Omitido("la sesión no es la del autor")
        }

        pendingDao.cambiarEstado(clientUuid, EstadoEnvio.ENVIANDO, ahora())
        return try {
            val respuesta = postDataSource.publish(
                PublishPostRequest(
                    clientUuid = p.clientUuid,
                    courseCatalogId = p.courseCatalogId,
                    title = p.title,
                    content = p.content,
                    priority = p.priority,
                    allowComments = p.allowComments,
                    isPrivate = p.isPrivate,
                    receiverPrivate = p.receiverId
                )
            )
            // El anuncio real entra al muro y el pendiente pasa a ENVIADO (una transacción).
            pendingDao.confirmarEnvio(clientUuid, respuesta.data.toMuro(p.cuenta), ahora())
            Log.d(TAG, "Confirmado $clientUuid → post ${respuesta.data.id} (duplicado=${respuesta.duplicate})")
            ResultadoEnvio.Enviado(respuesta.data.id.toLong(), respuesta.duplicate)
        } catch (e: CancellationException) {
            // WorkManager detuvo el trabajo (p. ej. se perdió la red): vuelve a PENDIENTE.
            withContext(NonCancellable) {
                pendingDao.cambiarEstado(clientUuid, EstadoEnvio.PENDIENTE, ahora())
            }
            throw e
        } catch (e: BackendException) {
            val motivo = "${e.errorData.code}: ${e.errorData.message}"
            if (esDefinitivo(e.errorData.code)) {
                pendingDao.registrarFallo(clientUuid, EstadoEnvio.ERROR, motivo, ahora())
                ResultadoEnvio.Fallido(motivo)
            } else {
                pendingDao.registrarFallo(clientUuid, EstadoEnvio.PENDIENTE, motivo, ahora())
                ResultadoEnvio.Reintentar(motivo)
            }
        } catch (e: Exception) {
            // Sin respuesta (red caída a mitad, timeout): no sabemos si el servidor
            // insertó. Reintentar es seguro gracias a client_uuid UNIQUE.
            val motivo = e.message ?: e.javaClass.simpleName
            pendingDao.registrarFallo(clientUuid, EstadoEnvio.PENDIENTE, motivo, ahora())
            ResultadoEnvio.Reintentar(motivo)
        }
    }

    /** Marca como ERROR tras agotar los reintentos automáticos. */
    suspend fun marcarAgotado(clientUuid: String, motivo: String) {
        pendingDao.registrarFallo(clientUuid, EstadoEnvio.ERROR, "Sin éxito tras varios intentos: $motivo", ahora())
    }

    private fun ahora() = System.currentTimeMillis()

    companion object {
        /** Códigos del backend que no se arreglan reintentando. */
        private val DEFINITIVOS = setOf(
            "INVALID_DATA", "BAD_JSON", "INVALID_REFERENCE", "FORBIDDEN",
            "CLIENT_UUID_CONFLICT", "PROFILE_NOT_FOUND", "PROFILE_INCOMPLETE", "BAD_REQUEST"
        )

        fun esDefinitivo(code: String): Boolean = code in DEFINITIVOS

        /** Espera máxima a que supabase-kt cargue la sesión en un proceso recién iniciado. */
        const val ESPERA_SESION_MS = 3_000L
    }
}
