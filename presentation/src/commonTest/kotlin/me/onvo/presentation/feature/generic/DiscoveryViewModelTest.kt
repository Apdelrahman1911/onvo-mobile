package me.onvo.presentation.feature.generic

import androidx.lifecycle.viewModelScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.test.*
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostCategory
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.repository.FeedRepository
import me.onvo.presentation.feature.profile.CollectionDispatchers
import me.onvo.presentation.feature.profile.CommentsRepositoryFake
import me.onvo.presentation.feature.profile.collectionComment

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoveryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val models = mutableListOf<DiscoveryViewModel>()
    @BeforeTest fun setup() = Dispatchers.setMain(dispatcher)
    @AfterTest fun cleanup() { models.forEach { it.viewModelScope.cancel() }; Dispatchers.resetMain() }
    private fun model(feed: CategoryFeedFake): DiscoveryViewModel {
        val dispatchers = CollectionDispatchers(dispatcher)
        return DiscoveryViewModel(feed, PostInteractionStore(feed, dispatchers), dispatchers).also { models += it }
    }

    @Test fun selectedCategoryTapsPreserveLoadingContentAndPaginationWithoutRefetching() = runTest(dispatcher) {
        val feed = CategoryFeedFake(); val model = model(feed)
        repeat(3) { model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Technology)) }
        assertEquals(1, feed.requests.size)
        assertFalse(feed.requests[0].cancelled)
        assertTrue(model.state.value.isLoading)
        val next = PageCursor.IdRange(lastId = "movie-next")
        feed.requests[0].success("movie-1", next = next)
        val loaded = model.state.value
        repeat(3) { model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Technology)) }
        assertEquals(loaded, model.state.value)
        assertEquals(1, feed.requests.size)
        model.onIntent(DiscoveryContract.Intent.LoadMore)
        assertEquals(next, feed.requests[1].cursor)
        feed.requests[1].success("movie-2")
        val paged = model.state.value
        model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Technology))
        assertEquals(paged, model.state.value)
        assertEquals(listOf("movie-1", "movie-2"), paged.posts.map { it.id })
        assertEquals(2, feed.requests.size)
    }

    @Test fun rapidCategorySwitchesCancelSupersededRequestsAndLoadTheCurrentCategory() = runTest(dispatcher) {
        val feed = CategoryFeedFake(); val model = model(feed)
        model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Arts))
        assertTrue(feed.requests[0].cancelled)
        model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Entertainment))
        assertTrue(feed.requests[1].cancelled)
        assertEquals(listOf(PostCategory.Technology, PostCategory.Arts, PostCategory.Entertainment), feed.requests.map { it.category })
        assertFalse(feed.requests[2].cancelled)
        feed.requests[2].success("music")
        assertEquals(PostCategory.Entertainment, model.state.value.activeTab)
        assertEquals(listOf("music"), model.state.value.posts.map { it.id })
        assertFalse(model.state.value.isLoading)
    }

    @Test fun lateNonCooperativeCompletionCannotReplaceCurrentCategoryOrLoadingState() = runTest(dispatcher) {
        val feed = CategoryFeedFake(ignoreCancellation = true); val model = model(feed)
        model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Arts))
        feed.requests[0].success("stale-movie", next = PageCursor.IdRange(lastId = "stale-next"))
        assertTrue(model.state.value.isLoading, "An obsolete response must not stop the current loader")
        assertTrue(model.state.value.posts.isEmpty())
        model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Entertainment))
        feed.requests[2].success("current-music")
        val current = model.state.value
        feed.requests[1].success("stale-drawing", next = PageCursor.IdRange(lastId = "stale-next"))
        assertEquals(current, model.state.value)
        assertEquals(listOf("current-music"), current.posts.map { it.id })
    }

    @Test fun explicitRefreshStillReloadsTheSelectedCategoryAndCanRetryFailure() = runTest(dispatcher) {
        val feed = CategoryFeedFake(); val model = model(feed)
        feed.requests[0].success("existing")
        model.onIntent(DiscoveryContract.Intent.Refresh)
        assertEquals(2, feed.requests.size)
        assertTrue(model.state.value.isRefreshing)
        assertEquals(listOf("existing"), model.state.value.posts.map { it.id })
        feed.requests[1].failure()
        assertFalse(model.state.value.isRefreshing)
        model.onIntent(DiscoveryContract.Intent.Refresh)
        assertEquals(3, feed.requests.size)
        assertTrue(feed.requests.all { it.category == PostCategory.Technology && it.cursor == PageCursor.FirstPage })
        feed.requests[2].success("refreshed")
        assertEquals(listOf("refreshed"), model.state.value.posts.map { it.id })
        assertFalse(model.state.value.isRefreshing)
    }

    @Test fun categorySwitchCancelsOldPaginationAndStartsAtTheNewCategoryFirstPage() = runTest(dispatcher) {
        val feed = CategoryFeedFake(); val model = model(feed)
        feed.requests[0].success("movie", next = PageCursor.IdRange(lastId = "movie-next"))
        model.onIntent(DiscoveryContract.Intent.LoadMore)
        assertTrue(model.state.value.isLoadingMore)
        model.onIntent(DiscoveryContract.Intent.TabChanged(PostCategory.Arts))
        assertTrue(feed.requests[1].cancelled)
        assertEquals(PostCategory.Arts, feed.requests[2].category)
        assertEquals(PageCursor.FirstPage, feed.requests[2].cursor)
        assertFalse(model.state.value.isLoadingMore)
        feed.requests[2].success("drawing")
        val current = model.state.value
        feed.requests[1].success("late-movie-page", next = PageCursor.IdRange(lastId = "old-cursor"))
        assertEquals(current, model.state.value)
        assertEquals(listOf("drawing"), current.posts.map { it.id })
    }
}

private class CategoryRequest(val category: PostCategory, val cursor: PageCursor) {
    var cancelled = false
        private set
    private var continuation: Continuation<AppResult<PagedResult<Post>, AppError>>? = null
    suspend fun await(ignoreCancellation: Boolean): AppResult<PagedResult<Post>, AppError> =
        if (ignoreCancellation) suspendCoroutine { continuation = it }
        else suspendCancellableCoroutine { continuation = it; it.invokeOnCancellation { cancelled = true } }
    fun success(vararg ids: String, next: PageCursor? = null) = finish(AppResult.success(PagedResult(
        ids.map { collectionComment(it).copy(isRoot = true, replyToId = null) }.toPersistentList(), next, hasMore = next != null)))
    fun failure() = finish(AppResult.failure(AppError.Network.NoConnection()))
    private fun finish(result: AppResult<PagedResult<Post>, AppError>) {
        val waiting = checkNotNull(continuation); continuation = null; waiting.resume(result)
    }
}

private class CategoryFeedFake(private val ignoreCancellation: Boolean = false) : FeedRepository by CommentsRepositoryFake() {
    val requests = mutableListOf<CategoryRequest>()
    override suspend fun fetchCategoryFeed(category: PostCategory, cursor: PageCursor): AppResult<PagedResult<Post>, AppError> {
        val request = CategoryRequest(category, cursor); requests += request
        return request.await(ignoreCancellation)
    }
}
