package me.onvo.domain.agents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import me.onvo.domain.build.AgentBriefing

class AgentsTest {
    private val now = Instant.parse("2026-12-25T10:00:00Z")
    private val key =
        AgentAccess(
            "1",
            "Claude",
            gameId = "reef-relay",
            scopes = listOf("games:read"),
            expiresAt = now + 1.days,
            channel = AgentAccess.Channel.Key,
        )

    @Test
    fun pairingSuppliesItsOwnGuideAndPreservesTheGameBrief() {
        val game = AgentBriefing("a", isRegistered = false, text = "Build it")
        val scopes = setOf("games:stage")
        val connected = game.lines(scopes, false, "https://onvo.test/")
        val pairing = game.lines(scopes, false, "https://onvo.test/", includeConnection = false)
        assertEquals("https://onvo.test/llms.txt", connected.single { it.key == "agents.guide.read" }.values["url"])
        assertEquals(connected.drop(2), pairing)
        assertEquals("a", pairing.first().values["id"])
    }

    @Test
    fun aConnectionEnds() {
        assertTrue(key.isConnected(now))
        assertTrue(key.copy(expiresAt = null).isConnected(now))
        assertFalse(key.isConnected(now + 1.days))
        assertFalse(key.copy(sessionEnded = true).isConnected(now))
        val link = key.copy(channel = AgentAccess.Channel.Pair, pendingUntil = now + 10.minutes)
        assertFalse(link.isConnected(now))
        assertTrue(link.isPending(now))
        assertFalse(link.isPending(now + 10.minutes))
    }

    @Test
    fun aNewLinkNeverHasMoreThanTheOldOne() {
        assertEquals(AgentConsent.Custom(listOf("games:read"), "reef-relay", 86_400), key.renewedConsent(now))
        assertEquals(AgentConsent.Full(60), key.copy(accountWide = true, expiresAt = now + 1.seconds).renewedConsent(now))
        assertEquals(AgentConsent.Full(null), key.copy(accountWide = true, expiresAt = null).renewedConsent(now))
    }

    @Test
    fun onlyKnownPlacesAreOpened() {
        assertTrue(AgentReturn.canOpen("https://claude.ai/callback?code=1"))
        assertTrue(AgentReturn.canOpen("https://chatgpt.com"))
        for (bad in listOf(
            "http://claude.ai/",
            "https://claude.ai.evil.example/",
            "https://claude.ai@evil.example/",
            "https://claude.ai:8443/",
            "https://evil.example\\@claude.ai/",
            "javascript:alert(1)//https://claude.ai",
        )) {
            assertFalse(AgentReturn.canOpen(bad), bad)
        }
    }

    @Test
    fun theMessageHoldsTheLinkAndHidesIt() {
        val message = AgentMessage.of(AgentLink("1", "https://api.test/v3/mcp/pair", "secret-ticket", null), now)
        assertEquals(
            """
            Connect to ONVO using this one-time token.
            secret-ticket
            Instructions: https://onvo.me/llms.txt
            POST {"ticket":"<token>"} once as JSON to https://api.test/v3/mcp/pair. Save data.key privately. Verify with GET data.actions using Authorization: Bearer <data.key>.
            Keep credentials out of replies, logs and files.
            Confirm the connection and stop.
            """.trimIndent(),
            message.text,
        )
        assertEquals(now + 10.minutes, message.until)
        assertFalse("ticket" in message.toString())
    }
}
