package me.onvo.presentation.feature.notifications

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import me.onvo.core.result.EmptyResult
import me.onvo.domain.feature.notifications.NotificationDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.notifications.AppNotification
import me.onvo.domain.feature.notifications.NotificationKind
import me.onvo.domain.repository.NotificationFilter
import me.onvo.domain.repository.NotificationsRepository
import me.onvo.presentation.feature.profile.CollectionDispatchers
import me.onvo.presentation.feature.profile.DeferredCollectionReply

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test fun selectingFilterDiscardsLateRowsAndRestartsPagination() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        model.onIntent(NotificationsContract.Intent.SelectFilter(NotificationFilter.Replies))
        repository.requests[1].success(notification("reply"))
        repository.requests[0].success(notification("old"))
        assertEquals(listOf(NotificationFilter.All, NotificationFilter.Replies), repository.filters)
        assertEquals("reply", model.state.value.items.single().id)
        model.onIntent(NotificationsContract.Intent.SelectFilter(NotificationFilter.Replies))
        assertEquals(2, repository.requests.size)
    }

    @Test fun pullingDuringInitialLoadDoesNotDuplicateOrRaceThePendingFetch() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        repeat(4) { model.onIntent(NotificationsContract.Intent.Refresh) }
        assertEquals(1, repository.requests.size)
        assertTrue(model.state.value.isLoading)
        assertFalse(model.state.value.isRefreshing)
        repository.requests[0].success(notification("1"), notification("1"), notification("2"))
        assertEquals(listOf("1", "2"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.isLoading)
    }

    @Test fun repeatedPullsKeepOneRefreshAndPreserveRowsUntilItCompletes() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        repository.requests[0].success(notification("old"))
        repeat(4) { model.onIntent(NotificationsContract.Intent.Refresh) }
        assertEquals(2, repository.requests.size)
        assertTrue(model.state.value.isRefreshing)
        assertFalse(model.state.value.isLoading)
        assertEquals(listOf("old"), model.state.value.items.map { it.id })
        repository.requests[1].success(notification("new"))
        assertEquals(listOf("new"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.isRefreshing)
    }

    @Test fun failureStopsRefreshRetainsExistingNotificationsAndAllowsRetry() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        repository.requests[0].success(notification("old"))
        model.onIntent(NotificationsContract.Intent.Refresh)
        repository.requests[1].failure()
        assertEquals(listOf("old"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.isRefreshing)
        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.error != null)
        model.onIntent(NotificationsContract.Intent.Refresh)
        assertEquals(3, repository.requests.size)
        repository.requests[2].success(notification("retried"))
        assertEquals(listOf("retried"), model.state.value.items.map { it.id })
        assertEquals(null, model.state.value.error)
    }

    @Test fun unexpectedTransportFailureCannotLeaveTheRefreshIndicatorRunning() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        repository.requests[0].success(notification("old"))
        repository.throwNext = true
        model.onIntent(NotificationsContract.Intent.Refresh)
        assertFalse(model.state.value.isRefreshing)
        assertFalse(model.state.value.isLoading)
        assertEquals(listOf("old"), model.state.value.items.map { it.id })
        assertTrue(model.state.value.error != null)
    }
    @Test fun paginationKeepsRowsAndRetryUsesTheSameCursor() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        val next = PageCursor.IdRange(lastId = "cursor-2")
        repository.requests[0].success(notification("1"), next = next)
        repeat(3) { model.onIntent(NotificationsContract.Intent.LoadMore) }
        assertEquals(2, repository.requests.size)
        assertEquals(next, repository.cursors.last())
        repository.requests[1].failure()
        assertEquals(listOf("1"), model.state.value.items.map { it.id })
        model.onIntent(NotificationsContract.Intent.Retry)
        assertEquals(next, repository.cursors.last())
        repository.requests[2].success(notification("1"), notification("2"))
        assertEquals(listOf("1", "2"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.hasMore)
        model.onIntent(NotificationsContract.Intent.LoadMore)
        assertEquals(3, repository.requests.size)
    }

    @Test fun refreshSupersedesPaginationAndIgnoresLatePage() {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        repository.requests[0].success(notification("1"), next = PageCursor.IdRange(lastId = "next"))
        model.onIntent(NotificationsContract.Intent.LoadMore)
        model.onIntent(NotificationsContract.Intent.Refresh)
        repository.requests[2].success(notification("fresh"))
        repository.requests[1].success(notification("stale"))
        assertEquals(listOf("fresh"), model.state.value.items.map { it.id })
        assertFalse(model.state.value.isLoadingMore)
    }

    @Test fun openUsesTypedTargetAndOnlyAcknowledgedReadClearsTheCue() = runTest {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        val effects = mutableListOf<NotificationsContract.Effect>()
        backgroundScope.launch(dispatcher) { model.effect.toList(effects) }
        val n = notification("1").copy(destination = NotificationDestination.Post("post", "reply"))
        repository.requests[0].success(n)
        repeat(3) { model.onIntent(NotificationsContract.Intent.ItemClicked(n)) }
        assertEquals(listOf<NotificationsContract.Effect>(NotificationsContract.Effect.Open(n.destination!!)), effects)
        assertEquals(1, repository.reads.size)
        assertFalse(model.state.value.items.single().isRead)
        repository.reads.single().complete(AppResult.success(Unit))
        assertTrue(model.state.value.items.single().isRead)
        assertTrue(model.state.value.pendingReads.isEmpty())
    }

    @Test fun unavailableDoesNotRouteOrReadAndExplicitReadFailureCanRetry() = runTest {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        val n = notification("1")
        repository.requests[0].success(n)
        model.onIntent(NotificationsContract.Intent.ItemClicked(n))
        assertTrue(repository.reads.isEmpty())
        model.onIntent(NotificationsContract.Intent.MarkRead(n.id))
        repository.reads[0].complete(AppResult.failure(AppError.Network.NoConnection()))
        assertFalse(model.state.value.items.single().isRead)
        assertTrue(model.state.value.pendingReads.isEmpty())
        model.onIntent(NotificationsContract.Intent.MarkRead(n.id))
        assertEquals(2, repository.reads.size)
        repository.reads[1].complete(AppResult.success(Unit))
        assertTrue(model.state.value.items.single().isRead)
    }

    @Test fun readCompletionCannotMarkNewGroupedActivityRead() = runTest {
        val repository = NotificationsFake()
        val model = NotificationsViewModel(repository, CollectionDispatchers(dispatcher))
        val n = notification("1")
        repository.requests[0].success(n)
        model.onIntent(NotificationsContract.Intent.MarkRead(n.id))
        model.onIntent(NotificationsContract.Intent.Refresh)
        repository.requests[1].success(n.copy(updatedAt = Instant.fromEpochMilliseconds(1000)))
        repository.reads[0].complete(AppResult.success(Unit))
        assertFalse(model.state.value.items.single().isRead)
        assertEquals("1970-01-01T00:00:00Z", repository.revisions.single())
    }

}

