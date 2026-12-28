package me.onvo.data.games

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.status
import me.onvo.core.result.AppResult
import me.onvo.data.api.Api
import me.onvo.data.api.Auth
import me.onvo.data.api.jsonBody
import me.onvo.domain.games.GameID
import me.onvo.domain.games.GamesRepository
import me.onvo.domain.play.PlayActivityApi
import me.onvo.domain.play.PlayMessage
import me.onvo.domain.play.PlayReceipt
import me.onvo.domain.session.SessionGeneration
import me.onvo.platform.storage.SecureStorage

/** Only the host can send activity. Route the game ID through the API, never through an event property. */
class PlayActivityHttp(
    private val api: Api,
    private val storage: SecureStorage,
    private val dispatchers: DispatcherProvider,
    private val games: GamesRepository,
    private val platform: String = "android",
) : PlayActivityApi {
    private val guestLock = Mutex()

    @OptIn(ExperimentalUuidApi::class)
    private suspend fun guestId() = withContext(dispatchers.io) {
        guestLock.withLock {
            val key = "onvo.play.guest"
            val old = storage.getString(key)
            if (old != null && Uuid.parseOrNull(old) != null) old else Uuid.random().toString().also { storage.putString(key, it) }
        }
    }

    override suspend fun send(
        gameId: String,
        signIn: String?,
        message: PlayMessage,
    ): PlayReceipt {
        if (!GameID.isValid(gameId)) return PlayReceipt(status = 400)
        val generation = SessionGeneration.current
        if (signIn != null && generation.toString() != signIn) return PlayReceipt(status = 401)
        val path = "games/$gameId/activity"
        val signed = signIn != null
        val guest = if (!signed && message !is PlayMessage.Active) guestId() else null
        val auth = if (signed) Auth.User else Auth.None
        return when (message) {
            is PlayMessage.Active -> {
                val key = if (message.cumulative) "totalSeconds" else "seconds"
                post(
                    "games/activity/active",
                    jsonBody("lease" to message.lease, "multiplayer" to message.multiplayer, key to message.seconds),
                    Auth.None,
                )
            }
            is PlayMessage.Renew -> post("$path/renew", jsonBody("lease" to message.lease, "guest" to guest), auth)
            is PlayMessage.Event -> {
                val first = post(path, message.body(guest, extended = true), auth)
                // Only a definitive validation rejection can fall back. A timeout may already have counted.
                val answer =
                    if ((first.status == 400 || first.status == 422) &&
                        (message.kind == "game.start" || message.kind == "game.error") &&
                        generation == SessionGeneration.current
                    ) {
                        post(path, message.body(guest, extended = false), auth)
                    } else {
                        first
                    }
                if (signed && answer.status == 200 && message.kind == "game.start" && generation == SessionGeneration.current) {
                    games.playRecorded(gameId)
                }
                answer
            }
        }
    }

    private fun PlayMessage.Event.body(
        guest: String?,
        extended: Boolean,
    ) = jsonBody(
        "guest" to guest,
        "session" to session,
        "version" to version,
        "kind" to kind,
        "source" to if (source == "unknown" && !extended) "direct" else source,
        "multiplayer" to multiplayer,
        "platform" to platform.takeIf { extended },
        "loadMs" to loadMs?.takeIf { extended },
        "failure" to failure?.takeIf { extended },
    )

    private suspend fun post(
        path: String,
        payload: JsonObject,
        auth: Auth,
    ): PlayReceipt {
        val response =
            api.post(path, payload, auth) { row ->
                PlayReceipt(
                    lease = row.string("lease")?.takeIf { it.length in 48..2048 },
                    acknowledgedSeconds = row.int("acknowledgedSeconds"),
                    pulseSeconds = row.int("pulseSeconds"),
                    paused = row.flag("paused") == true,
                )
            }
        return when (response) {
            is AppResult.Success -> response.value
            is AppResult.Failure -> PlayReceipt(status = response.error.status ?: 0)
        }
    }
}
