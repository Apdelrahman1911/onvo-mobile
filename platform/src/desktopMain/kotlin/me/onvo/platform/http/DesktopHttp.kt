package me.onvo.platform.http

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.cio.CIO

actual fun providePlatformHttpEngineFactory(): HttpClientEngineFactory<*> = CIO
