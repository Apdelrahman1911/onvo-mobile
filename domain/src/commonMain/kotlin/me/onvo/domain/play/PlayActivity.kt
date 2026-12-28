package me.onvo.domain.play

/** Host-only activity. Neither credentials nor lease responses go to the game. */
fun interface PlayActivityApi {
    /** [signIn] is the local login generation. A guest has none. */
    suspend fun send(
        gameId: String,
        signIn: String?,
        message: PlayMessage,
    ): PlayReceipt
}

sealed interface PlayMessage {
    class Event(
        val session: String,
        val version: Int,
        val source: String,
        val kind: String,
        val loadMs: Long? = null,
        val failure: String? = null,
        val multiplayer: Boolean = false,
    ) : PlayMessage

    class Renew(
        val lease: String,
    ) : PlayMessage

    class Active(
        val lease: String,
        val multiplayer: Boolean,
        val seconds: Int,
        val cumulative: Boolean,
    ) : PlayMessage
}

/** A missing lease on a successful start turns time reporting off. */
class PlayReceipt(
    val status: Int = 200,
    val lease: String? = null,
    val acknowledgedSeconds: Int? = null,
    val pulseSeconds: Int? = null,
    val paused: Boolean = false,
)
