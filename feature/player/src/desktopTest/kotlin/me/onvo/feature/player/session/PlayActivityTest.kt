package me.onvo.feature.player.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import me.onvo.domain.play.PlayActivityApi
import me.onvo.domain.play.PlayMessage
import me.onvo.domain.play.PlayReceipt
import me.onvo.domain.play.PlayRequest
import me.onvo.domain.play.play
import me.onvo.feature.player.CenterBench
import me.onvo.feature.player.Clockwork
import me.onvo.feature.player.playTest

class PlayActivityTest {
    private class Sink : PlayActivityApi {
        val messages = mutableListOf<PlayMessage>()
        val events get() = messages.filterIsInstance<PlayMessage.Event>()
        val pulses get() = messages.filterIsInstance<PlayMessage.Active>()
        var respond: suspend (PlayMessage) -> PlayReceipt = { PlayReceipt(lease = "v1") }

        override suspend fun send(
            gameId: String,
            signIn: String?,
            message: PlayMessage,
        ): PlayReceipt {
            messages += message
            return respond(message)
        }
    }

    private fun Clockwork.launch(sink: Sink) = PlayActivity(sink, "moss", 3, null, "unknown", time, scope) { 0L }.also {
        it.ready()
        it.presence(interactive = true, inRoom = true)
        settle()
    }

    @Test
    fun attemptPrecedesTransferAndClosingDuringTheDownloadOnlyCancelsOnce() = playTest { clock ->
        val sink = Sink()
        val bench = CenterBench(clock, activity = sink)
        bench.launcher.download = CompletableDeferred()
        bench.center.play("moss")
        clock.settle()
        assertEquals(listOf("game.attempt"), sink.events.map { it.kind })
        bench.center.close()
        bench.center.close()
        clock.settle()
        assertEquals(listOf("game.attempt", "game.cancel"), sink.events.map { it.kind })
        assertEquals(
            1,
            sink.events
                .map { it.session }
                .distinct()
                .size,
        )
    }

    @Test
    fun aMemoryReloadAndResumeDoNotCreateAnotherStartOrCreditTheBackground() = playTest { clock ->
        val sink = Sink()
        val bench = CenterBench(clock, activity = sink)
        bench.center.play("moss")
        clock.eventually("ready") { sink.events.size == 2 }
        clock.pass(24)
        bench.center.minimize()
        bench.emit(bench.system.memoryPressure)
        clock.pass(50)
        bench.center.expand()
        clock.eventually("resumed") {
            bench.center.session.value
                ?.phase == PlayPhase.Running
        }
        clock.pass(3)
        bench.center.close()
        clock.settle()
        assertEquals(listOf("game.attempt", "game.start"), sink.events.map { it.kind })
        assertEquals(0, bench.catalog.played)
        assertEquals(listOf(20, 4, 3), sink.pulses.map { it.seconds })
        assertTrue(sink.pulses.none { it.cumulative })
    }

    @Test
    fun originalPathRemainsForMembersWhenDisabledAndPreviewsStayPrivate() = playTest { clock ->
        val legacy = CenterBench(clock)
        legacy.center.play("moss")
        clock.eventually("member recorded") { legacy.catalog.played == 1 }
        legacy.center.close()
        val sink = Sink()
        val preview = CenterBench(clock, activity = sink)
        preview.center.open(PlayRequest("moss", previewVersion = 2))
        clock.eventually("preview") {
            preview.center.session.value
                ?.phase == PlayPhase.Running
        }
        preview.center.close()
        clock.settle()
        assertTrue(sink.messages.isEmpty())
        assertEquals(0, preview.catalog.played)
    }

    @Test
    fun aFailedLaunchIsNotCancelledAndRetryUsesANewSession() = playTest { clock ->
        val sink = Sink()
        val bench = CenterBench(clock, activity = sink)
        bench.hosts.starts = false
        bench.center.play("moss")
        clock.pass(31)
        assertEquals("timeout", sink.events.last().failure)
        assertEquals(30_000L, sink.events.last().loadMs)
        bench.center.session.value
            ?.reload()
        clock.settle()
        bench.center.close()
        clock.settle()
        assertEquals(listOf("game.attempt", "game.error", "game.attempt", "game.cancel"), sink.events.map { it.kind })
        assertNotEquals(sink.events.first().session, sink.events.last().session)
    }

