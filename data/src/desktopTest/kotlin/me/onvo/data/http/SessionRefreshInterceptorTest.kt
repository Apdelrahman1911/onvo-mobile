package me.onvo.data.http

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.post
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import me.onvo.core.log.AppLogger
import me.onvo.data.config.BaseUrlProvider
import me.onvo.data.config.LocalBackend
import me.onvo.data.config.StaticBaseUrlProvider
import me.onvo.platform.fingerprint.DeviceFingerprintGenerator
import me.onvo.platform.storage.SecureStorage

/**
 * Verifies the [ApiClientFactory] `HttpSend` interceptor's onvo-new-api (`/v3`) session-refresh path.
 *
 * The interceptor was rewritten off the legacy body-sniff (`{error:session_invalid, refresh:true}` on
 * an HTTP-200) onto the real `/v3` contract: a **401** carrying `{"error":{"code":"token_expired"}}`
 * (or `unauthorized` + `details.refresh`) triggers a single-flight `POST /v3/auth/refresh` (returning a
 * new `TokenPair`), after which the original request is retried exactly once with the swapped Bearer.
 *
 * Pure MockEngine — no network. Proves the behavior via call counters:
 *  - the target endpoint is hit TWICE (401 → retry after refresh),
 *  - `/v3/auth/refresh` is hit ONCE,
 *  - and the retried request carries the NEW access token (`Bearer NEW_ACCESS`).
 */
class SessionRefreshInterceptorTest {
    @Test
    fun `401 token_expired triggers one auth refresh and one retry`() = runBlocking {
        var refreshCalls = 0
        var targetCalls = 0
        var retryAuthHeader: String? = null

        // A fresh MockEngine per HttpClient (the factory is invoked once for the refresh-only client and
        // once for the main client) sharing the counters. Routes by path: `auth/refresh` → a fresh
        // TokenPair; everything else is the target endpoint (401 first, 200 on the authed retry).
        val engineFactory =
            object : HttpClientEngineFactory<MockEngineConfig> {
                override fun create(block: MockEngineConfig.() -> Unit): HttpClientEngine = MockEngine { request ->
                    val path = request.url.encodedPath
                    if (path.endsWith("auth/refresh")) {
                        refreshCalls++
                        // onvo-new-api `{ data: TokenPair }` — a NEW access (+ refresh) pair.
                        respond(
                            content =
                                """{"data":{"access_token":"NEW_ACCESS","refresh_token":"NEW_REFRESH","token_type":"Bearer","expires_in":900}}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    } else {
                        targetCalls++
                        if (targetCalls == 1) {
                            // First attempt: a real 401 with the refreshable `/v3` error envelope.
                            val body = """{"error":{"code":"token_expired","message":"access token expired"},"request_id":"req_1"}"""
                            respond(
                                content = body,
                                status = HttpStatusCode.Unauthorized,
                                headers =
                                    headersOf(
                                        HttpHeaders.ContentType to listOf("application/json"),
                                        HttpHeaders.ContentLength to listOf(body.length.toString()),
                                    ),
                            )
                        } else {
                            // Retry: capture the Bearer the interceptor swapped in, then succeed.
                            retryAuthHeader = request.headers[HttpHeaders.Authorization]
                            respond(
                                content = """{"data":{"ok":true}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        }
                    }
                }
            }

        val baseUrlProvider: BaseUrlProvider = StaticBaseUrlProvider(LocalBackend.forHost("localhost"))
        // Seed a stale access + a valid refresh token so the interceptor has something to refresh with.
        val storage =
            InMemorySecureStorage().apply {
                putString(StorageKeys.ACCESS_TOKEN, "STALE_ACCESS")
                putString(StorageKeys.REFRESH_TOKEN, "VALID_REFRESH")
            }
        val client =
            ApiClientFactory(
                engineFactory = engineFactory,
                baseUrlProvider = baseUrlProvider,
                secureStorage = storage,
                fingerprintGenerator = FixedFingerprint(),
                logger = NoopLogger(),
            ).create()

        client.post { url("posts") }

        assertEquals(2, targetCalls, "target endpoint should be called twice (original 401 + retry after refresh)")
        assertEquals(1, refreshCalls, "POST /v3/auth/refresh should be called exactly once")
        assertEquals("Bearer NEW_ACCESS", retryAuthHeader, "the retry must carry the refreshed access token")
        assertEquals("NEW_ACCESS", storage.getString(StorageKeys.ACCESS_TOKEN), "the new access token must be persisted")
        assertEquals("NEW_REFRESH", storage.getString(StorageKeys.REFRESH_TOKEN), "the rotated refresh token must be persisted")

        client.close()
    }
}

private class InMemorySecureStorage : SecureStorage {
    private val map = mutableMapOf<String, String>()

