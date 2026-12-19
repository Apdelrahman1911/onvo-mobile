package me.onvo.data.http

import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.onvo.core.error.AppError

/**
 * onvo-new-api (`/v3`) success envelope: `{ "data": <payload>, "meta"?: {...} }`.
 *
 * Every successful 2xx response wraps its payload under `data`. List endpoints
 * also carry a [PageMeta] cursor under `meta`. Errors use [ApiErrorEnvelope]
 * instead and arrive with a real non-2xx HTTP status.
 */
@Serializable
class Envelope<T>(
    val data: T? = null,
    val meta: PageMeta? = null,
)

/** Cursor-pagination metadata under the success envelope's `meta` key. */
@Serializable
data class PageMeta(
    val cursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean? = null,
    val total: Long? = null,
)

/**
 * onvo-new-api error envelope:
 * `{ "error": { "code": str, "message": str, "details"?: {...} }, "request_id": str }`.
 * Always delivered with a REAL HTTP status (no legacy 200-on-failure). [HttpResponse.toAppErrorOrNull]
 * parses this and maps the [ApiErrorBody.code] to an [AppError].
 */
@Serializable
data class ApiErrorEnvelope(
    val error: ApiErrorBody? = null,
    @SerialName("request_id") val requestId: String? = null,
)

@Serializable
data class ApiErrorBody(
    val code: String? = null,
    val message: String? = null,
)

/**
 * Reads the response body, classifies a non-2xx as an [AppError] (throwing nothing — returns the
 * mapped error so callers `return AppResult.failure(it)`), and on 2xx parses the [Envelope] and
 * returns its `data`.
 *
 * Repositories generally prefer the explicit two-step form (read body text → [toAppErrorOrNull] →
 * parse [Envelope]) so they control the failure path, but this helper is provided for the simple
 * "give me the payload or an AppError" case.
 *
 * @return [Result] carrying the unwrapped `data` (success) or the mapped [AppError] (failure).
 */
suspend inline fun <reified T> HttpResponse.unwrapData(json: Json): UnwrapResult<T> {
    val body = bodyAsText()
    toAppErrorOrNull(body)?.let { return UnwrapResult.Failure(it) }
    return try {
        val envelope = json.decodeFromString<Envelope<T>>(body)
        val data = envelope.data
        if (data == null) {
            UnwrapResult.Failure(AppError.Network.Serialization())
        } else {
            UnwrapResult.Success(data)
        }
    } catch (t: Throwable) {
        if (t is kotlin.coroutines.cancellation.CancellationException) throw t
        UnwrapResult.Failure(t.toAppError())
    }
}

/** Tiny success/failure carrier for [unwrapData] (kept local so it doesn't depend on `:core` Result). */
sealed interface UnwrapResult<out T> {
    data class Success<T>(
        val value: T,
    ) : UnwrapResult<T>

    data class Failure(
        val error: AppError,
    ) : UnwrapResult<Nothing>
}
