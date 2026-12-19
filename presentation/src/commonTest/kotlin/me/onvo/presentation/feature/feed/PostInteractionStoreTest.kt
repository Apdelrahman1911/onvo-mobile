package me.onvo.presentation.feature.feed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostCategory
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostEngagement
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.feed.PostThread
import me.onvo.domain.feature.feed.ViewerActions
import me.onvo.domain.repository.FeedRepository

/**
 * Locks the [PostInteractionStore] concurrency contract that the cross-screen like/bookmark fix
 * depends on — the cases a single-dispatcher VM test can't reach. Uses a [StandardTestDispatcher] so
 * coroutine ordering is controllable and a gated repo so a toggle's network call can be held open
 * while another action runs, reproducing real overlapping awaits.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PostInteractionStoreTest {
    @Test
    fun toggle_like_flips_optimistically_then_persists_on_success() = runTest {
        val repo = GatedFeedRepository()
        val store = PostInteractionStore(repo, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(post("1", liked = false, likeCount = 5)))

        launch { store.toggleLike("1") }
        runCurrent() // optimistic flip applied; like call now awaiting the gate

        val mid = store.posts.value.getValue("1")
        assertTrue(mid.viewerActions.liked, "heart fills optimistically")
        assertEquals(6, mid.engagement.likeCount)
        assertEquals(listOf("1"), repo.likeCalls)

        repo.likeGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(
            store.posts.value
                .getValue("1")
                .viewerActions.liked,
            "stays liked after a successful call",
        )
    }

    @Test
    fun failed_like_rollback_is_field_scoped_and_preserves_a_concurrent_bookmark() = runTest {
        // The HIGH finding: a failed like must roll back ONLY its own fields, not a whole-post
        // snapshot — otherwise it wipes a bookmark that succeeded concurrently on the same post.
        val repo = GatedFeedRepository().apply { likeFails = true }
        val store = PostInteractionStore(repo, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(post("1", liked = false, bookmarked = false, likeCount = 5)))

        launch { store.toggleLike("1") } // captures snapshot (bookmarked=false), flips liked=true, awaits gate
        runCurrent()
        launch { store.toggleBookmark("1") } // succeeds immediately → bookmarked=true
        runCurrent()
        assertTrue(
            store.posts.value
                .getValue("1")
                .viewerActions.bookmarked,
            "bookmark applied while like is in flight",
        )

        repo.likeGate.complete(Unit) // like resolves → Failure → rollback
        advanceUntilIdle()

        val p = store.posts.value.getValue("1")
        assertFalse(p.viewerActions.liked, "failed like rolled back")
        assertEquals(5, p.engagement.likeCount, "like count restored")
        assertTrue(p.viewerActions.bookmarked, "the concurrent successful bookmark is NOT clobbered by the like rollback")
    }

    @Test
    fun seed_during_an_inflight_toggle_does_not_clobber_the_optimistic_state() = runTest {
        // The MEDIUM finding: a refresh/fetch landing inside a toggle's network window must not
        // revert the optimistic state with stale server values.
        val repo = GatedFeedRepository()
        val store = PostInteractionStore(repo, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(post("1", liked = false, likeCount = 5)))

        launch { store.toggleLike("1") } // liked=true optimistically, awaiting gate (pending)
        runCurrent()
        // A concurrent fetch re-seeds the same post with stale (pre-like) server data:
        store.seed(listOf(post("1", liked = false, likeCount = 5)))
        assertTrue(
            store.posts.value
                .getValue("1")
                .viewerActions.liked,
            "seed must leave an in-flight optimistic toggle untouched",
        )

        repo.likeGate.complete(Unit)
        advanceUntilIdle()
        assertTrue(
            store.posts.value
                .getValue("1")
                .viewerActions.liked,
            "like persists after the call succeeds",
        )
    }
}

// ---- Test doubles ---------------------------------------------------------

private fun dispatchers(d: CoroutineDispatcher): DispatcherProvider = object : DispatcherProvider {
    override val main = d
    override val io = d
    override val default = d
    override val unconfined = d
}

@OptIn(kotlin.time.ExperimentalTime::class)
private fun post(
    id: String,
    liked: Boolean = false,
    likeCount: Int = 0,
    bookmarked: Boolean = false,
    bookmarkCount: Int = 0,
): Post = Post(
    id = id,
    authorId = "author-$id",
    authorUsername = "user$id",
    authorFullname = null,
    authorAvatarUrl = null,
    authorIsVerified = false,
    createdAt = Instant.fromEpochMilliseconds(0),
    content = PostContent.Text("post $id"),
    replyToId = null,
    originalPostId = null,
    engagement = PostEngagement(likeCount, 0, 0, bookmarkCount, 0),
    viewerActions = ViewerActions(liked = liked, bookmarked = bookmarked, reposted = false, muted = false),
)

/** A feed repo whose `like` suspends on [likeGate] (so its network window can be held open). */
private class GatedFeedRepository : FeedRepository {
    val likeGate = CompletableDeferred<Unit>()
    var likeFails = false
    val likeCalls = mutableListOf<String>()

    override suspend fun like(id: String): EmptyResult<AppError> {
        likeCalls += id
        likeGate.await()
        return if (likeFails) AppResult.Failure(AppError.Network.NoConnection()) else AppResult.Success(Unit)
    }

    override suspend fun unlike(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun bookmark(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun unbookmark(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun repost(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun unrepost(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    // --- unused by the store ---
    override suspend fun fetchTimeline(cursor: PageCursor) = error("unused")

    override suspend fun fetchCategoryFeed(
        category: PostCategory,
        cursor: PageCursor,
    ) = error("unused")

    override suspend fun fetchUserPosts(
        userId: String,
        cursor: PageCursor,
    ) = error("unused")

    override suspend fun fetchUserReposts(
        userId: String,
        cursor: PageCursor,
    ) = error("unused")

    override suspend fun fetchUserLikes(
        userId: String,
        cursor: PageCursor,
    ) = error("unused")

    override suspend fun fetchPost(
        id: String,
        threadId: String?,
    ) = error("unused")

    override suspend fun fetchThread(
        rootId: String,
        threadId: String?,
    ): AppResult<PostThread, AppError> = error("unused")

    override suspend fun createPost(
        content: PostContent,
        anonymous: Boolean,
    ) = error("unused")

    override suspend fun deletePost(id: String): EmptyResult<AppError> = error("unused")

    override suspend fun undoDelete(id: String): EmptyResult<AppError> = error("unused")

    override suspend fun fetchBookmarks(cursor: PageCursor) = error("unused")

    override suspend fun fetchPostLikers(
        postId: String,
        cursor: PageCursor,
    ) = error("unused")

    override suspend fun fetchReposters(
        threadId: String,
        cursor: PageCursor,
    ) = error("unused")
}
