package me.onvo.presentation.feature.home

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.EmptyResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostCategory
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostEngagement
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.feed.PostThread
import me.onvo.domain.feature.feed.ViewerActions
import me.onvo.domain.repository.FeedRepository

/**
 * First ViewModel/MVI test in :presentation (closes the "zero VM tests" gap). Locks the Wave-2
 * fixes: optimistic like/bookmark + rollback, and the de-duplicating LoadMore pagination contract.
 *
 * Uses [UnconfinedTestDispatcher] on both Dispatchers.Main (for viewModelScope) and the injected
 * [DispatcherProvider] so the VM's launched work runs eagerly and state is assertable inline.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun store(repo: FakeFeedRepository) = PostInteractionStore(repo, TestDispatchers(testDispatcher))

    private fun vm(
        repo: FakeFeedRepository,
        interactions: PostInteractionStore = store(repo),
    ) = HomeViewModel(SavedStateHandle(), repo, interactions, TestDispatchers(testDispatcher))

    @Test
    fun initial_load_populates_posts() {
        val repo = FakeFeedRepository()
        repo.timelinePages += AppResult.Success(PagedResult(persistentListOf(post("1"), post("2")), null, hasMore = false))
        val sut = vm(repo)
        val s = sut.state.value
        assertFalse(s.isLoading)
        assertEquals(listOf("1", "2"), s.posts.map { it.id })
    }

    @Test
    fun toggle_like_applies_optimistically_and_persists() {
        val repo = FakeFeedRepository()
        repo.timelinePages +=
            AppResult.Success(
                PagedResult(persistentListOf(post("1", liked = false, likeCount = 5)), null, hasMore = false),
            )
        val sut = vm(repo)

        sut.onIntent(HomeContract.Intent.LikeToggled("1"))

        val post =
            sut.state.value.posts
                .first { it.id == "1" }
        assertTrue(post.viewerActions.liked, "heart should fill optimistically")
        assertEquals(6, post.engagement.likeCount, "like count should bump by 1")
        assertEquals(listOf("1"), repo.likeCalls, "repository.like should be invoked once")
    }

    @Test
    fun toggle_like_rolls_back_on_failure() {
        val repo = FakeFeedRepository()
        repo.likeResult = AppResult.Failure(AppError.Network.NoConnection())
        repo.timelinePages +=
            AppResult.Success(
                PagedResult(persistentListOf(post("1", liked = false, likeCount = 5)), null, hasMore = false),
            )
        val sut = vm(repo)

        sut.onIntent(HomeContract.Intent.LikeToggled("1"))

        val post =
            sut.state.value.posts
                .first { it.id == "1" }
        assertFalse(post.viewerActions.liked, "like should roll back after a failed request")
        assertEquals(5, post.engagement.likeCount, "like count should return to its original value")
    }

    @Test
    fun toggle_bookmark_applies_optimistically() {
        val repo = FakeFeedRepository()
        repo.timelinePages +=
            AppResult.Success(
                PagedResult(persistentListOf(post("1", bookmarked = false, bookmarkCount = 2)), null, hasMore = false),
            )
        val sut = vm(repo)

        sut.onIntent(HomeContract.Intent.BookmarkToggled("1"))

        val post =
            sut.state.value.posts
                .first { it.id == "1" }
        assertTrue(post.viewerActions.bookmarked)
        assertEquals(3, post.engagement.bookmarkCount)
        assertEquals(listOf("1"), repo.bookmarkCalls)
    }

    @Test
    fun load_more_appends_and_dedupes_by_id() {
        val repo = FakeFeedRepository()
        repo.timelinePages +=
            AppResult.Success(
                PagedResult(persistentListOf(post("1"), post("2")), PageCursor.IdRange(lastId = "2"), hasMore = true),
            )
        repo.timelinePages +=
            AppResult.Success(
                // page 2 re-includes id "2" (overlapping cursor) — must be de-duped, not crash the list.
                PagedResult(persistentListOf(post("2"), post("3")), null, hasMore = false),
            )
        val sut = vm(repo)

        sut.onIntent(HomeContract.Intent.LoadMore)

        val s = sut.state.value
        assertEquals(listOf("1", "2", "3"), s.posts.map { it.id }, "second page appended, duplicate id removed")
        assertFalse(s.hasMore)
        assertFalse(s.isLoadingMore, "append flag should clear after the page resolves")
    }

    @Test
    fun load_more_stops_when_a_page_yields_no_new_items() {
        // Issue #1: the local Spring timeline ignores the cursor and returns the SAME first page
        // every call (hasMore stays true). Without the grew-guard, LoadMore would refetch it forever.
        val repo = FakeFeedRepository()
        repo.timelinePages +=
            AppResult.Success(PagedResult(persistentListOf(post("1")), PageCursor.IdRange(lastId = "1"), hasMore = true))
        // Same single post again, still hasMore=true (a cursor-ignoring backend).
        repo.timelinePages +=
            AppResult.Success(PagedResult(persistentListOf(post("1")), PageCursor.IdRange(lastId = "1"), hasMore = true))
        val sut = vm(repo)

        sut.onIntent(HomeContract.Intent.LoadMore)

        val s = sut.state.value
        assertEquals(listOf("1"), s.posts.map { it.id }, "no new items merged in")
        assertFalse(s.hasMore, "grew-guard must flip hasMore off so the loop terminates")
    }

    @Test
    fun like_on_one_screen_syncs_to_another_through_the_shared_store() {
        // Two screens (e.g. Home + a post detail) backed by the SAME PostInteractionStore — the
        // exact scenario behind the sync bug. A like on screen A must appear on screen B with no
        // action of its own, proving the shared single-source-of-truth fix.
        val repo = FakeFeedRepository()
        repo.timelinePages +=
            AppResult.Success(PagedResult(persistentListOf(post("1", liked = false, likeCount = 5)), null, hasMore = false))
        repo.timelinePages +=
            AppResult.Success(PagedResult(persistentListOf(post("1", liked = false, likeCount = 5)), null, hasMore = false))
        val shared = store(repo)
        val screenA = vm(repo, shared)
        val screenB = vm(repo, shared)

        screenA.onIntent(HomeContract.Intent.LikeToggled("1"))

        val onB =
            screenB.state.value.posts
                .first { it.id == "1" }
        assertTrue(onB.viewerActions.liked, "a like on screen A must propagate to screen B via the shared store")
        assertEquals(6, onB.engagement.likeCount, "the synced like count must match")
    }

    @Test
    fun post_click_emits_navigate_effect() = runTest {
        val repo = FakeFeedRepository()
        repo.timelinePages += AppResult.Success(PagedResult(persistentListOf(post("9")), null, hasMore = false))
        val sut = vm(repo)

        sut.effect.test {
            sut.onIntent(HomeContract.Intent.PostClicked("9"))
            assertEquals(HomeContract.Effect.NavigateToPostDetails("9"), awaitItem())
        }
    }
}

// ---- Test doubles ---------------------------------------------------------

@OptIn(ExperimentalCoroutinesApi::class)
private class TestDispatchers(
    private val d: kotlinx.coroutines.CoroutineDispatcher,
) : DispatcherProvider {
    override val main = d
    override val io = d
    override val default = d
    override val unconfined = d
}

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

private class FakeFeedRepository : FeedRepository {
    val timelinePages = ArrayDeque<AppResult<PagedResult<Post>, AppError>>()
    var likeResult: EmptyResult<AppError> = AppResult.Success(Unit)
    var bookmarkResult: EmptyResult<AppError> = AppResult.Success(Unit)
    val likeCalls = mutableListOf<String>()
    val unlikeCalls = mutableListOf<String>()
    val bookmarkCalls = mutableListOf<String>()
    val unbookmarkCalls = mutableListOf<String>()

    override suspend fun fetchTimeline(cursor: PageCursor): AppResult<PagedResult<Post>, AppError> =
        timelinePages.removeFirstOrNull() ?: AppResult.Success(PagedResult.empty())

    override suspend fun like(id: String): EmptyResult<AppError> = likeResult.also { likeCalls += id }

    override suspend fun unlike(id: String): EmptyResult<AppError> = AppResult.Success(Unit).also { unlikeCalls += id }

    override suspend fun bookmark(id: String): EmptyResult<AppError> = bookmarkResult.also { bookmarkCalls += id }

    override suspend fun unbookmark(id: String): EmptyResult<AppError> = AppResult.Success(Unit).also { unbookmarkCalls += id }

    // --- unused by HomeViewModel; fail loudly if a future change starts calling them ---
    override suspend fun fetchCategoryFeed(
        category: PostCategory,
        cursor: PageCursor,
    ) = unused()

    override suspend fun fetchUserPosts(
        userId: String,
        cursor: PageCursor,
    ) = unused()

    override suspend fun fetchUserReposts(
        userId: String,
        cursor: PageCursor,
    ) = unused()

    override suspend fun fetchUserLikes(
        userId: String,
        cursor: PageCursor,
    ) = unused()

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

    override suspend fun repost(id: String): EmptyResult<AppError> = error("unused")

    override suspend fun unrepost(id: String): EmptyResult<AppError> = error("unused")

    override suspend fun fetchBookmarks(cursor: PageCursor) = unused()

    override suspend fun fetchPostLikers(
        postId: String,
        cursor: PageCursor,
    ) = error("unused")

    override suspend fun fetchReposters(
        threadId: String,
        cursor: PageCursor,
    ) = error("unused")

    private fun unused(): AppResult<PagedResult<Post>, AppError> = error("unused")
}
