package me.onvo.data.games

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import me.onvo.core.dispatcher.DefaultDispatcherProvider
import me.onvo.data.MapStorage
import me.onvo.data.api.JsonRow
import me.onvo.domain.play.PlayMessage
import me.onvo.domain.session.SessionGeneration

class PlayActivityHttpTest {
    private val session = "1b26cafa-d1b1-4ad0-9c73-96fd20b5a6e3"
    private val lease = "L".repeat(50)
    private val start = PlayMessage.Event(session, 3, "unknown", "game.start", loadMs = 345)
    private val route = "POST games/moss/activity"

    @Test
    fun listingAndPlayUseTheSameGuestWithoutRecordingAnExtraPlay() = runTest {
        val world = GamesWorld(this, member = null)
        val client = PlayActivityHttp(world.api, MapStorage(), DefaultDispatcherProvider(), world.games)
        world.server.on(route) { data("""{}""") }
        client.send("moss", null, PlayMessage.Event("e05f018c-6e86-437d-b6ee-9029984c040b", 3, "unknown", "game.open"))
        client.send("moss", null, start)
        val (open, play) = world.server.calls.map { JsonRow(checkNotNull(it.body)) }
        assertEquals("game.open", open.text("kind"))
        assertEquals("android", open.text("platform"))
        assertEquals(36, open.text("guest")?.length)
        assertEquals(open.text("guest"), play.text("guest"))
        assertFalse(world.lists.hasNewPlays())
    }

    @Test
    fun aPausedResponseIsPreservedEvenWithAValidLease() = runTest {
        val world = GamesWorld(this, member = null)
        val client = PlayActivityHttp(world.api, MapStorage(), DefaultDispatcherProvider(), world.games)
        world.server.on("POST games/activity/active") { data("""{"lease":"$lease","paused":true}""") }
        val receipt = client.send("moss", null, PlayMessage.Active(lease, multiplayer = false, seconds = 10, cumulative = false))
        assertTrue(receipt.paused)
    }

    @Test
    fun guestIdIsStableAndActiveCarriesOnlyLeaseTimeAndMode() = runTest {
        val world = GamesWorld(this, member = null)
        val storage = MapStorage()
        val client = PlayActivityHttp(world.api, storage, DefaultDispatcherProvider(), world.games)
        world.server.on(route) { data("""{"lease":"$lease","pulseSeconds":60,"acknowledgedSeconds":0}""") }
        world.server.on("$route/renew") { data("""{"lease":"$lease"}""") }
        world.server.on("POST games/activity/active") { data("""{"lease":"$lease","acknowledgedSeconds":11}""") }
        val issued = client.send("moss", null, start)
        assertEquals(60, issued.pulseSeconds)
        assertEquals(lease, issued.lease)
        client.send("moss", null, PlayMessage.Renew(lease))
        val answer = client.send("moss", null, PlayMessage.Active(lease, multiplayer = false, seconds = 11, cumulative = true))
        assertEquals(11, answer.acknowledgedSeconds)
        val (event, renew, active) = world.server.calls.map { JsonRow(checkNotNull(it.body)) }
        assertEquals("android", event.text("platform"))
        assertEquals(36, event.text("guest")?.length)
        assertEquals(event.text("guest"), renew.text("guest"))
        assertEquals(setOf("lease", "guest"), renew.json.keys)
        assertEquals(setOf("lease", "multiplayer", "totalSeconds"), active.json.keys)
        assertFalse(world.lists.hasNewPlays())
    }

    @Test
    fun aRejectedV2ShapeFallsBackWithOneIdentityAndUpdatesTheLocalShelf() = runTest {
        val world = GamesWorld(this)
        val client = PlayActivityHttp(world.api, MapStorage(), DefaultDispatcherProvider(), world.games)
        world.server.on(route) { call ->
            if (call.body?.containsKey("platform") == true) refusal(422, "validation_failed") else data("""{"lease":"$lease"}""")
        }
        val answer = client.send("moss", SessionGeneration.current.toString(), start)
        assertEquals(lease, answer.lease)
        assertNull(answer.pulseSeconds)
        assertEquals(2, world.server.calls.size)
        val bodies = world.server.calls.map { JsonRow(checkNotNull(it.body)) }
        assertTrue(bodies.all { it.text("session") == session && it.text("guest") == null })
        assertEquals("direct", bodies.last().text("source"))
        assertEquals(setOf("source", "session", "kind", "version", "multiplayer"), bodies.last().json.keys)
        assertTrue(world.lists.hasNewPlays())
    }

    @Test
    fun noFallbackAfterAnAmbiguousFailureOrAccountSwitch() = runTest {
        val world = GamesWorld(this)
        val client = PlayActivityHttp(world.api, MapStorage(), DefaultDispatcherProvider(), world.games)
        world.server.on(route) { refusal(503) }
        client.send("moss", SessionGeneration.current.toString(), start)
        client.send("moss", "previous", start)
        client.send("../another", null, start)
        assertEquals(1, world.server.calls.size)
        assertFalse(world.lists.hasNewPlays())
    }
}
