package me.onvo.ui.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Regression for the Followers crash: `NoClassDefFoundError: Followers$Companion` at
 * `Followers.<clinit>`. Constructing each parameterized route forces its class initializer to run in
 * a clean test classpath — if a route's `<clinit>` referenced an unresolved generated companion (the
 * stale-dex failure that crashed the app) this test would throw `NoClassDefFoundError`. It also pins
 * the `Followers` default arg and the push/pop back-stack behavior the Profile counters rely on.
 */
class RoutesTest {
    @Test
    fun followers_route_constructs_and_pushes_then_pops_correctly() {
        val r = Followers(userId = "42")
        assertEquals("42", r.userId)
        assertEquals(false, r.showFollowing, "default showFollowing is false (Followers list)")

        val stack = TopLevelBackStack<OnvoRoute>(Home)
        stack.add(Profile(userId = "42"))
        stack.add(r)
        assertTrue(stack.backStack.last() is Followers, "Followers pushes onto the active tab stack")
        assertEquals(r, stack.backStack.last())

        stack.removeLast()
        assertTrue(stack.backStack.last() is Profile, "popping Followers returns to the Profile stack")
    }

    @Test
    fun following_variant_carries_show_following_true() {
        val r = Followers(userId = "7", showFollowing = true)
        assertTrue(r.showFollowing, "Following tab opens with showFollowing = true")
        assertEquals("7", r.userId)
    }

    @Test
    fun all_parameterized_routes_initialize_without_classloading_errors() {
        // Touch every parameterized route's <clinit> — the crash was a missing companion at init.
        val routes: List<OnvoRoute> =
            listOf(
                LoginPassword(candidateId = "1"),
                Profile(userId = "1"),
                PostDetails(postId = "1"),
                Followers(userId = "1"),
                Followers(userId = "1", showFollowing = true),
                StoryViewer(authorId = "1"),
                SendBox(),
                Conversation(userId = "1"),
                Reply(targetId = "1"),
                Browser(url = "https://onvo.me"),
                Report(targetId = "1"),
            )
        assertEquals(11, routes.size)
    }
}
