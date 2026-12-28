package me.onvo.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.onvo.play.contract.RoomAudience
import me.onvo.play.contract.RoomListing
import me.onvo.play.contract.RoomMember
import me.onvo.play.contract.RoomSnapshot
import me.onvo.play.contract.RoomVoiceChannel
import me.onvo.play.network.PlayEndpoint
import me.onvo.play.voice.VoiceSeat

class RoomSwitchParityTest {
    private fun snapshot(
        generation: Int = 1,
        voiceInstance: String? = "vi-1",
        isHost: Boolean = true,
        takesSwitch: Boolean = true,
    ) = RoomSnapshot(
        listing = RoomListing(id = "room-1", name = "Lobby", capacity = 6, occupied = 2, playing = 2, game = "g1"),
        voice = true,
        voiceAvailable = true,
        voiceRevision = 1,
        audience = RoomAudience(canChat = true, canSpeak = true, voice = RoomVoiceChannel.Room),
        hostID = if (isHost) "s1" else "s2",
        members =
            listOf(
                RoomMember(id = "s1", connected = true),
                RoomMember(id = "s2", connected = true),
            ),
        selfID = "s1",
        status = RoomSnapshot.Status.Connected,
        generation = generation,
        switchCapacity = if (takesSwitch) 8 else null,
        voiceInstance = voiceInstance,
    )

    @Test
    fun `voice seat continues across game switch when generation increments with same voice instance`() {
        val before = VoiceSeat.of(snapshot(generation = 1, voiceInstance = "vi-1"))!!
        val after = VoiceSeat.of(snapshot(generation = 2, voiceInstance = "vi-1"))!!
        val differentInstance = VoiceSeat.of(snapshot(generation = 2, voiceInstance = "vi-2"))!!
        assertTrue(before.continues(after))
        assertFalse(before.continues(differentInstance))
    }

    @Test
    fun `host can switch game when switchCapacity is advertised`() {
        assertTrue(snapshot(isHost = true, takesSwitch = true).canSwitchGame)
        assertFalse(snapshot(isHost = false, takesSwitch = true).canSwitchGame)
        assertFalse(snapshot(isHost = true, takesSwitch = false).canSwitchGame)
    }

    @Test
    fun `endpoint switches game path cleanly`() {
        val ep = PlayEndpoint(api = "https://api.onvo.me/v3", game = "g1")
        val next = ep.withGame("g2")
        assertEquals("g2", next.game)
        assertTrue(next.play("rooms").contains("/play/g2/rooms"))
    }
}
