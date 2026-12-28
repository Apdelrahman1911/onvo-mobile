package me.onvo.feature.player.session

import kotlin.time.Duration.Companion.seconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import me.onvo.domain.play.PlayActivityApi
import me.onvo.domain.play.PlayMessage
import me.onvo.domain.play.PlayReceipt

/** Main-thread state for one launch. The app scope can finish a bounded POST after the game closes. */
internal class PlayActivity(
    private val api: PlayActivityApi,
    private val game: String,
    private val version: Int,
    private val signIn: String?,
    private val source: String,
    private val time: PlayTime,
    private val scope: CoroutineScope,
    private val idleMs: () -> Long?,
) {
    @OptIn(ExperimentalUuidApi::class)
    private val session = Uuid.random().toString()
    private val beginning = time.monotonicMs()
    private var readyAt: Long? = null
    private var pendingStart: PlayMessage.Event? = null
    private var activeUntil = 0L
    private var ended = false
    private var failed = false
    private var timer: Job? = null
    private var multiplayer = false
    private var previous = beginning
    private var elapsed = 0L
    private var acknowledged = 0
    private var lease: String? = null
    private var renewAt = 0L
    private var cumulative = false
    private var pendingDelta: PlayMessage.Active? = null
    private var busy = false
    private var flushPending = false
    private var retryAt = 0L
    val needsRetry: Boolean get() = failed && readyAt == null

    init {
        val attempt = event("game.attempt")
        scope.launch { send(attempt) }
    }

    private fun event(
        kind: String,
        failure: String? = null,
    ) = PlayMessage.Event(
        session = session,
        version = version,
        source = source,
        kind = kind,
        multiplayer = multiplayer,
        failure = failure,
        loadMs = if (kind == "game.start" || failure != null) (time.monotonicMs() - beginning).coerceIn(0L, 600_000L) else null,
    )

    fun ready() {
        if (readyAt != null || failed || ended) return
        val now = time.monotonicMs()
        readyAt = now
        activeUntil = now + IDLE_MS
        pendingStart = event("game.start")
        start()
    }

    // The first receipt can be lost after the server accepted the launch.
    // Only the foreground timer retries, always with the original session and load time.
    private fun start() {
        val start = pendingStart ?: return
        if (busy || failed || ended || time.monotonicMs() < retryAt) return
        busy = true
        scope.launch {
            try {
                val receipt = send(start)
                val status = receipt.status
                if (status == 0 || status == 408 || status == 429 || status in 500..599) {
                    retryAt = time.monotonicMs() + 15_000
                } else {
                    pendingStart = null
                    retryAt = 0
                    if (status == 200) issue(receipt)
                }
            } finally {
                finishPost()
            }
        }
    }

    /** Covered games and hidden rooms keep their engine but accrue no active time. */
    fun presence(
        interactive: Boolean,
        inRoom: Boolean,
    ) {
        if (ended || failed) return
        if (readyAt == null || (lease == null && pendingStart == null)) {
            multiplayer = inRoom
            return
        }
        if (!interactive) {
            pause()
        } else if (timer == null) {
            previous = time.monotonicMs()
            // Observe a touch that resumed the game before waiting for the first tick.
            sample(previous)
            timer =
                scope.launch {
                    while (true) {
                        time.sleep(1.seconds)
                        val reachedIdle = sample()
                        if (pendingStart != null) {
                            if (reachedIdle) flushPending = true
                            if (previous < activeUntil || reachedIdle) start()
                        } else {
                            pulse(final = reachedIdle)
                        }
                    }
                }
        }
        multiplayer = inRoom
    }

    private fun sample(now: Long = time.monotonicMs()): Boolean {
        val sinceReady = now - (readyAt ?: return false)
        val input = now - (idleMs() ?: sinceReady).coerceIn(0L, sinceReady)
        val deadline = maxOf(activeUntil, input + IDLE_MS)
        // A touch late in this tick cannot retroactively credit its idle prefix.
        val gap = (input - maxOf(previous, activeUntil)).coerceAtLeast(0L)
        // A stalled host can miss the background transition. Drop an unobserved tick.
        if (now - previous <= 5_000L) elapsed += (minOf(now, deadline) - previous - gap).coerceIn(0L, 1_500L)
        val reachedIdle = previous < activeUntil && now >= activeUntil && (deadline == activeUntil || input > activeUntil)
        activeUntil = deadline
        previous = now
        return reachedIdle
    }

    private fun pause() {
        val running = timer ?: return
        running.cancel()
        timer = null
        sample()
        pulse(final = true)
    }

    fun fail(
        failure: PlayFailure,
        timeout: Boolean,
    ) {
        if (failed || ended) return
        failed = true
        pause()
        val code =
            when {
                timeout -> "timeout"
                failure == PlayFailure.StartFailed || failure == PlayFailure.Stopped -> "runtime"
                failure == PlayFailure.StorageFull -> "archive"
                failure == PlayFailure.Offline -> "network"
                else -> "unknown"
            }
        val error = event("game.error", code)
        scope.launch { send(error) }
    }

    fun end() {
        if (ended) return
        ended = true
        pause()
        if (readyAt == null && !failed) {
            val cancel = event("game.cancel")
            scope.launch { send(cancel) }
        }
    }

    private fun issue(receipt: PlayReceipt) {
        lease = receipt.lease.takeUnless { receipt.paused }
        pendingDelta = null
        cumulative = receipt.pulseSeconds == 60
        renewAt = time.monotonicMs() + 9 * 60_000
        acknowledge(receipt, fallback = 0)
    }

    private fun acknowledge(
        receipt: PlayReceipt,
        fallback: Int,
    ) {
        val total = receipt.acknowledgedSeconds ?: (acknowledged + fallback)
        if (total in acknowledged..wholeSeconds) acknowledged = total
    }

    private val wholeSeconds get() = (elapsed / 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private fun pulse(final: Boolean) {
        val due = wholeSeconds - acknowledged
        if (due < 1 || (!final && (due < (if (cumulative) 60 else 20) || time.monotonicMs() < retryAt))) return
        if (busy) {
            if (final) flushPending = true
            return
        }
        val current = lease ?: return
        val inRoom = multiplayer
        busy = true
        scope.launch {
            try {
                if (time.monotonicMs() >= renewAt) {
                    val renewal = send(PlayMessage.Renew(current))
                    if (renewal.status != 200) {
                        if (renewal.status in 400..499 && renewal.status != 429) lease = null
                        retryAt = time.monotonicMs() + 30_000
                        return@launch
                    }
                    issue(renewal)
                }
                val token = lease ?: return@launch
                val total = wholeSeconds
                if (total <= acknowledged) return@launch
                val message =
                    if (cumulative) {
                        PlayMessage.Active(token, inRoom, total, true)
                    } else {
                        pendingDelta ?: PlayMessage.Active(token, inRoom, minOf(30, total - acknowledged), false).also { pendingDelta = it }
                    }
                val response = send(message)
                if (response.paused || (response.status == 200 && response.lease == null)) {
                    lease = null
                } else if (response.status == 200) {
                    pendingDelta = null
                    // A disabled collector can return only the existing lease.
                    lease = response.lease.takeUnless { cumulative && response.acknowledgedSeconds == null }
                    val prior = acknowledged
                    acknowledge(response, fallback = if (cumulative) 0 else message.seconds)
                    retryAt = if (prior == acknowledged) time.monotonicMs() + 10_000 else 0
                } else {
                    if (response.status == 401) renewAt = 0
                    if (response.status == 400 || response.status == 422) cumulative = false
                    retryAt = time.monotonicMs() + 10_000
                }
            } finally {
                finishPost()
            }
        }
    }

    private fun finishPost() {
        busy = false
        if (pendingStart != null) return
        if (lease == null) {
            timer?.cancel()
            timer = null
        }
        if (flushPending) {
            flushPending = false
            pulse(final = true)
        }
    }

    private companion object {
        const val IDLE_MS = 90_000L
    }

    private suspend fun send(message: PlayMessage): PlayReceipt = try {
        // Yield even on Main.immediate so sign-in lookup and delivery stay off the launch path.
        yield()
        withTimeoutOrNull(6.seconds) { api.send(game, signIn, message) } ?: PlayReceipt(status = 0)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        PlayReceipt(status = 0)
    }
}
