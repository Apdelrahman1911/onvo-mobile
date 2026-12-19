package me.onvo.data.http

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.plugin
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.client.utils.unwrapCancellationException
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import me.onvo.domain.session.SessionGeneration
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.onvo.core.log.AppLogger
import me.onvo.data.config.BaseUrlProvider
import me.onvo.platform.fingerprint.DeviceFingerprintGenerator
import me.onvo.platform.storage.SecureStorage

/** Keys persisted in [SecureStorage]. */
object StorageKeys {
    /**
     * onvo-new-api short-lived JWT access token (`TokenPair.access_token`). Sent as
     * `Authorization: Bearer <it>` on every authenticated request. Refreshed transparently by the
     * [ApiClientFactory] HttpSend interceptor on a `401 token_expired` (or `401 unauthorized` with
     * `details.refresh`).
     */
    const val ACCESS_TOKEN = "accessToken"

    /**
     * onvo-new-api refresh token (`TokenPair.refresh_token`). Single-use: each successful
     * `POST /v3/auth/refresh` returns a NEW pair and invalidates this one. Cleared (alongside
     * [ACCESS_TOKEN]) only when refresh is definitively rejected, never for an offline/5xx error.
     */
    const val REFRESH_TOKEN = "refreshToken"

    /** onvo-new-api `vuse` claim/value returned in every [TokenPair] and `/v3/auth/status`. */
    const val VUSE = "vuse"

    /**
     * LEGACY (v2) — kept so not-yet-migrated code still compiles. No longer written or read by the
     * `/v3` auth path. [AuthRepositoryImpl]'s old "isLoged" gate used this; the new contract gates
     * on [ACCESS_TOKEN] + [REFRESH_TOKEN] presence instead.
     */
    const val USER_TOKEN = "userToken"

    /** LEGACY (v2) — device bootstrap JWT from the removed `/token` bootstrap. Kept for compile-compat. */
    const val BOOTSTRAP_TOKEN = "bootstrapToken"

    /** LEGACY (v2) — device fingerprint. The `/v3` API drops the `X-Device-Fingerprint` header. */
    const val DEVICE_FINGERPRINT = "deviceFingerprint"
}

internal expect fun currentEpochMillis(): Long

/** Body of `POST /v3/auth/refresh`. */
@Serializable
private data class RefreshRequest(
    @SerialName("refresh_token") val refreshToken: String,
)

/** onvo-new-api `TokenPair` payload (refresh response is `{ "data": TokenPair }`). */
@Serializable
private data class RefreshTokenPair(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("token_type") val tokenType: String? = null,
    @SerialName("expires_in") val expiresIn: Int? = null,
    val vuse: String? = null,
)

@Serializable
private data class RefreshEnvelope(
    val data: RefreshTokenPair? = null,
)

/**
 * Adds `Authorization: Bearer <access_token>` (when present) to every outgoing request. The `/v3`
 * API identifies the user purely from the bearer JWT — there is NO `X-Device-Fingerprint` header
 * and NO `/token` bootstrap any more.
 */
private fun authPlugin(secureStorage: SecureStorage, apiRoot: String) = createClientPlugin("OnvoAuthPlugin") {
    val base = Url(apiRoot)
    onRequest { req, _ ->
        // A signed upload permit is deliberately sent to a different host. Never attach an
        // account credential there, or overwrite its limited-purpose permit header.
        if (req.url.host == base.host && req.url.protocol == base.protocol && req.url.port == base.port &&
            req.url.encodedPath.startsWith(base.encodedPath.trimEnd('/') + "/v3/")) {
            if (req.headers[HttpHeaders.Authorization] == null) {
                secureStorage.getString(StorageKeys.ACCESS_TOKEN)?.takeIf { it.isNotEmpty() }?.let {
                    req.header(HttpHeaders.Authorization, "Bearer $it")
                }
            }
            req.header(HttpHeaders.CacheControl, "no-store")
            req.header(HttpHeaders.Pragma, "no-cache")
        }
    }
}

