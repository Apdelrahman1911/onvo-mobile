package me.onvo.core.crash

/**
 * Plug-point for crash / non-fatal error reporting. Real impls (Firebase Crashlytics,
 * Sentry, etc.) live in `composeApp` per-platform source sets per SPEC.md §4.
 * `NoOpCrashReporter` is the default for tests and for Desktop where no platform
 * SDK is available.
 *
 * Every catch site that swallows a non-fatal error must call [recordException] with
 * context per SPEC.md §9/§10.
 */
interface CrashReporter {
    fun recordException(
        throwable: Throwable,
        metadata: Map<String, String> = emptyMap(),
    )

    fun log(message: String)

    fun setUserId(userId: String?)

    fun setCustomKey(
        key: String,
        value: String,
    )
}

class NoOpCrashReporter : CrashReporter {
    override fun recordException(
        throwable: Throwable,
        metadata: Map<String, String>,
    ) = Unit

    override fun log(message: String) = Unit

    override fun setUserId(userId: String?) = Unit

    override fun setCustomKey(
        key: String,
        value: String,
    ) = Unit
}
