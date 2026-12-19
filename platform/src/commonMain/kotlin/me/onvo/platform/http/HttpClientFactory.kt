package me.onvo.platform.http

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngineFactory

/**
 * Per-platform Ktor [HttpClientEngineFactory]. DECISIONS.md OD-004:
 * - Android: OkHttp
 * - iOS: Darwin
 * - Desktop: CIO
 */
expect fun providePlatformHttpEngineFactory(): HttpClientEngineFactory<*>

/** Convenience builder that wires the platform engine. */
fun createHttpClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient = HttpClient(providePlatformHttpEngineFactory(), block)
