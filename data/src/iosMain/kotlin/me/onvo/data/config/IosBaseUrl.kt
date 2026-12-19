package me.onvo.data.config

import platform.Foundation.NSProcessInfo

/**
 * iOS base-URL provider. Defaults to production (`api.onvo.me`). Override by setting the process
 * environment variables `ONVO_API_BASE_URL` / `ONVO_UPLOAD_BASE_URL` / `ONVO_CDN_BASE_URL`
 * (e.g. via the Xcode scheme) to target a local backend, e.g. `http://localhost:1010/` from the
 * iOS simulator.
 */
actual fun platformBaseUrlProvider(): BaseUrlProvider {
    val env = NSProcessInfo.processInfo.environment

    fun read(key: String): String? = env[key] as? String
    return StaticBaseUrlProvider(
        resolveBackendConfig(
            apiOverride = read("ONVO_API_BASE_URL"),
            uploadOverride = read("ONVO_UPLOAD_BASE_URL"),
            cdnOverride = read("ONVO_CDN_BASE_URL"),
        ),
    )
}
