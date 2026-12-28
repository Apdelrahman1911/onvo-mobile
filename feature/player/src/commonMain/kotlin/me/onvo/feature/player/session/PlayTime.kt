package me.onvo.feature.player.session

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** The clock of a session, so that tests decide how time passes. */
class PlayTime(
    /** UTC milliseconds, as the play service writes every deadline. */
    val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    val sleep: suspend (Duration) -> Unit = { delay(it) },
    val monotonicMs: () -> Long = monotonicClock(),
)

private fun monotonicClock(): () -> Long {
    val origin = TimeSource.Monotonic.markNow()
    return { origin.elapsedNow().inWholeMilliseconds }
}
