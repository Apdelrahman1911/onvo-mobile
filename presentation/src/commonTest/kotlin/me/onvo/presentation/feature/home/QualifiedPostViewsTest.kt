package me.onvo.presentation.feature.home

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.domain.feature.feed.*
import me.onvo.presentation.feature.misc.PortFeed
import me.onvo.presentation.feature.misc.portPost

@OptIn(ExperimentalCoroutinesApi::class)
class QualifiedPostViewsTest {
    private fun dispatchers(dispatcher: CoroutineDispatcher) = object : DispatcherProvider {
        override val main = dispatcher; override val io = dispatcher
        override val default = dispatcher; override val unconfined = dispatcher
    }

    @Test fun fast_scroll_cancels_unearned_views() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(portPost("one")))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("one")); runCurrent()
        advanceTimeBy(900); tracker.visible(emptySet())
        advanceTimeBy(500); runCurrent()
        assertTrue(feed.recordedViews.isEmpty())
        tracker.clear()
    }

    @Test fun qualified_posts_batch_once_and_survive_leaving_after_earning() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(portPost("one"), portPost("two")))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("one", "two")); runCurrent()
        advanceTimeBy(1000); runCurrent()
        tracker.visible(emptySet())
        advanceTimeBy(120); runCurrent()
        assertEquals(1, feed.recordedViews.size)
        assertEquals(setOf("one", "two"), feed.recordedViews.single().toSet())
        tracker.visible(setOf("one")); advanceTimeBy(1500); runCurrent()
        assertEquals(1, feed.recordedViews.size)
        assertEquals(1, store.posts.value.getValue("one").engagement.viewCount)
        tracker.clear()
    }

    @Test fun private_content_comments_and_unloaded_ids_never_qualify() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(portPost("private").copy(visibility = PostVisibility.Private), portPost("comment").copy(isRoot = false)))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("private", "comment", "missing")); runCurrent()
        advanceTimeBy(2000); runCurrent()
        assertTrue(feed.recordedViews.isEmpty())
        tracker.clear()
    }

    @Test fun logout_during_qualification_does_not_write_under_new_session() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(portPost("one")))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("one")); runCurrent()
        advanceTimeBy(600); store.clearSession()
        advanceTimeBy(1000); runCurrent()
        assertTrue(feed.recordedViews.isEmpty())
        tracker.clear()
    }
}
