package me.onvo.feature.agents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.onvo.core.result.AppResult
import me.onvo.core.state.LoadState
import me.onvo.core.state.value
import me.onvo.domain.agents.AgentConsent
import me.onvo.domain.agents.AgentType
import me.onvo.domain.session.SessionGeneration
import me.onvo.feature.agents.state.AgentBoard
import me.onvo.feature.agents.state.Ending
import me.onvo.feature.agents.state.Handed

class AgentBoardTest {
    private val time = TestTime()
    private val owner = MutableStateFlow<String?>("7")

    private fun TestScope.board(agents: FakeAgents) = AgentBoard(agents, owner, backgroundScope, time).also { runCurrent() }

    @Test
    fun recopyRotatesTheCodeWithoutChangingAccess() = runTest {
        val agents = FakeAgents()
        val board = board(agents)
        board.load()
        val custom = AgentConsent.Custom(listOf("games:read"), "reef")
        val first = assertIs<Handed.Ready>(board.makeMessage(custom, AgentType.Claude))
        assertFalse(first.isAgain)
        assertTrue("\nsecret-ticket\n" in first.message.text)
        assertTrue("https://api.example.com/mcp/pair." in first.message.text)
        assertFalse("#" in first.message.text)
        assertFalse("secret" in "$first ${board.state.value}")
        val again = assertIs<Handed.Ready>(board.makeMessage(AgentConsent.Full()))
        assertTrue(again.isAgain)
        assertTrue("\nnew-ticket\n" in again.message.text)
        assertFalse("secret-ticket" in again.message.text)
        assertEquals(listOf<Pair<AgentConsent, String?>>(custom to null, custom to "l1"), agents.links)
        assertEquals(AgentType.Claude, agents.linkedType)
        agents.rows = listOf(pair("l2"))
        runCurrent()
        assertEquals(1, board.state.value.pending.size)
    }

    @Test
    fun afterARestartTheSameAccessGetsANewLink() = runTest {
        val agents = FakeAgents(pair("old"))
        val board = board(agents)
        board.load()
        assertTrue(board.state.value.isWaiting)
        board.makeMessage(AgentConsent.Full())
        assertEquals(listOf<Pair<AgentConsent, String?>>(AgentConsent.Custom(listOf("games:read"), "reef", 7200) to "old"), agents.links)
    }

    @Test
    fun theAgentConnects() = runTest {
        val agents = FakeAgents(app("a"))
        val board = board(agents)
        board.load()
        assertEquals(0, board.state.value.arrivals)
        board.makeMessage(AgentConsent.Full())
        agents.rows = listOf(app("a"), key("l1"))
        board.load()
        assertEquals(Ending.Connected("l1"), board.state.value.ending)
        assertEquals(1, board.state.value.arrivals)
        assertNull(board.state.value.request)
        board.load()
        assertEquals(1, board.state.value.arrivals)
    }

    @Test
    fun anAgentThatConnectsAfterARestartArrivesToo() = runTest {
        val agents = FakeAgents(pair("l1"))
        val board = board(agents)
        board.load()
        agents.rows = listOf(key("l1"))
        board.load()
        assertEquals(Ending.Connected("l1"), board.state.value.ending)
        assertEquals(1, board.state.value.arrivals)
    }

    @Test
    fun agentsOfTheFirstListAreNoNews() = runTest {
        val board = board(FakeAgents(app("a"), app("b", "ChatGPT")))
        board.expectApp()
        board.load()
        assertEquals(0, board.state.value.arrivals)
        assertTrue(board.state.value.isWaiting)
    }

    @Test
    fun nothingStaysAfterSigningOut() = runTest {
        val agents = FakeAgents()
        val board = board(agents)
        board.load()
        board.makeMessage(AgentConsent.Full())
        runCurrent()
        agents.connections.value = LoadState.Idle
        owner.value = null
        runCurrent()
        val state = board.state.value
        assertNull(state.request)
        assertFalse(state.isWaiting)
        assertNull(state.agents.value)
        assertNull(state.catalog.value)
    }

