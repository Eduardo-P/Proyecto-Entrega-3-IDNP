package com.erns.alertauni.common

import com.erns.alertauni.data.model.BackendError
import com.erns.alertauni.data.model.BackendException
import io.github.jan.supabase.exceptions.BadRequestRestException
import io.github.jan.supabase.exceptions.NotFoundRestException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.exceptions.UnauthorizedRestException
import io.github.jan.supabase.functions.Functions
import io.ktor.client.statement.HttpResponse
import kotlinx.serialization.json.Json

private val errorJson = Json { ignoreUnknownKeys = true }

/**
 * Convierte cualquier respuesta de error de una Edge Function en
 * BackendException con el {code, message} que devuelve el servidor.
 * Los fallos de red (sin conexión, timeout) NO se convierten: siguen siendo
 * excepciones de red, y quien llama decide reintentar.
 */
fun RestException.toBackendException(): BackendException {
    val parsed = runCatching { errorJson.decodeFromString<BackendError>(error) }.getOrNull()
    val fallbackCode = when (this) {
        is BadRequestRestException -> "BAD_REQUEST"
        is UnauthorizedRestException -> "UNAUTHORIZED"
        is NotFoundRestException -> "NOT_FOUND"
        else -> "HTTP_ERROR"
    }
    return BackendException(parsed ?: BackendError(fallbackCode, error))
}

suspend inline fun <reified T : Any> Functions.callBackend(function: String, body: T): HttpResponse =
    try {
        invoke(function, body)
    } catch (e: RestException) {
        throw e.toBackendException()
    }

suspend fun Functions.callBackend(function: String): HttpResponse =
    try {
        invoke(function)
    } catch (e: RestException) {
        throw e.toBackendException()
    }
