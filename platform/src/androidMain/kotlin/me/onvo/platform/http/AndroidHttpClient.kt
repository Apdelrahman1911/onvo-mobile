package me.onvo.platform.http

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual fun providePlatformHttpEngineFactory(): HttpClientEngineFactory<*> = OkHttp
