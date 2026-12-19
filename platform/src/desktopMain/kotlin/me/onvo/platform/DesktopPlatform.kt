package me.onvo.platform

actual fun providePlatformInfo(): PlatformInfo = PlatformInfo(
    name = "Desktop",
    version = System.getProperty("os.name") + " " + System.getProperty("os.version"),
    // M46: do NOT leak the OS username (PII) — this field is sent in plaintext (headers/telemetry).
    // Use a generic label + the CPU arch instead.
    deviceModel =
        System.getProperty("os.arch").orEmpty().let { arch ->
            if (arch.isBlank()) "Desktop" else "Desktop ($arch)"
        },
    // M46: overridable via -Donvo.debug=true (or ONVO_DEBUG env) instead of hardcoded false, so
    // desktop dev runs can opt into debug-only behaviour; defaults false (release-safe).
    isDebug = (System.getProperty("onvo.debug") ?: System.getenv("ONVO_DEBUG"))?.toBoolean() == true,
)
