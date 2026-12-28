package me.onvo.feature.player.room

import me.onvo.domain.games.Game
import me.onvo.play.contract.RoomSnapshot

/** Why a game cannot be the next one of a room. The service has the last word, but nobody should find out only after a tap. */
enum class SwitchBarrier {
    /** More people are here than can play it. */
    TooSmall,

    /** It needs more people than this room may ever have. */
    NeedsMore,

    /** Guests are here, and the game is only for accounts. */
    Members,
    ;

    val messageKey: String
        get() =
            when (this) {
                TooSmall -> "player.switch.tooSmall"
                NeedsMore -> "player.switch.needsMore"
                Members -> "player.switch.members"
            }

    companion object {
        fun of(
            game: Game,
            room: RoomSnapshot,
        ): SwitchBarrier? = when {
            game.capacity < room.listing.occupied -> TooSmall
            game.minPlayers > (room.switchCapacity ?: room.listing.capacity) -> NeedsMore
            !game.manifest.guests && room.members.any { it.guest } -> Members
            else -> null
        }
    }
}