    override fun putString(
        key: String,
        value: String,
    ) {
        map[key] = value
    }

    override fun getString(key: String): String? = map[key]

    override fun remove(key: String) {
        map.remove(key)
    }

    override fun clear() {
        map.clear()
    }

    override fun contains(key: String): Boolean = key in map
}

private class FixedFingerprint : DeviceFingerprintGenerator {
    override suspend fun getOrCreate(): String = "test-fingerprint"
}

private class NoopLogger : AppLogger {
    override fun verbose(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = Unit

    override fun debug(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = Unit

    override fun info(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = Unit

    override fun warn(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = Unit

    override fun error(
        message: String,
        throwable: Throwable?,
        tag: String?,
    ) = Unit
}

class SessionSafetyParityTest {
    private fun factory(handler: suspend io.ktor.client.engine.mock.MockRequestHandleScope.(io.ktor.client.request.HttpRequestData) -> io.ktor.client.request.HttpResponseData) =
        object : HttpClientEngineFactory<MockEngineConfig> {
            override fun create(block: MockEngineConfig.() -> Unit): HttpClientEngine = MockEngine(handler)
        }

    @Test fun `transient refresh does not erase rotating credentials`() = runBlocking {
        val storage = InMemorySecureStorage().apply {
            putString(StorageKeys.ACCESS_TOKEN, "old");putString(StorageKeys.REFRESH_TOKEN,"refresh")
        }
        val engine = factory { req ->
            if(req.url.encodedPath.endsWith("auth/refresh")) respond("{}",HttpStatusCode.ServiceUnavailable,headersOf(HttpHeaders.ContentType,"application/json"))
            else respond("""{"error":{"code":"token_expired"}}""",HttpStatusCode.Unauthorized,headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val client=ApiClientFactory(engine,StaticBaseUrlProvider(LocalBackend.forHost("localhost")),storage,FixedFingerprint(),NoopLogger()).create()
        kotlin.test.assertFailsWith<io.ktor.utils.io.errors.IOException> { client.post { url("posts") } }
        assertEquals("old",storage.getString(StorageKeys.ACCESS_TOKEN));assertEquals("refresh",storage.getString(StorageKeys.REFRESH_TOKEN))
        client.close()
    }

    @Test fun `external upload carries only permit and never refreshes account`() = runBlocking {
        var refreshes=0
        val storage=InMemorySecureStorage().apply { putString(StorageKeys.ACCESS_TOKEN,"ACCOUNT");putString(StorageKeys.REFRESH_TOKEN,"REFRESH") }
        val engine=factory { req ->
            if(req.url.host=="cdn.example") assertEquals("Bearer PERMIT",req.headers[HttpHeaders.Authorization])
            else refreshes++
            respond("""{"error":{"code":"token_expired"}}""",HttpStatusCode.Unauthorized,headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val client=ApiClientFactory(engine,StaticBaseUrlProvider(LocalBackend.forHost("localhost")),storage,FixedFingerprint(),NoopLogger()).create()
        client.post { url("https://cdn.example/upload");headers.append(HttpHeaders.Authorization,"Bearer PERMIT") }
        assertEquals(0,refreshes);assertEquals("ACCOUNT",storage.getString(StorageKeys.ACCESS_TOKEN));client.close()
    }

    @Test fun `late refresh cannot install old account credentials after logout`() = runBlocking {
        val storage=InMemorySecureStorage().apply { putString(StorageKeys.ACCESS_TOKEN,"old");putString(StorageKeys.REFRESH_TOKEN,"refresh") }
        val engine=factory { req ->
            if(req.url.encodedPath.endsWith("auth/refresh")) {
                storage.clear();me.onvo.domain.session.SessionGeneration.advance()
                respond("""{"data":{"access_token":"late","refresh_token":"late-refresh"}}""",headers=headersOf(HttpHeaders.ContentType,"application/json"))
            } else respond("""{"error":{"code":"token_expired"}}""",HttpStatusCode.Unauthorized,headersOf(HttpHeaders.ContentType,"application/json"))
        }
        val client=ApiClientFactory(engine,StaticBaseUrlProvider(LocalBackend.forHost("localhost")),storage,FixedFingerprint(),NoopLogger()).create()
        kotlin.test.assertFailsWith<kotlin.coroutines.cancellation.CancellationException> { client.post { url("posts") } }
        kotlin.test.assertNull(storage.getString(StorageKeys.ACCESS_TOKEN));kotlin.test.assertNull(storage.getString(StorageKeys.REFRESH_TOKEN));client.close()
    }
}