class ApiClientFactory(
    private val engineFactory: HttpClientEngineFactory<*>,
    private val baseUrlProvider: BaseUrlProvider,
    private val secureStorage: SecureStorage,
    // Retained for Koin/constructor compatibility — the `/v3` API no longer uses a device
    // fingerprint, so this is intentionally unused. Left in place to avoid DI churn.
    @Suppress("unused") private val fingerprintGenerator: DeviceFingerprintGenerator,
    private val logger: AppLogger,
    /**
     * Header-only diagnostics in debug; bodies contain credentials and private messages and
     * are never logged. Release logging is restricted to method/status metadata.
     */
    private val isDebug: Boolean = true,
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
            explicitNulls = false
            // onvo-new-api may return `null` for fields the DTOs model as non-null with a default;
            // coerce those nulls to the default instead of throwing.
            coerceInputValues = true
        },
) {
    /** Single-flight guard so concurrent 401s trigger at most one refresh round-trip. */
    private val refreshMutex = Mutex()

    fun create(): HttpClient {
        val apiRoot = baseUrlProvider.get().apiBaseUrl

        // Plugin-free client used ONLY for `POST /v3/auth/refresh` so the refresh call never
        // recurses through authPlugin / the HttpSend refresh interceptor below.
        val refreshClient =
            HttpClient(engineFactory) {
                expectSuccess = false
                install(HttpTimeout) {
                    requestTimeoutMillis = 30_000
                    connectTimeoutMillis = 10_000
                    socketTimeoutMillis = 30_000
                }
                install(ContentNegotiation) { json(this@ApiClientFactory.json) }
                install(Logging) {
                    this.logger =
                        object : Logger {
                            override fun log(message: String) {
                                this@ApiClientFactory.logger.debug(message, tag = "Ktor/refresh")
                            }
                        }
                    // The refresh request/response carry tokens — never log bodies, redact bearer.
                    level = if (isDebug) LogLevel.HEADERS else LogLevel.INFO
                    sanitizeHeader { name -> name == HttpHeaders.Authorization }
                }
            }

        return HttpClient(engineFactory) {
            expectSuccess = false
            followRedirects = false

            // HttpRequestRetry is installed BEFORE HttpTimeout so a timed-out attempt is itself
            // retryable (Ktor plugin install order = pipeline order; retry must wrap timeout).
            install(HttpRequestRetry) {
                retryOnExceptionIf(maxRetries = 2) { request, cause ->
                    request.method == HttpMethod.Get && cause.unwrapCancellationException() is io.ktor.utils.io.errors.IOException
                }
                exponentialDelay()
            }

            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 30_000
            }

            install(ContentNegotiation) {
                json(this@ApiClientFactory.json)
            }

            install(Logging) {
                this.logger =
                    object : Logger {
                        override fun log(message: String) {
                            this@ApiClientFactory.logger.debug(message, tag = "Ktor")
                        }
                    }
                level = if (isDebug) LogLevel.HEADERS else LogLevel.INFO
                // Redact the bearer token so the access JWT never lands in logs.
                sanitizeHeader { name -> name == HttpHeaders.Authorization }
            }

            install(authPlugin(secureStorage, apiRoot))

            defaultRequest {
                contentType(ContentType.Application.Json)
                // Host root + the `/v3` version prefix; relative endpoint paths (e.g. "auth/login")
                // resolve under it.
                url(apiRoot + "v3/")
            }
        }.also { client ->
            // onvo-new-api refresh flow: on `401 token_expired` (or `401 unauthorized` with
            // details.refresh), single-flight `POST /v3/auth/refresh`, store the new pair, swap the
            // Authorization header, and re-execute the original request ONCE. On refresh failure,
            // clear tokens (logout). The refresh POST itself uses [refreshClient] so it never
            // recurses through this interceptor.
            client.plugin(HttpSend).intercept { request ->
                val generation = SessionGeneration.current
                val call = execute(request)
                if (generation != SessionGeneration.current) throw CancellationException("Account changed")
                val base = Url(apiRoot)
                if (request.url.host != base.host || request.url.protocol != base.protocol || request.url.port != base.port) return@intercept call
                if (request.url.encodedPath.endsWith("/auth/logout")) return@intercept call
                if (call.response.status != HttpStatusCode.Unauthorized) {
                    return@intercept call
                }
                val rawBody =
                    try {
                        call.response.bodyAsText()
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        ""
                    }
                if (!shouldRefresh(rawBody)) {
                    return@intercept call
                }
                val staleAccess =
                    request.headers[HttpHeaders.Authorization]?.removePrefix("Bearer ")?.trim()
                val newAccess = refreshTokens(refreshClient, apiRoot, staleAccess)
                if (newAccess.isNullOrEmpty()) {
                    call
                } else {
                    request.headers.remove(HttpHeaders.Authorization)
                    request.headers.append(HttpHeaders.Authorization, "Bearer $newAccess")
                    val retried = execute(request)
                    if (generation != SessionGeneration.current) throw CancellationException("Account changed")
                    retried
                }
            }
        }
    }

    /**
     * True if a 401 body signals a refreshable session: error code `token_expired`, OR
     * `unauthorized` with `details.refresh == true`.
     */
    private fun shouldRefresh(body: String): Boolean {
        if (body.isBlank()) return false
        return try {
            val error =
                ProbeJson
                    .decodeFromString<ProbeErrorEnvelope>(body)
                    .error ?: return false
            when (error.code) {
                "token_expired" -> true
                "unauthorized" -> error.details?.refresh == true
                else -> false
            }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Single-flight refresh. If another caller already swapped in a fresh access token while we
     * waited on the mutex (i.e. the stored token != the stale one this request carried), reuse it
     * instead of spending the (single-use) refresh token again.
     */
    private suspend fun refreshTokens(
        refreshClient: HttpClient,
        apiRoot: String,
        staleAccess: String?,
    ): String? = refreshMutex.withLock {
        val current = secureStorage.getString(StorageKeys.ACCESS_TOKEN)?.takeIf { it.isNotEmpty() }
        if (current != null && current != staleAccess) return@withLock current

        val refreshToken =
            secureStorage.getString(StorageKeys.REFRESH_TOKEN)?.takeIf { it.isNotEmpty() }
                ?: return@withLock null
        val generation = SessionGeneration.current
        try {
            val response =
                refreshClient.post {
                    url(apiRoot + "v3/" + me.onvo.data.config.ApiV3.AuthRefresh)
                    contentType(ContentType.Application.Json)
                    setBody(RefreshRequest(refreshToken))
                }
            if (generation != SessionGeneration.current || secureStorage.getString(StorageKeys.REFRESH_TOKEN) != refreshToken) {
                throw CancellationException("Account changed during refresh")
            }
            if (response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.Forbidden) {
                secureStorage.remove(StorageKeys.ACCESS_TOKEN)
                secureStorage.remove(StorageKeys.REFRESH_TOKEN)
                secureStorage.remove(StorageKeys.VUSE)
                SessionGeneration.advance()
                return@withLock null
            }
            if (response.status != HttpStatusCode.OK) throw io.ktor.utils.io.errors.IOException("Session refresh temporarily unavailable")
            val pair = response.body<RefreshEnvelope>().data ?: throw io.ktor.utils.io.errors.IOException("Invalid refresh response")
            val newAccess = pair.accessToken?.takeIf { it.isNotEmpty() } ?: throw io.ktor.utils.io.errors.IOException("Invalid refresh response")
            val newRefresh = pair.refreshToken?.takeIf { it.isNotEmpty() } ?: throw io.ktor.utils.io.errors.IOException("Invalid refresh response")
            secureStorage.putString(StorageKeys.ACCESS_TOKEN, newAccess)
            secureStorage.putString(StorageKeys.REFRESH_TOKEN, newRefresh)
            pair.vuse?.takeIf { it.isNotEmpty() }?.let {
                secureStorage.putString(StorageKeys.VUSE, it)
            }
            newAccess
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            throw io.ktor.utils.io.errors.IOException("Session refresh temporarily unavailable", t)
        }
    }

    private companion object {
        val ProbeJson =
            Json {
                ignoreUnknownKeys = true
                isLenient = true
            }
    }

    @Serializable
    private data class ProbeErrorEnvelope(
        val error: ProbeError? = null,
    )

    @Serializable
    private data class ProbeError(
        val code: String? = null,
        val details: ProbeDetails? = null,
    )

    @Serializable
    private data class ProbeDetails(
        val refresh: Boolean? = null,
    )
}