    @Test
    fun idleStopsAtNinetySecondsAndRealInputRestartsAccumulation() = playTest { clock ->
        val sink = Sink()
        var lastTouch = clock.time.now()
        val activity = PlayActivity(sink, "moss", 3, null, "room", clock.time, clock.scope) { clock.time.now() - lastTouch }
        activity.ready()
        activity.presence(interactive = true, inRoom = true)
        clock.pass(110)
        assertEquals(listOf(20, 20, 20, 20, 10), sink.pulses.map { it.seconds })
        lastTouch = clock.time.now()
        clock.pass(6)
        activity.end()
        clock.settle()
        assertEquals(96, sink.pulses.sumOf { it.seconds })
        assertTrue(sink.pulses.all { it.multiplayer })
    }

    @Test
    fun aLostStartIsRetriedWithTheSameIdentityAndTheOriginalLoadTime() = playTest { clock ->
        val sink = Sink()
        sink.respond = { message ->
            when {
                message is PlayMessage.Active -> PlayReceipt(lease = "v2", acknowledgedSeconds = message.seconds)
                sink.events.count { it.kind == "game.start" } == 1 -> PlayReceipt(status = 503)
                else -> PlayReceipt(lease = "v2", pulseSeconds = 60, acknowledgedSeconds = 0)
            }
        }
        val activity = clock.launch(sink)
        clock.pass(14)
        assertEquals(1, sink.events.count { it.kind == "game.start" })
        clock.pass(46)
        val starts = sink.events.filter { it.kind == "game.start" }
        assertEquals(2, starts.size)
        assertEquals(starts.first().session, starts.last().session)
        assertEquals(starts.first().loadMs, starts.last().loadMs)
        assertEquals(60, sink.pulses.single().seconds)
        activity.end()
    }

    @Test
    fun explicitPauseAndRejectedStartDoNotRetry() = playTest { clock ->
        val sink = Sink()
        sink.respond = { message ->
            PlayReceipt(lease = "a", paused = message is PlayMessage.Active)
        }
        val activity = clock.launch(sink)
        clock.pass(120)
        activity.end()
        assertEquals(1, sink.pulses.size)
        val rejected = Sink().also { it.respond = { PlayReceipt(status = 403) } }
        val other = clock.launch(rejected)
        clock.pass(120)
        other.end()
        assertEquals(1, rejected.events.count { it.kind == "game.start" })
        assertTrue(rejected.pulses.isEmpty())
    }

    @Test
    fun idleEdgeFlushesOnceAndALateTouchOnlyCreditsTheActivePartOfTheTick() = playTest { clock ->
        val sink = Sink()
        sink.respond = { message ->
            PlayReceipt(lease = "a", pulseSeconds = 60, acknowledgedSeconds = (message as? PlayMessage.Active)?.seconds ?: 0)
        }
        var touched = clock.time.now()
        val activity = PlayActivity(sink, "g", 1, null, "unknown", clock.time, clock.scope) { clock.time.now() - touched }
        activity.ready()
        activity.presence(interactive = true, inRoom = false)
        clock.pass(110)
        assertEquals(listOf(60, 90), sink.pulses.map { it.seconds })
        touched = clock.time.now() + 750
        clock.pass(6)
        activity.end()
        clock.settle()
        assertEquals(listOf(60, 90, 95), sink.pulses.map { it.seconds })
    }

    @Test
    fun anUnobservedClockJumpDoesNotCreditSleep() = playTest { clock ->
        val sink = Sink()
        var sleep = 0L
        val time = PlayTime(clock.time.now, clock.time.sleep) { clock.time.monotonicMs() + sleep }
        val activity = PlayActivity(sink, "g", 1, null, "unknown", time, clock.scope) { null }
        activity.ready()
        activity.presence(interactive = true, inRoom = false)
        clock.pass(8)
        sleep += 180_000
        clock.pass(1)
        activity.end()
        clock.settle()
        assertEquals(8, sink.pulses.single().seconds)
    }

    @Test
    fun ambiguousLegacyDeliveryRetriesTheSameDelta() = playTest { clock ->
        val sink = Sink()
        sink.respond = { message ->
            if (message is PlayMessage.Active && sink.pulses.size == 1) PlayReceipt(status = 0) else PlayReceipt(lease = "a")
        }
        val activity = clock.launch(sink)
        clock.pass(33)
        activity.end()
        clock.settle()
        assertEquals(listOf(20, 20, 13), sink.pulses.map { it.seconds })
    }