    @Test
    fun sameOwnerSigningInAgainCannotReuseThePreviousRequest() = runTest {
        val agents = FakeAgents()
        val board = board(agents)
        board.load()
        board.makeMessage(AgentConsent.Full())
        runCurrent()
        SessionGeneration.advance()
        assertIs<Handed.Busy>(board.makeMessage(AgentConsent.Full(), replacing = "l1"))
        runCurrent()
        assertFalse(board.state.value.hasLink)
        assertIs<Handed.Busy>(board.makeMessage(AgentConsent.Full(), replacing = "l1"))
        assertEquals(1, agents.links.size)
        board.makeMessage(AgentConsent.Full())
        assertNull(agents.links.last().second)
    }

    @Test
    fun aConflictRefreshesWithoutRetryOrRevokingTheConnectedAgent() = runTest {
        val agents = FakeAgents()
        val board = board(agents)
        board.load()
        board.makeMessage(AgentConsent.Full())
        runCurrent()
        agents.rows = listOf(key("l1"))
        agents.linkError = failure(409)
        val answer = assertIs<Handed.Refused>(board.makeMessage(AgentConsent.Full()))
        assertTrue(answer.wasReplacement)
        assertEquals(2, agents.links.size)
        assertTrue(agents.revoked.isEmpty())
        assertFalse(board.state.value.hasLink)
        assertEquals(
            "l1",
            board.state.value.connected
                .single()
                .id,
        )
    }

    @Test
    fun theLinkRunsOut() = runTest {
        val board = board(FakeAgents())
        board.load()
        board.makeMessage(AgentConsent.Full())
        board.load()
        time.pass(601)
        board.load()
        assertEquals(Ending.Expired, board.state.value.ending)
        assertNull(board.state.value.request)
    }

    @Test
    fun anAppConnectsWithTheAddress() = runTest {
        val agents = FakeAgents()
        val board = board(agents)
        board.load()
        board.expectApp()
        assertTrue(board.state.value.isWaiting)
        agents.rows = listOf(app("x", "ChatGPT"))
        board.load()
        assertEquals(Ending.Connected("x"), board.state.value.ending)
        board.expectApp()
        time.pass(121)
        board.load()
        assertNull(board.state.value.appUntil)
        assertEquals(1, board.state.value.arrivals)
    }

    @Test
    fun anAgentStaysWhenItCannotBeDisconnected() = runTest {
        val agents = FakeAgents(app("a"))
        val board = board(agents)
        board.load()
        agents.revokeError = failure(500)
        assertIs<AppResult.Failure<*>>(board.disconnect("a"))
        assertEquals(1, board.state.value.connected.size)
        agents.revokeError = null
        assertIs<AppResult.Success<*>>(board.disconnect("a"))
        runCurrent()
        assertTrue(
            board.state.value.connected
                .isEmpty(),
        )
    }

    @Test
    fun cancelingALinkThatWasJustUsedKeepsTheAgent() = runTest {
        val agents = FakeAgents(pair("l1"))
        val board = board(agents)
        board.load()
        agents.revokeError = failure(404)
        agents.rows = listOf(key("l1"))
        assertIs<AppResult.Failure<*>>(board.cancelLink("l1"))
        assertEquals(
            listOf("l1"),
            board.state.value.connected
                .map { it.id },
        )
    }

    @Test
    fun itLooksCloselyOnlyWhileSomebodyWaits() = runTest {
        val agents = FakeAgents()
        val board = board(agents)
        val watch = launch { board.watch() }
        runCurrent()
        assertEquals(1, agents.loads)
        advanceTimeBy(30.seconds)
        assertEquals(1, agents.loads)
        board.expectApp()
        advanceTimeBy(7.1.seconds)
        assertEquals(3, agents.loads)
        watch.cancel()
        advanceTimeBy(60.seconds)
        assertEquals(3, agents.loads)
    }
}
