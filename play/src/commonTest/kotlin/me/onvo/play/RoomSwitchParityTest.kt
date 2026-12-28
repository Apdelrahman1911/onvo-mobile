package me.onvo.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import me.onvo.play.contract.RoomAudience
import me.onvo.play.contract.RoomListing
import me.onvo.play.contract.RoomMember
import me.onvo.play.contract.RoomSnapshot
import me.onvo.play.room.PlayEndpoint
import me.onvo.play.voice.VoiceSeat

class RoomSwitchParityTest {
    private fun snapshot(
        generation: Int = 1,
        voiceInstance: String? = "vi-1",
        isHost: Boolean = true,
        takesSwitch: Boolean = true,
    ) = RoomSnapshot(
        id = "room-1",
        selfID = "s1",
        status = RoomSnapshot.Status.Connected,
        listing = RoomListing(id = "room-1", name = "Lobby", occupied = 2, capacity = 6, game = "g1"),
        members =
            listOf(
                RoomMember(id = "s1", host = isHost, connected = true),
                RoomMember(id = "s2", host = false, connected = true),
            ),
        audience = RoomAudience(canChat = true, canSpeak = true, voiceChannel = "ch-1", voiceRevision = 1),
        voice = true,
        voiceAvailable = true,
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
        val ep = PlayEndpoint(baseURL = "https://api.onvo.me/v3", gameID = "g1")
        val next = ep.withGame("g2")
        assertEquals("g2", next.gameID)
        assertEquals("https://api.onvo.me/v3", next.baseURL)
    }
}
