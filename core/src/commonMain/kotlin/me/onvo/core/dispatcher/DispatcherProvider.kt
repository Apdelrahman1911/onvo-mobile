package me.onvo.core.dispatcher

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Injectable dispatcher provider. Per SPEC.md §4/§19, no production code outside
 * [DefaultDispatcherProvider] may reference [Dispatchers] directly.
 *
 * In tests, provide [me.onvo.core.dispatcher.TestDispatcherProvider] (in commonTest)
 * backed by `UnconfinedTestDispatcher` for deterministic flow timing.
 */
interface DispatcherProvider {
    val main: CoroutineDispatcher
    val io: CoroutineDispatcher
    val default: CoroutineDispatcher
    val unconfined: CoroutineDispatcher
}

/** Production impl — wraps stdlib [Dispatchers].
 *
 * `io` uses `Dispatchers.Default.limitedParallelism(...)` rather than `Dispatchers.IO`:
 * the latter is not accessible from common KMP code on Kotlin/Native (iOS), so it broke
 * `compileKotlinIos*`. A parallelism-limited view of Default is the portable, common-safe
 * IO dispatcher (this is effectively how Native backs IO-style work).
 */
class DefaultDispatcherProvider : DispatcherProvider {
    override val main: CoroutineDispatcher = Dispatchers.Main
    override val io: CoroutineDispatcher = Dispatchers.Default.limitedParallelism(IO_PARALLELISM)
    override val default: CoroutineDispatcher = Dispatchers.Default
    override val unconfined: CoroutineDispatcher = Dispatchers.Unconfined

    private companion object {
        /** Concurrent IO operations cap — ample for a mobile client's network/disk work. */
        const val IO_PARALLELISM = 64
    }
}
