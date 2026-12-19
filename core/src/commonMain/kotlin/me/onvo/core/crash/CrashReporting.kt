package me.onvo.core.crash

import kotlin.concurrent.Volatile

/**
 * Process-wide handle to the active [CrashReporter] so cross-cutting, dependency-free code can
 * report swallowed non-fatals without threading a [CrashReporter] through every call site.
 *
 * The motivating case is [me.onvo.core.error.AppError] mapping in `:data`
 * (`Throwable.toAppError()`), which is invoked from ~57 repository `catch` blocks. Per the
 * [CrashReporter] contract ("every catch site that swallows a non-fatal error must call
 * [CrashReporter.recordException]") those throwables must reach the reporter, but injecting a
 * reporter into a stateless mapping extension at all 57 sites is impractical — so the mapper
 * funnels through this single installed handle instead.
 *
 * DI [install]s the resolved reporter once at app start. Until then (and in tests) the default is
 * a [NoOpCrashReporter], so calls are harmless no-ops.
 */
object CrashReporting {
    @Volatile
    private var reporter: CrashReporter = NoOpCrashReporter()

    /** Installs the DI-provided reporter. Idempotent; safe to call from each platform's app start. */
    fun install(reporter: CrashReporter) {
        this.reporter = reporter
    }

    fun recordException(
        throwable: Throwable,
        metadata: Map<String, String> = emptyMap(),
    ) = reporter.recordException(throwable, metadata)
}
