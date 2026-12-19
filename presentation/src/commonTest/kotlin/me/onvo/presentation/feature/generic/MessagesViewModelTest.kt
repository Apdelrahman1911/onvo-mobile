package me.onvo.presentation.feature.generic

import androidx.lifecycle.viewModelScope
import kotlin.test.*
import kotlin.time.Instant
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.messaging.*
import me.onvo.domain.repository.*
import me.onvo.presentation.feature.profile.CollectionDispatchers
import me.onvo.presentation.feature.profile.PeopleRepositoryFake

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val models = mutableListOf<MessagesViewModel>()
    @BeforeTest fun setup() = Dispatchers.setMain(dispatcher)
    @AfterTest fun cleanup() { models.forEach { it.viewModelScope.cancel() }; Dispatchers.resetMain() }
    private fun model(repository: InboxFake) = MessagesViewModel(repository, InboxSettingsFake(),
        PeopleRepositoryFake(), CollectionDispatchers(dispatcher)).also { models += it }

    @Test fun changingTabsClearsOldRowsAndFailureDoesNotShowThemUnderAnotherTab() {
        val repository = InboxFake(); val model = model(repository)
        repository.requests[0].success(row("inbox"))
        model.onIntent(MessagesContract.Intent.TabChanged(InboxTab.Sent))
        assertTrue(model.state.value.conversations.isEmpty())
        repository.requests[1].failure()
        assertEquals(InboxTab.Sent, model.state.value.activeTab)
        assertTrue(model.state.value.conversations.isEmpty())
        assertNotNull(model.state.value.errorMessage)
        model.onIntent(MessagesContract.Intent.Retry)
        assertEquals(InboxTab.Sent, repository.requests[2].tab)
        assertEquals(PageCursor.FirstPage, repository.requests[2].cursor)
    }

    @Test fun refreshFailureRetainsRowsAndRetryRepeatsFirstPageEvenWithoutMorePages() {
        val repository = InboxFake(); val model = model(repository)
        repository.requests[0].success(row("old"))
        repeat(3) { model.onIntent(MessagesContract.Intent.Refresh) }
        assertEquals(2, repository.requests.size)
        repository.requests[1].failure()
        assertEquals(listOf("old"), model.state.value.conversations.map { it.id })
        assertFalse(model.state.value.errorIsLoadMore)
        model.onIntent(MessagesContract.Intent.Retry)
        assertEquals(3, repository.requests.size)
        assertEquals(PageCursor.FirstPage, repository.requests[2].cursor)
        assertTrue(model.state.value.isRefreshing)
        repository.requests[2].success(row("new"))
        assertEquals(listOf("new"), model.state.value.conversations.map { it.id })
        assertNull(model.state.value.errorMessage)
    }

    @Test fun appendFailureRetriesSameCursorOnceAndKeepsExistingRows() {
        val repository = InboxFake(); val model = model(repository)
        val next = PageCursor.IdRange(lastId = "older")
        repository.requests[0].success(row("new"), next = next)
        repeat(3) { model.onIntent(MessagesContract.Intent.LoadMore) }
        assertEquals(2, repository.requests.size)
        repository.requests[1].failure()
        assertTrue(model.state.value.errorIsLoadMore)
        repeat(3) { model.onIntent(MessagesContract.Intent.Retry) }
        assertEquals(3, repository.requests.size)
        assertEquals(next, repository.requests[2].cursor)
        repository.requests[2].success(row("new"), row("old"))
        assertEquals(listOf("new", "old"), model.state.value.conversations.map { it.id })
        assertFalse(model.state.value.hasMore)
        assertNull(model.state.value.errorMessage)
    }

    @Test fun delayedResponseCannotReplaceAnotherTabsMessages() {
        val repository = InboxFake(); val model = model(repository)
        model.onIntent(MessagesContract.Intent.TabChanged(InboxTab.Archive))
        repository.requests[1].success(row("archived"))
        repository.requests[0].success(row("late-inbox"))
        assertEquals(listOf("archived"), model.state.value.conversations.map { it.id })
        assertEquals(InboxTab.Archive, model.state.value.activeTab)
    }

    @Test fun initialLoadingAndTabReselectDoNotDuplicateRequests() {
        val repository = InboxFake(); val model = model(repository)
        repeat(3) {
            model.onIntent(MessagesContract.Intent.Refresh)
            model.onIntent(MessagesContract.Intent.TabChanged(InboxTab.Inbox))
        }
        assertEquals(1, repository.requests.size)
    }

    @Test fun unreadChangesOnlyAfterConfirmedVisibleReceiptAndFailedRowsCanRetryOnReentry() {
        val repository = InboxFake(); val model = model(repository)
        repository.requests[0].success(row("1"), row("2"), row("3", unread = false))
        repeat(3) { model.onIntent(MessagesContract.Intent.MessagesVisible(setOf("1", "3", "missing"))) }
        assertEquals(1, repository.receipts.size)
        assertEquals(listOf("1"), repository.receipts[0].ids)
        assertEquals(1, model.state.value.conversations[0].unreadCount)
        repository.receipts[0].response.complete(AppResult.failure(AppError.Network.NoConnection()))
        assertEquals(1, model.state.value.conversations[0].unreadCount)
        model.onIntent(MessagesContract.Intent.MessagesVisible(setOf("1")))
        assertEquals(1, repository.receipts.size, "Do not loop requests while a failed row stays visible")
        model.onIntent(MessagesContract.Intent.MessagesVisible(emptySet()))
        model.onIntent(MessagesContract.Intent.MessagesVisible(setOf("1")))
        repository.receipts[1].response.complete(AppResult.success(Unit))
        assertEquals(0, model.state.value.conversations[0].unreadCount)
        assertEquals(1, model.state.value.conversations[1].unreadCount, "Offscreen row stays unread")
    }

    @Test fun receiptResponseFromOldTabCannotClearNewTabUnreadAndSentNeverWritesReceipts() {
        val repository = InboxFake(); val model = model(repository)
        repository.requests[0].success(row("1"))
        model.onIntent(MessagesContract.Intent.MessagesVisible(setOf("1")))
        model.onIntent(MessagesContract.Intent.TabChanged(InboxTab.Archive))
        repository.requests[1].success(row("1"))
        repository.receipts[0].response.complete(AppResult.success(Unit))
        assertEquals(1, model.state.value.conversations[0].unreadCount)
        model.onIntent(MessagesContract.Intent.TabChanged(InboxTab.Sent))
        repository.requests[2].success(row("sent"))
        model.onIntent(MessagesContract.Intent.MessagesVisible(setOf("sent")))
        assertEquals(1, repository.receipts.size)
    }

    @Test fun viewportThresholdExcludesSliversAndSupportsLongQuestionsAndInsets() {
        assertFalse(isInboxRowReadable(41, 100, 0, 100))
        assertTrue(isInboxRowReadable(40, 100, 0, 100))
        assertFalse(isInboxRowReadable(-41, 100, 0, 100))
        assertTrue(isInboxRowReadable(-40, 100, 0, 100))
        assertTrue(isInboxRowReadable(0, 1200, 0, 800))
        assertFalse(isInboxRowReadable(321, 1200, 0, 800))
        assertTrue(isInboxRowReadable(80, 100, 20, 140))
        assertFalse(isInboxRowReadable(140, 100, 20, 140))
        assertFalse(isInboxRowReadable(0, 0, 0, 100))
        assertFalse(isInboxRowReadable(0, 100, 100, 100))
    }
}

