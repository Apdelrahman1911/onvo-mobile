package me.onvo.presentation.feature.profile

import kotlin.test.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.feed.PostVisibility

@OptIn(ExperimentalCoroutinesApi::class)
class MyCommentsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()
    private fun store(repository: CommentsRepositoryFake) = PostInteractionStore(repository, CollectionDispatchers(dispatcher))
    private fun viewModel(repository: CommentsRepositoryFake, interactions: PostInteractionStore = store(repository)) =
        MyCommentsViewModel(repository, interactions, CollectionDispatchers(dispatcher))

    @Test fun openingLoadsOwnCommentsWithoutAProfileSelectorOrPerItemThreadReads() {
        val repository = CommentsRepositoryFake()
        val interactions = store(repository)
        val model = viewModel(repository, interactions)
        assertTrue(repository.requests.isEmpty(), "Construction alone must not fetch the private list")
        assertFalse(model.state.value.loaded)
        model.load()
        assertTrue(model.state.value.loading)
        assertEquals(PageCursor.FirstPage, repository.requests.single().cursor)
        val comment = collectionComment("private-comment").copy(isAnonymous = true, visibility = PostVisibility.Private,
            content = PostContent.Drawing("My anonymous reply", "https://example.invalid/private.png"))
        repository.requests.single().reply.success(comment)
        assertEquals(listOf(comment), model.state.value.items)
        assertFalse(model.state.value.items.single().isRoot)
        assertEquals(comment, interactions.posts.value[comment.id])
        assertTrue(model.state.value.loaded)
        assertFalse(model.state.value.loading)
        // The fake throws if the implementation selects a user feed or hydrates each thread.
        assertEquals(1, repository.requests.size)
    }

    @Test fun paginationDeduplicatesAndAllowsOnlyOneReadForTheCurrentCursor() {
        val repository = CommentsRepositoryFake()
        val model = viewModel(repository)
        val next = PageCursor.IdRange(lastId = "20", lastTimestamp = 100)
        model.load()
        repository.requests[0].reply.success(collectionComment("1"), collectionComment("2"), next = next)
        model.load(true); model.load(true)
        assertEquals(2, repository.requests.size)
        assertEquals(next, repository.requests[1].cursor)
        assertEquals(listOf("1", "2"), model.state.value.items.map { it.id })
        repository.requests[1].reply.success(collectionComment("2"), collectionComment("3"))
        assertEquals(listOf("1", "2", "3"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.hasMore)
        model.load(true)
        assertEquals(2, repository.requests.size)
    }

    @Test fun failedNextPageRetainsPrivateRowsAndRetryUsesThatCursor() {
        val repository = CommentsRepositoryFake()
        val model = viewModel(repository)
        val next = PageCursor.IdRange(lastId = "1")
        model.load(); repository.requests[0].reply.success(collectionComment("1"), next = next)
        model.load(true); repository.requests[1].reply.failure()
        assertTrue(model.state.value.error)
        assertFalse(model.state.value.loading)
        assertEquals(listOf("1"), model.state.value.items.map { it.id })
        model.retry()
        assertEquals(next, repository.requests[2].cursor)
        repository.requests[2].reply.success(collectionComment("2"))
        assertEquals(listOf("1", "2"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.error)
    }

    @Test fun initialFailureCanRetryAndAnEmptySuccessIsNotAnError() {
        val repository = CommentsRepositoryFake()
        val model = viewModel(repository)
        model.load(); repository.requests[0].reply.failure()
        assertTrue(model.state.value.error)
        assertFalse(model.state.value.loaded)
        model.retry()
        assertEquals(PageCursor.FirstPage, repository.requests[1].cursor)
        repository.requests[1].reply.success()
        assertTrue(model.state.value.loaded)
        assertTrue(model.state.value.items.isEmpty())
        assertFalse(model.state.value.error)
        assertFalse(model.state.value.hasMore)
    }

    @Test fun repeatedOrMissingCursorCannotCauseAnEndlessLoadMoreLoop() {
        listOf<PageCursor?>(PageCursor.IdRange(lastId = "1"), null).forEach { returnedCursor ->
            val repository = CommentsRepositoryFake()
            val model = viewModel(repository)
            val next = PageCursor.IdRange(lastId = "1")
            model.load(); repository.requests[0].reply.success(collectionComment("1"), next = next)
            model.load(true)
            repository.requests[1].reply.success(collectionComment("1"), next = returnedCursor, hasMore = true)
            assertFalse(model.state.value.hasMore)
            model.load(true)
            assertEquals(2, repository.requests.size)
            assertEquals(listOf("1"), model.state.value.items.map { it.id })
        }
    }

    @Test fun refreshWinsOverAnOlderPageAndReplacesOnlyAfterItsResponse() {
        val repository = CommentsRepositoryFake()
        val interactions = store(repository)
        val model = viewModel(repository, interactions)
        model.load(); repository.requests[0].reply.success(collectionComment("old"), next = PageCursor.IdRange(lastId = "old"))
        model.load(true); model.load()
        assertEquals(listOf("old"), model.state.value.items.map { it.id }, "Refresh keeps visible rows until success")
        repository.requests[2].reply.success(collectionComment("fresh"))
        repository.requests[1].reply.success(collectionComment("stale-next-page"))
        assertEquals(listOf("fresh"), model.state.value.items.map { it.id })
        assertFalse(interactions.posts.value.containsKey("stale-next-page"))
        assertFalse(model.state.value.loading)
    }

    @Test fun aLatePrivateResponseCannotRepopulateStateOrSharedCacheAfterAccountReset() {
        val repository = CommentsRepositoryFake()
        val interactions = store(repository)
        val model = viewModel(repository, interactions)
        model.load()
        interactions.clearSession()
        repository.requests[0].reply.success(collectionComment("old-account-private"))
        assertTrue(model.state.value.items.isEmpty())
        assertTrue(interactions.posts.value.isEmpty())
        model.load()
        repository.requests[1].reply.success(collectionComment("new-account"))
        assertEquals(listOf("new-account"), model.state.value.items.map { it.id })
        assertEquals(setOf("new-account"), interactions.posts.value.keys)
    }
}
