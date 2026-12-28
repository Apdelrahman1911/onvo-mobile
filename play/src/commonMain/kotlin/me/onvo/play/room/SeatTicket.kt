package me.onvo.play.room

import kotlinx.serialization.Serializable
import me.onvo.play.contract.DocumentStore
import me.onvo.play.contract.PlayError
import me.onvo.play.contract.RoomSeatProfile
import me.onvo.play.json.RawJSON
import me.onvo.play.network.PlayAPI
import me.onvo.play.network.RemoteDocuments
import me.onvo.play.network.decoded

/** The right to one seat, usable once on the socket. */
@Serializable
internal class SeatTicket(
    val ticket: String,
    val roomId: String,
    /** The room worker, part of the subprotocol. */
    val shard: String? = null,
    /** 1 when this room speaks the binary movement form. */
    val motion: Int? = null,
    /** 1 when the host can take the room, with this seat, to another game. */
    val handoff: Int? = null,
    val renewAfterMs: Double? = null,
    /** How long the service keeps the seat of a lost connection. */
    val recoveryMs: Double? = null,
    val socketUrl: String? = null,
) {
    val usesMotion: Boolean get() = motion == 1
    val usesHandoff: Boolean get() = handoff == 1
}

/** The way into the game a room went on with, for one seat that was in it. */
@Serializable
internal class SeatHandoff(
    val game: String,
    val version: Int,
    val generation: Int,
    /** A grant for this seat and nothing else: it can neither make rooms nor read saves. */
    val token: String,
) {
    val isValid: Boolean
        get() = generation > 0 && isGameID(game) && !game.startsWith("link_") && token.isNotEmpty()

    private fun isGameID(id: String) = id.length in 1..64 && id.all { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
}

/**
 * The calls of a room that keep a seat alive. They stay on the grant it was entered with, because
 * the seat belongs to that grant.
 */
internal class SeatService(
    val api: PlayAPI,
    private val grant: String,
    val room: String,
) {
    @Serializable
    private class Renewal(
        val renewAfterMs: Double? = null,
    )

    suspend fun resume(): SeatTicket = call("/resume").decoded()

    suspend fun people(): List<RoomSeatProfile> = api.play("rooms/$room/people", grant = grant).decoded()

    /** Takes everybody to another game. [generation] is the one the host saw when they chose. */
    suspend fun switchGame(
        game: String,
        generation: Int,
    ) {
        call("/switch", "game" to RawJSON.of(game), "generation" to RawJSON.of(generation))
    }

    suspend fun handoff(): SeatHandoff {
        val next = call("/handoff").decoded<SeatHandoff>()
        if (!next.isValid) throw PlayError.serviceUnavailable
        return next
    }

    /** Returns when to renew the next time, in milliseconds. */
    suspend fun renew(): Double? = call("/renew").decoded<Renewal>().renewAfterMs

    /** @param isCurrent false once a group collection belongs to an older group. */
    fun documents(
        collection: String,
        scope: String? = null,
        isCurrent: suspend () -> Boolean = { true },
    ): DocumentStore {
        val path = "rooms/$room/storage/$collection"
        val query = scope?.let { "?scope=$it" }.orEmpty()
        return RemoteDocuments { suffix, method, body ->
            if (!isCurrent()) throw PlayError("group_changed")
            val answer = api.play(path + suffix + query, method, body, grant)
            if (!isCurrent()) throw PlayError("group_changed")
            answer
        }
    }

    private suspend fun call(
        action: String,
        vararg fields: Pair<String, RawJSON?>,
    ): RawJSON = api.play("rooms/$room$action", body = RawJSON.objectOf(*fields), grant = grant)
}
