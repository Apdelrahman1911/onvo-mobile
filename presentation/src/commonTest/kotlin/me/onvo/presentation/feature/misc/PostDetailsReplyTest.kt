package me.onvo.presentation.feature.misc

import androidx.lifecycle.viewModelScope
import kotlin.test.*
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.feed.*

@OptIn(ExperimentalCoroutinesApi::class)
class PostDetailsReplyTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main = dispatcher
        override val io = dispatcher
        override val default = dispatcher
        override val unconfined = dispatcher
    }
    private val jobs = mutableListOf<CoroutineScope>()
    private val root = portPost("root").copy(threadId = "canonical")
    private val parent = portPost("parent").copy(threadId = "canonical", replyToId = root.id, isRoot = false)
    private val child = portPost("child").copy(threadId = "canonical", replyToId = parent.id, isRoot = false)

    @BeforeTest fun setup() = Dispatchers.setMain(dispatcher)
    @AfterTest fun cleanup() { jobs.forEach { it.cancel() }; Dispatchers.resetMain() }

    private fun details(feed: ReplyThreadFeed, store: PostInteractionStore = PostInteractionStore(feed, dispatchers)) =
        PostDetailsViewModel(feed, store, dispatchers).also { jobs += it.viewModelScope }

    @Test fun post_only_notification_cannot_select_a_comment_with_the_same_number() = runTest {
        val collision = parent.copy(id = "canonical")
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(collision)))
        val vm = details(feed)
        vm.onIntent(PostDetailsContract.Intent.Load(null, "canonical"))
        assertEquals(root.id, vm.state.value.focusedPostId)
        vm.onIntent(PostDetailsContract.Intent.Load(collision.id, "canonical"))
        assertEquals(collision.id, vm.state.value.focusedPostId)
        vm.onIntent(PostDetailsContract.Intent.Load(null, "canonical"))
        assertEquals(root.id, vm.state.value.focusedPostId)
    }

    @Test fun uncached_deep_link_is_not_cancelled_by_initial_empty_store_emission() = runTest {
        val queued = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(queued)
        val queuedDispatchers = object : DispatcherProvider {
            override val main = queued; override val io = queued
            override val default = queued; override val unconfined = queued
        }
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, queuedDispatchers)
        val vm = PostDetailsViewModel(feed, store, queuedDispatchers).also { jobs += it.viewModelScope }
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical"))
        advanceUntilIdle()
        assertEquals(root.id, vm.state.value.thread?.root?.id)
        assertEquals(parent.id, vm.state.value.focusedPostId)
        assertFalse(vm.state.value.isLoading)
        assertEquals(listOf<Pair<String, String?>>(parent.id to "canonical"), feed.reads)
    }

    @Test fun selected_parent_and_nested_reply_survive_lagging_refresh_then_reconcile_once() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(root.id, "canonical"))
        assertNull(vm.state.value.lastPublishedReplyId)
        val navigation = async { vm.effect.first() }
        vm.onIntent(PostDetailsContract.Intent.ReplyClicked(parent.id))
        assertEquals(PostDetailsContract.Effect.NavigateToReply(parent.id, "canonical"), navigation.await())

        feed.gate = CompletableDeferred()
        store.publish(child)
        assertEquals(child.id, vm.state.value.lastPublishedReplyId)
        assertEquals(parent.id, vm.state.value.focusedPostId)
        assertEquals(listOf(parent.id, child.id), vm.state.value.thread?.replies?.map { it.id })
        assertEquals(parent.id, vm.state.value.thread?.replies?.last()?.replyToId)
        assertEquals(0, vm.state.value.thread?.root?.engagement?.replyCount)
        assertEquals(1, vm.state.value.thread?.replies?.first()?.engagement?.replyCount)

        // The first post-write read is older than the publication: do not erase the child/count.
        feed.gate!!.complete(Unit)
        assertEquals(listOf(parent.id, child.id), vm.state.value.thread?.replies?.map { it.id })
        assertEquals(parent.id, vm.state.value.focusedPostId)
        assertEquals(1, vm.state.value.thread?.replies?.first()?.engagement?.replyCount)
        assertEquals<Pair<String, String?>>(root.id to "canonical", feed.reads.last())

        feed.gate = null
        feed.response = AppResult.success(PostThread(root, persistentListOf(parent.copy(engagement = parent.engagement.copy(replyCount = 1)), child)))
        vm.onIntent(PostDetailsContract.Intent.Load(root.id, "canonical", force = true))
        assertEquals(child.id, vm.state.value.lastPublishedReplyId)
        assertEquals(listOf(parent.id, child.id), vm.state.value.thread?.replies?.map { it.id })
        assertEquals(parent.id, vm.state.value.focusedPostId)
        assertEquals(1, vm.state.value.thread?.replies?.first()?.engagement?.replyCount)
    }

    @Test fun server_replies_and_unrelated_publications_do_not_request_reply_reveal() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(root.id, "canonical"))

        feed.response = AppResult.success(PostThread(root, persistentListOf(parent, child)))
        vm.onIntent(PostDetailsContract.Intent.Load(root.id, "canonical", force = true))
        assertEquals(listOf(parent.id, child.id), vm.state.value.thread?.replies?.map { it.id })
        assertNull(vm.state.value.lastPublishedReplyId)

        store.publish(child.copy(id = "unrelated", threadId = "other-thread"))
        store.publish(root.copy(id = "new-root", threadId = "new-thread"))
        assertNull(vm.state.value.lastPublishedReplyId)
        assertEquals(listOf(parent.id, child.id), vm.state.value.thread?.replies?.map { it.id })
    }

    @Test fun opening_another_thread_clears_the_confirmed_reply_reveal_marker() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(root.id, "canonical"))
        store.publish(child)
        assertEquals(child.id, vm.state.value.lastPublishedReplyId)

        val otherRoot = root.copy(id = "other-root", threadId = "other-thread")
        feed.response = AppResult.success(PostThread(otherRoot, persistentListOf()))
        vm.onIntent(PostDetailsContract.Intent.Load(otherRoot.id, "other-thread"))
        assertEquals(otherRoot.id, vm.state.value.thread?.root?.id)
        assertNull(vm.state.value.lastPublishedReplyId)
    }

    @Test fun failed_read_after_confirmed_nested_reply_keeps_full_ancestry_and_focus() = runTest {
        val grandchild = child.copy(id = "grandchild", replyToId = child.id)
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent, child)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(child.id, "canonical"))
        feed.response = AppResult.failure(AppError.Network.NoConnection())
        store.publish(grandchild)
        val thread = assertNotNull(vm.state.value.thread)
        assertEquals(root.id, thread.root.id)
        assertEquals(child.id, vm.state.value.focusedPostId)
        assertEquals(listOf(parent.id, child.id, grandchild.id), thread.replies.map { it.id })
        assertEquals(listOf(root.id, parent.id, child.id), thread.replies.map { it.replyToId })
        assertNotNull(vm.state.value.error)
    }

    @Test fun older_refresh_cannot_replace_a_later_confirmed_conversation() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical"))
        val olderRead = CompletableDeferred<Unit>()
        feed.gate = olderRead
        store.publish(child)

        feed.gate = null
        feed.response = AppResult.success(PostThread(root, persistentListOf(parent.copy(engagement = parent.engagement.copy(replyCount = 1)), child)))
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical", force = true))
        olderRead.complete(Unit)
        assertEquals(listOf(parent.id, child.id), vm.state.value.thread?.replies?.map { it.id })
        assertEquals(parent.id, vm.state.value.focusedPostId)
        assertEquals(1, vm.state.value.thread?.replies?.first()?.engagement?.replyCount)
    }

    @Test fun session_clear_rejects_late_reply_refresh_and_drops_selection() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical"))
        feed.gate = CompletableDeferred()
        store.publish(child)
        store.clearSession()
        feed.gate!!.complete(Unit)
        assertNull(vm.state.value.thread)
        assertNull(vm.state.value.focusedPostId)
        assertNull(vm.state.value.lastPublishedReplyId)
        assertFalse(vm.state.value.isLoading)
        assertTrue(store.posts.value.isEmpty())
    }

    @Test fun session_clear_during_uncached_load_stops_loading_without_a_posts_emission() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent))).apply { gate = CompletableDeferred() }
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical"))
        assertTrue(vm.state.value.isLoading)
        assertTrue(store.posts.value.isEmpty())
        store.clearSession()
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.focusedPostId)
        feed.gate!!.complete(Unit)
        assertNull(vm.state.value.thread)
        assertTrue(store.posts.value.isEmpty())
    }

    @Test fun pending_reply_keeps_changed_audience_when_a_lagging_read_omits_it() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical"))
        val oldPublicRead = CompletableDeferred<Unit>()
        feed.gate = oldPublicRead
        store.publish(child)

        val privateRoot = root.copy(visibility = PostVisibility.Private)
        val privateParent = parent.copy(visibility = PostVisibility.Private, engagement = parent.engagement.copy(replyCount = 1))
        store.seed(listOf(privateRoot, privateParent, child.copy(visibility = PostVisibility.Private)))
        feed.response = AppResult.success(PostThread(privateRoot, persistentListOf(privateParent)))
        feed.gate = null
        store.invalidate()
        oldPublicRead.complete(Unit)
        assertEquals(PostVisibility.Private, vm.state.value.thread?.replies?.last()?.visibility)
        assertEquals(PostVisibility.Private, store.posts.value[child.id]?.visibility)
        assertEquals(parent.id, vm.state.value.focusedPostId)
    }

    @Test fun revoked_thread_drops_retained_reply_instead_of_resurrecting_it_on_retry() = runTest {
        val feed = ReplyThreadFeed(PostThread(root, persistentListOf(parent)))
        val store = PostInteractionStore(feed, dispatchers)
        val vm = details(feed, store)
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical"))
        feed.response = AppResult.failure(AppError.Network.ClientError(404, "Unavailable"))
        store.publish(child)
        assertNull(vm.state.value.thread)
        assertNull(vm.state.value.lastPublishedReplyId)
        feed.response = AppResult.success(PostThread(root, persistentListOf(parent)))
        vm.onIntent(PostDetailsContract.Intent.Load(parent.id, "canonical", force = true))
        assertEquals(listOf(parent.id), vm.state.value.thread?.replies?.map { it.id })
    }
}

private class ReplyThreadFeed(initial: PostThread) : PortFeed() {
    var response: AppResult<PostThread, AppError> = AppResult.success(initial)
    var gate: CompletableDeferred<Unit>? = null
    val reads = mutableListOf<Pair<String, String?>>()
    override suspend fun fetchThread(rootId: String, threadId: String?): AppResult<PostThread, AppError> {
        reads += rootId to threadId
        val captured = response
        gate?.await()
        return captured
    }
}
