package me.onvo.platform.http

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin

actual fun providePlatformHttpEngineFactory(): HttpClientEngineFactory<*> = Darwin
