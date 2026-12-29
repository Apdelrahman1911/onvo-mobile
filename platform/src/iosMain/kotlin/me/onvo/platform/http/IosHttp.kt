package me.onvo.platform.http

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.DarwinClientEngineConfig

/**
 * Shared tuned Darwin HTTP clients for iOS:
 * - Disables redundant `URLCache` (Coil and `ResponseCache` already own bounded disk/memory caches).
 * - Disables automatic `NSHTTPCookieStorage` writes (bearer & guest headers are explicit).
 * - Sets `waitsForConnectivity = false` so offline errors surface immediately rather than stalling.
 * - Matches native Swift `APIClient.swift` timeouts and raises per-host HTTP/2 concurrency.
 */
object SharedIosHttp {
    val engineFactory: HttpClientEngineFactory<DarwinClientEngineConfig> =
        object : HttpClientEngineFactory<DarwinClientEngineConfig> {
            override fun create(block: DarwinClientEngineConfig.() -> Unit): HttpClientEngine =
                Darwin.create {
                    configureSession {
                        setURLCache(null)
                        setHTTPShouldSetCookies(false)
                        setWaitsForConnectivity(false)
                        setHTTPMaximumConnectionsPerHost(8L)
                        setTimeoutIntervalForRequest(20.0)
                        setTimeoutIntervalForResource(30.0)
                    }
                    block()
                }
        }

    /** Shared Ktor client dedicated to Coil image fetching on iOS (reuses a single NSURLSession). */
    val coilClient: HttpClient by lazy {
        HttpClient(Darwin) {
            engine {
                configureSession {
                    setURLCache(null)
                    setHTTPShouldSetCookies(false)
                    setWaitsForConnectivity(false)
                    setHTTPMaximumConnectionsPerHost(6L)
                    setTimeoutIntervalForRequest(20.0)
                    setTimeoutIntervalForResource(60.0)
                }
            }
        }
    }
}

actual fun providePlatformHttpEngineFactory(): HttpClientEngineFactory<*> = SharedIosHttp.engineFactory