private data class InboxRequest(val tab: InboxTab, val cursor: PageCursor,
    val response: CompletableDeferred<AppResult<InboxBucket, AppError>> = CompletableDeferred()) {
    fun success(vararg rows: Conversation, next: PageCursor? = null) = response.complete(
        AppResult.success(InboxBucket(tab, rows.toList().toPersistentList(), next != null, next)))
    fun failure() = response.complete(AppResult.failure(AppError.Network.NoConnection()))
}
private data class SeenRequest(val ids: List<String>, val response: CompletableDeferred<AppResult<Unit, AppError>> = CompletableDeferred())
private class InboxFake : MessagingRepository {
    val requests = mutableListOf<InboxRequest>()
    val receipts = mutableListOf<SeenRequest>()
    override suspend fun fetchInbox(tab: InboxTab, cursor: PageCursor): AppResult<InboxBucket, AppError> {
        val request = InboxRequest(tab, cursor); requests += request; return request.response.await()
    }
    override suspend fun markSeen(ids: List<String>): AppResult<Unit, AppError> {
        val request = SeenRequest(ids); receipts += request; return request.response.await()
    }
    override suspend fun fetchConversation(id: String, cursor: PageCursor) = error("Unexpected conversation")
    override suspend fun sendDirectMessage(toUserId: String, content: PostContent, anonymous: Boolean) = error("Unexpected send")
    override suspend fun replyToPost(messageId: String, threadId: String?, content: PostContent, anonymous: Boolean) = error("Unexpected reply")
    override suspend fun archive(conversationId: String) = error("Unexpected archive")
    override suspend fun unarchive(conversationId: String) = error("Unexpected unarchive")
    override suspend fun mute(conversationId: String) = error("Unexpected mute")
    override suspend fun unmute(conversationId: String) = error("Unexpected unmute")
    override suspend fun deleteConversation(conversationId: String) = error("Unexpected delete")
    override suspend fun fetchInboxRules() = error("Unexpected rules")
    override suspend fun updateInboxRules(rules: InboxRules) = error("Unexpected rules")
}
private class InboxSettingsFake : SettingsRepository {
    override suspend fun fetchInboxPrefs() = AppResult.success(InboxPrefs())
    override suspend fun fetch() = error("Unexpected settings")
    override suspend fun update(section: String, key: String, value: Boolean) = error("Unexpected update")
    override suspend fun changePassword(current: String, new: String) = error("Unexpected password")
    override suspend fun deleteAccount(type: AccountDeletionType) = error("Unexpected deletion")
    override suspend fun fetchSafety() = error("Unexpected safety")
    override suspend fun fetchNotificationPrefs() = error("Unexpected notifications")
}
private fun row(id: String, unread: Boolean = true): Conversation {
    val time = Instant.fromEpochMilliseconds(0)
    return Conversation(id, "sender", "sender", "Sender", null, false, false, if (unread) 1 else 0,
        MessageSnippet(id, "Question $id", false, time), time)
}
