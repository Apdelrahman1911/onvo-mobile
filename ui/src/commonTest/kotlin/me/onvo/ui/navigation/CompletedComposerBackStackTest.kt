package me.onvo.ui.navigation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class CompletedComposerBackStackTest {
    @Test fun sentQuestionReturnsHomeWithoutReopeningTheRecipientOrComposer() {
        listOf(SendBox(toUserId = "recipient"), Conversation("recipient")).forEach { composer ->
            val stack = TopLevelBackStack<OnvoRoute>(Home)
            stack.switchTopLevel(Messages)
            stack.add(Profile(userId = "recipient"))
            stack.add(composer)
            stack.returnToRoot(Home)
            assertSame(Home, stack.topLevelKey)
            assertEquals(1, stack.activeStackDepth)
            assertEquals(listOf(Messages, Home), stack.backStack.toList())
            stack.removeLast()
            assertEquals(listOf(Messages), stack.backStack.toList(), "Back must not return to a sent draft")
        }
    }

    @Test fun publishingFromHomeRemovesTheCompletedComposerAndItsOldDetail() {
        val stack = TopLevelBackStack<OnvoRoute>(Home)
        stack.add(PostDetails("source", "thread"))
        stack.add(SendBox(quotePostId = "source"))
        stack.returnToRoot(Home)
        assertEquals(listOf(Home), stack.backStack.toList())
        assertSame(Home, stack.topLevelKey)
        assertEquals(1, stack.activeStackDepth)
        stack.removeLast()
        assertEquals(listOf(Home), stack.backStack.toList(), "System back never empties NavDisplay")
    }

    @Test fun completingFromAnotherTabKeepsUnrelatedHistoryButNeverRestoresTheComposer() {
        val stack = TopLevelBackStack<OnvoRoute>(Home)
        stack.add(PostDetails("home-detail"))
        stack.switchTopLevel(Discovery)
        val discoveryProfile = Profile(userId = "another-user")
        stack.add(discoveryProfile)
        stack.switchTopLevel(Messages)
        stack.add(Reply("question", "thread"))
        stack.add(SendBox(inboxMessageId = "question"))
        stack.returnToRoot(Home)
        assertEquals(listOf(Discovery, discoveryProfile, Messages, Home), stack.backStack.toList())
        assertEquals(1, stack.activeStackDepth)
        assertFalse(stack.backStack.any { it is SendBox || it is Reply })
        stack.removeLast()
        assertSame(Messages, stack.topLevelKey)
        assertEquals(1, stack.activeStackDepth)
        stack.removeLast()
        assertSame(Discovery, stack.topLevelKey)
        assertEquals(discoveryProfile, stack.backStack.last())
    }

    @Test fun completingToAnUnvisitedHomeSeedsOneRootAndIsIdempotent() {
        val stack = TopLevelBackStack<OnvoRoute>(Messages)
        stack.add(SendBox(inboxMessageId = "question"))
        stack.returnToRoot(Home)
        stack.returnToRoot(Home)
        assertEquals(listOf(Messages, Home), stack.backStack.toList())
        assertEquals(1, stack.backStack.count { it == Home })
        repeat(4) { stack.removeLast(); assertTrue(stack.backStack.isNotEmpty()) }
        assertEquals(listOf(Messages), stack.backStack.toList())
    }

    @Test fun ownCommentsRouteHasNoProfileSelectionAndReturnsToItsOpeningProfile() {
        val stack = TopLevelBackStack<OnvoRoute>(Home)
        val self = Profile()
        stack.add(self)
        val privateList: OnvoRoute = MyComments
        stack.add(privateList)
        assertSame(MyComments, stack.backStack.last())
        stack.removeLast()
        assertEquals(self, stack.backStack.last())
        // Unlike Followers(userId), the private route is a singleton with no caller-selected user.
        assertSame(MyComments, privateList)
    }
}