private class NotificationsFake : NotificationsRepository {
    val requests = mutableListOf<DeferredCollectionReply<AppNotification>>()
    val cursors = mutableListOf<PageCursor>()
    val filters = mutableListOf<NotificationFilter>()
    val reads = mutableListOf<CompletableDeferred<EmptyResult<AppError>>>()
    val revisions = mutableListOf<String>()
    var throwNext = false
    override suspend fun fetch(cursor: PageCursor, filter: NotificationFilter): AppResult<PagedResult<AppNotification>, AppError> {
        if (throwNext) { throwNext = false; error("Transport failed") }
        filters += filter
        cursors += cursor
        val response = DeferredCollectionReply<AppNotification>()
        requests += response
        return response.await()
    }
    override suspend fun markRead(id: String) = error("Must guard the displayed revision")
    override suspend fun markRead(id: String, expectedUpdatedAt: String): EmptyResult<AppError> {
        revisions += expectedUpdatedAt
        val response = CompletableDeferred<EmptyResult<AppError>>()
        reads += response
        return response.await()
    }
    override suspend fun remove(id: String) = AppResult.success(Unit)
    override suspend fun muteSource(postId: String) = AppResult.success(Unit)
}

private fun notification(id: String) = AppNotification(
    id = id, createdAt = Instant.fromEpochMilliseconds(0), isRead = false, kind = NotificationKind.System,
    actorUserId = null, actorUsername = null, actorAvatarUrl = null, postId = null, storyId = null,
    conversationId = null, title = id, body = "Notification $id",
)
