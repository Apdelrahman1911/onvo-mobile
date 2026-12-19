package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.data.http.UnwrapResult
import me.onvo.data.http.toAppError
import me.onvo.data.http.unwrapData

internal val v3Json = Json { ignoreUnknownKeys = true }

internal suspend inline fun <reified T> HttpClient.v3(
    path: String, method: HttpMethod = HttpMethod.Get, body: JsonObject? = null,
): AppResult<T, AppError> = try {
    val response = request {
        url(path)
        this.method = method
        if (body != null) setBody(body)
    }
    when (val result = response.unwrapData<T>(v3Json)) {
        is UnwrapResult.Success -> AppResult.success(result.value)
        is UnwrapResult.Failure -> AppResult.failure(result.error)
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    AppResult.failure(error.toAppError())
}

@Serializable private data class Acknowledgement(val ok: Boolean)

internal suspend fun HttpClient.ack(path: String, method: HttpMethod, body: JsonObject? = null): EmptyResult<AppError> =
    when (val result = v3<Acknowledgement>(path, method, body)) {
        is AppResult.Failure -> result
        is AppResult.Success -> if (result.value.ok) AppResult.success(Unit)
            else AppResult.failure(AppError.Network.Serialization())
    }