    @Test
    fun cumulativeTotalsSurviveAnUncertainWriteAndAnInFlightClose() = playTest { clock ->
        val sink = Sink()
        val receipt = CompletableDeferred<PlayReceipt>()
        sink.respond = { message ->
            when {
                message !is PlayMessage.Active -> PlayReceipt(lease = "a", pulseSeconds = 60)
                sink.pulses.size == 1 -> throw IllegalStateException("offline")
                sink.pulses.size == 2 -> receipt.await()
                else -> PlayReceipt(lease = "c", acknowledgedSeconds = message.seconds)
            }
        }
        val activity = clock.launch(sink)
        clock.pass(72)
        activity.end()
        receipt.complete(PlayReceipt(lease = "b", acknowledgedSeconds = 60))
        clock.settle()
        assertEquals(listOf(60, 70, 72), sink.pulses.map { it.seconds })
        assertEquals(listOf("a", "a", "b"), sink.pulses.map { it.lease })
        assertTrue(sink.pulses.all { it.cumulative })
    }

    @Test
    fun longResumeRenewsOnceAndUsesNegotiatedCadenceWithoutAnotherStart() = playTest { clock ->
        val sink = Sink()
        sink.respond = { message ->
            when (message) {
                is PlayMessage.Event -> PlayReceipt(lease = "old", pulseSeconds = 60)
                is PlayMessage.Renew -> PlayReceipt(lease = "renewed", acknowledgedSeconds = 4)
                is PlayMessage.Active -> PlayReceipt(lease = "old", acknowledgedSeconds = message.seconds)
            }
        }
        val activity = clock.launch(sink)
        clock.pass(4)
        activity.presence(interactive = false, inRoom = true)
        clock.pass(650)
        activity.presence(interactive = true, inRoom = true)
        clock.pass(60)
        assertEquals(1, sink.messages.filterIsInstance<PlayMessage.Renew>().size)
        assertEquals(1, sink.events.count { it.kind == "game.start" })
        assertEquals("renewed", sink.pulses.last().lease)
        assertFalse(sink.pulses.last().cumulative)
        assertEquals(30, sink.pulses.last().seconds)
        activity.end()
    }

    @Test
    fun appBackgroundFlushesAndAnExpiredLeaseNeverReplaysTheStart() = playTest { clock ->
        val sink = Sink()
        sink.respond = { message ->
            when (message) {
                is PlayMessage.Event -> PlayReceipt(lease = "v1")
                is PlayMessage.Active -> PlayReceipt(status = 401)
                is PlayMessage.Renew -> PlayReceipt(status = 401)
            }
        }
        val bench = CenterBench(clock, activity = sink)
        bench.center.play("moss")
        clock.eventually("ready") { sink.events.size == 2 }
        clock.pass(11)
        bench.system.appState.value = AppState.Background
        clock.pass(12)
        assertEquals(11, sink.pulses.single().seconds)
        bench.system.appState.value = AppState.Active
        clock.pass(55)
        assertEquals(1, sink.messages.filterIsInstance<PlayMessage.Renew>().size)
        assertEquals(1, sink.pulses.size)
        assertEquals(1, sink.events.count { it.kind == "game.start" })
        bench.center.close()
    }

    @Test
    fun readyIsIndependentOfAnUnresponsiveCollectorAndRuntimeFailureIsReportedOnce() = playTest { clock ->
        val sink = Sink()
        sink.respond = { CompletableDeferred<PlayReceipt>().await() }
        val bench = CenterBench(clock, activity = sink)
        bench.account.id = null
        bench.center.play("moss")
        clock.eventually("running with no analytics response") {
            bench.center.session.value
                ?.phase == PlayPhase.Running
        }
        clock.pass(8)
        bench.hosts.made
            .single()
            .die()
        bench.center.close()
        clock.settle()
        assertEquals(listOf("game.attempt", "game.start", "game.error"), sink.events.map { it.kind })
        assertEquals("runtime", sink.events.last().failure)
        assertTrue(sink.pulses.isEmpty())
    }
}
