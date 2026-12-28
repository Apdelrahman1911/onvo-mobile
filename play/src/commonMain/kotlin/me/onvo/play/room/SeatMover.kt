package me.onvo.play.room

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import me.onvo.play.contract.PlayError
import me.onvo.play.contract.RoomMove
import me.onvo.play.json.RawJSON
import me.onvo.play.network.PlayAPI
import me.onvo.play.network.PlayEnvironment

/**
 * Takes one seat along to the game its room went on with.
 *
 * The service holds the seat for less than a minute. The proof of it stays good until a socket
 * has taken the new ticket, so everything here may be tried again until then.
 */
internal class SeatMover(
    private val service: SeatService,
    private val environment: PlayEnvironment,
) {
    private val time get() = environment.time

    suspend fun move(): RoomMove {
        val deadline = time.now() + WINDOW
        var attempt = 0
        while (true) {
            try {
                return take()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: PlayError) {
                currentCoroutineContext().ensureActive()
                if (!isWorthAnother(error)) throw error
                val delay = DELAYS[minOf(attempt, DELAYS.lastIndex)] + (time.random() * 200).toInt()
                if (time.now() + delay.milliseconds >= deadline) throw error
                attempt += 1
                time.sleep(delay.milliseconds)
            }
        }
    }

    private suspend fun take(): RoomMove {
        val next = service.handoff()
        val api = PlayAPI(service.api.endpoint.withGame(next.game), environment.transport)
        val admission = RoomAdmission(api, next.token, environment) {}
        val room = admission.enter(RoomAdmission.Door.Resume(service.room), RawJSON.objectOf())
        if (room.snapshot().generation != next.generation) {
            CoroutineScope(environment.dispatcher).launch { room.leave() }
            throw PlayError.gameChanged
        }
        return RoomMove(game = next.game, version = next.version, link = room)
    }

    private companion object {
        val DELAYS = listOf(300, 600, 1200, 2000, 3000)
        val WINDOW = 45.seconds

        /** The host may have chosen once more, and then the next answer names that game. */
        fun isWorthAnother(error: PlayError): Boolean =
            error.code == PlayError.gameChanged.code || (error != PlayError.cancelled && !RoomRecovery.isFinal(error))
    }
}
