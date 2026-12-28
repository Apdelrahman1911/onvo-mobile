package me.onvo.play.voice

import me.onvo.play.contract.RoomSnapshot
import me.onvo.play.contract.RoomVoiceChannel

/** What voice needs to know about a seat. */
internal data class VoiceSeat(
    /** New in every room, so it also tells two rooms apart. */
    val id: String,
    val room: String,
    /** Counts the games of the room. */
    val generation: Int = 0,
    /** The media room, where the service names it. */
    val instance: String? = null,
    val revision: Int,
    val channel: Channel,
    /** The room socket is up. Voice needs it: only the room can take rights away in time. */
    val isConnected: Boolean,
    val maySpeak: Boolean,
) {
    sealed interface Channel {
        data object Room : Channel

        data class Group(
            val scope: String?,
        ) : Channel
    }

    fun isSame(other: VoiceSeat) = id == other.id && room == other.room

    /** The same call still serves this seat. */
    fun hasSameMedia(other: VoiceSeat) =
        isSame(other) && generation == other.generation && instance == other.instance && revision == other.revision

    /** The next game of the room, with nothing else changed about who hears whom. */
    fun continues(other: VoiceSeat) =
        isSame(other) &&
            generation == other.generation + 1 &&
            instance != null &&
            instance == other.instance &&
            revision == other.revision &&
            channel == other.channel &&
            maySpeak == other.maySpeak

    companion object {
        /** Null when the room has no voice for this seat. */
        fun of(snapshot: RoomSnapshot?): VoiceSeat? {
            if (snapshot == null || !snapshot.isAudible || snapshot.status == RoomSnapshot.Status.Closed) return null
            val isConnected = snapshot.status == RoomSnapshot.Status.Connected
            val isGroup = snapshot.audience.voice == RoomVoiceChannel.Group
            return VoiceSeat(
                id = snapshot.selfID,
                room = snapshot.id,
                generation = snapshot.generation,
                instance = snapshot.voiceInstance,
                revision = snapshot.voiceRevision,
                channel = if (isGroup) Channel.Group(snapshot.audience.scope) else Channel.Room,
                isConnected = isConnected,
                maySpeak = isConnected && snapshot.me != null && snapshot.audience.canSpeak,
            )
        }
    }
}
