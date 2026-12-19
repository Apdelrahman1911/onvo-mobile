package me.onvo.presentation.feature.misc

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlin.test.*
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.*
import me.onvo.domain.common.*
import me.onvo.domain.feature.feed.*
import me.onvo.domain.feature.media.UploadedMedia
import me.onvo.domain.feature.messaging.*
import me.onvo.domain.repository.*
import me.onvo.presentation.feature.home.*

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeParityTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main = dispatcher; override val io = dispatcher
        override val default = dispatcher; override val unconfined = dispatcher
    }
    private val jobs = mutableListOf<CoroutineScope>()
    @BeforeTest fun setup() = Dispatchers.setMain(dispatcher)
    @AfterTest fun cleanup() { jobs.forEach { it.cancel() }; Dispatchers.resetMain() }
    private fun composer(feed: PortFeed = PortFeed(), media: PortMedia = PortMedia(), messages: PortMessages = PortMessages(),
        store: PostInteractionStore = PostInteractionStore(feed, dispatchers)) =
        SendBoxViewModel(messages, feed, media, store, dispatchers).also { jobs += it.viewModelScope }

    @Test fun drawing_retry_reuses_upload_and_duplicate_tap_does_not_duplicate_write() = runTest {
        val feed = PortFeed().apply { publicationGate = CompletableDeferred(); failWrite = true }
        val media = PortMedia()
        val vm = composer(feed, media)
        vm.onIntent(SendBoxContract.Intent.TextChanged("kept draft"))
        vm.onIntent(SendBoxContract.Intent.MediaBytesSelected(byteArrayOf(1, 2, 3), true))
        vm.onIntent(SendBoxContract.Intent.Submit)
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(1, media.uploads)
        assertEquals(1, feed.writes)
        assertTrue(vm.state.value.isSending)
        feed.publicationGate!!.complete(Unit)
        assertEquals("kept draft", vm.state.value.text)
        assertNotNull(vm.state.value.mediaBytes)
        assertFalse(vm.state.value.isSending)
        feed.failWrite = false
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(1, media.uploads)
        assertEquals(2, feed.writes)
        assertEquals("upload-1", feed.attachment?.mediaUploadId)
        assertEquals("", vm.state.value.text)
    }

    @Test fun private_post_publishes_confirmed_root_and_timeline_effect() = runTest {
        val feed = PortFeed()
        val vm = composer(feed)
        val effect = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.AudienceChanged(PostVisibility.Private))
        vm.onIntent(SendBoxContract.Intent.TextChanged("private"))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(PostVisibility.Private, feed.audience)
        assertEquals(SendBoxContract.Effect.Published("thread-created"), effect.await())
    }

    @Test fun question_confirms_delivery_once_before_returning_home() = runTest {
        val messages = PortMessages().apply { questionGate = CompletableDeferred() }
        val vm = composer(messages = messages)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Question, "recipient")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("  hello  "))
        val effect = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.Submit)
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(1, messages.questions)
        assertEquals("recipient", messages.questionRecipient)
        assertEquals(PostContent.Text("hello"), messages.questionContent)
        assertTrue(messages.questionAnonymous)
        assertTrue(vm.state.value.isSending)
        assertFalse(effect.isCompleted, "Don't leave the composer or report success before confirmed delivery")

        messages.questionGate!!.complete(Unit)
        assertEquals(SendBoxContract.Effect.MessageSent, effect.await())
        assertEquals("", vm.state.value.text)
        assertFalse(vm.state.value.isSending)
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(1, messages.questions)
    }

    @Test fun failed_question_keeps_text_and_drawing_until_confirmed_retry() = runTest {
        val messages = PortMessages().apply { failQuestion = true }
        val media = PortMedia()
        val vm = composer(media = media, messages = messages)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Question, "recipient")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("keep my message"))
        val drawing = byteArrayOf(1, 2, 3)
        vm.onIntent(SendBoxContract.Intent.MediaBytesSelected(drawing, true))
        val failure = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertIs<SendBoxContract.Effect.Error>(failure.await())
        assertEquals("keep my message", vm.state.value.text)
        assertContentEquals(drawing, vm.state.value.mediaBytes)
        assertTrue(vm.state.value.canSend)

        messages.failQuestion = false
        val success = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(SendBoxContract.Effect.MessageSent, success.await())
        assertEquals(1, media.uploads)
        assertEquals(2, messages.questions)
        assertEquals("upload-1", messages.questionAttachment?.mediaUploadId)
        assertFalse(vm.state.value.hasAttachment)
    }

    @Test fun drawing_only_question_delivers_without_requiring_text() = runTest {
        val messages = PortMessages()
        val vm = composer(messages = messages)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Question, "recipient")))
        vm.onIntent(SendBoxContract.Intent.MediaBytesSelected(byteArrayOf(1), true))
        assertTrue(vm.state.value.canSend)
        val effect = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(SendBoxContract.Effect.MessageSent, effect.await())
        assertEquals(PostContent.Drawing(null, "https://example.test/drawing.png"), messages.questionContent)
        assertEquals(1, messages.questions)
    }

    @Test fun comments_use_explicit_canonical_thread_and_never_publish_an_inbox_answer() = runTest {
        val messages = PortMessages()
        val vm = composer(messages = messages)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Comment, "parent", "thread-42")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("comment"))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals("thread-42", messages.commentThread)
        assertEquals("parent", messages.commentParent)
        assertEquals(0, messages.answers)
    }

    @Test fun nested_comment_retains_parent_and_canonical_thread_after_publication() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers)
        val parent = portPost("parent").copy(threadId = "canonical", replyToId = "root", isRoot = false)
        store.seed(listOf(parent))
        val messages = PortMessages()
        val vm = composer(feed, messages = messages, store = store)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Comment, parent.id, "canonical")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("nested reply"))
        val effect = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.SubmitPostReply(parent.id))

        assertEquals(SendBoxContract.Effect.Sent, effect.await())
        assertEquals("canonical", messages.commentThread)
        assertEquals(parent.id, messages.commentParent)
        assertEquals(ComposeTarget(ComposeKind.Comment, parent.id, "canonical"), vm.state.value.target)
        assertEquals(parent.id, vm.state.value.source?.id)
        val confirmed = assertNotNull(store.posts.value["comment"])
        assertEquals(parent.id, confirmed.replyToId)
        assertEquals("canonical", confirmed.threadId)
        assertFalse(confirmed.isRoot)
        assertEquals(0, feed.writes)
        assertEquals(0, messages.answers)
    }

    @Test fun canonical_resolution_and_retry_keep_nested_draft_without_uploading_unsupported_comment_media() = runTest {
        val media = PortMedia()
        val messages = PortMessages().apply { failComment = true }
        val vm = composer(media = media, messages = messages)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Comment, "parent")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("keep nested draft"))
        vm.onIntent(SendBoxContract.Intent.MediaBytesSelected(byteArrayOf(1), true))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(0, media.uploads)
        assertEquals("keep nested draft", vm.state.value.text)

        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Comment, "parent", "thread-parent")))
        assertEquals("keep nested draft", vm.state.value.text)
        assertNull(vm.state.value.mediaBytes)
        messages.failComment = false
        vm.onIntent(SendBoxContract.Intent.SubmitPostReply("parent"))
        assertEquals(0, media.uploads)
        assertEquals(2, messages.comments)
        assertEquals("parent", messages.commentParent)
        assertEquals("thread-parent", messages.commentThread)
    }

    @Test fun canonical_root_cannot_replace_selected_comment_preview() = runTest {
        val feed = object : PortFeed() {
            override suspend fun fetchPost(id: String, threadId: String?): AppResult<Post, AppError> =
                AppResult.success(portPost("root").copy(threadId = threadId))
        }
        val messages = PortMessages()
        val vm = composer(feed, messages = messages)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Comment, "parent", "canonical")))
        assertNotNull(vm.state.value.error)
        vm.onIntent(SendBoxContract.Intent.TextChanged("nested"))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertNull(vm.state.value.source)
        assertFalse(vm.state.value.canSend)
        assertEquals(0, messages.comments)
    }

    @Test fun missing_comment_thread_fails_without_falling_back_to_answer() = runTest {
        val feed = PortFeed()
        val messages = PortMessages()
        val store = PostInteractionStore(feed, dispatchers)
        store.seed(listOf(portPost("missing").copy(threadId = null, isRoot = false)))
        val vm = composer(feed, messages = messages, store = store)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Comment, "missing")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("keep me"))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(0, messages.answers)
        assertNull(messages.commentThread)
        assertEquals("keep me", vm.state.value.text)
        assertNotNull(vm.state.value.error)
    }

    @Test fun inbox_answer_has_separate_publication_path() = runTest {
        val messages = PortMessages()
        val vm = composer(messages = messages)
        val effect = async { vm.effect.first() }
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Answer, "question-9")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("answer"))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(1, messages.answers)
        assertEquals("question-9", messages.answerId)
        assertNull(messages.commentThread)
        assertEquals(SendBoxContract.Effect.Published("thread-answer"), effect.await())
    }

    @Test fun quote_needs_public_source_and_nonblank_commentary() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers)
        store.seed(listOf(portPost("source").copy(visibility = PostVisibility.Private)))
        val vm = composer(feed, store = store)
        vm.onIntent(SendBoxContract.Intent.Configure(ComposeTarget(ComposeKind.Quote, "source")))
        vm.onIntent(SendBoxContract.Intent.TextChanged("thought"))
        vm.onIntent(SendBoxContract.Intent.Submit)
        assertEquals(0, feed.writes)
        assertFalse(vm.state.value.canSend)
        assertFalse(SendBoxContract.State(target = ComposeTarget(ComposeKind.Quote, "public"), source = portPost("public"),
            mediaBytes = byteArrayOf(1)).canSend)
    }

    @Test fun account_switch_after_upload_prevents_late_publication() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers)
        val media = PortMedia().apply { gate = CompletableDeferred() }
        val vm = composer(feed, media, store = store)
        vm.onIntent(SendBoxContract.Intent.MediaBytesSelected(byteArrayOf(1), true))
        vm.onIntent(SendBoxContract.Intent.Submit)
        store.clearSession()
        media.gate!!.complete(Unit)
        assertEquals(0, feed.writes)
        assertTrue(store.posts.value.isEmpty())
    }

    @Test fun home_keeps_confirmed_quote_during_delayed_first_page_and_omits_comments() = runTest {
        val feed = PortFeed().apply { timelineGate = CompletableDeferred() }
        val store = PostInteractionStore(feed, dispatchers)
        val home = HomeViewModel(SavedStateHandle(), feed, store, dispatchers).also { jobs += it.viewModelScope }
        store.publish(portPost("quote"))
        store.publish(portPost("comment").copy(isRoot = false))
        feed.timelineGate!!.complete(Unit)
        assertEquals(listOf("quote", "old"), home.state.value.posts.map { it.id })
        store.removeAuthor("author-quote")
        assertEquals(listOf("old"), home.state.value.posts.map { it.id })
    }

    @Test fun following_change_keeps_content_during_read_then_replaces_old_ranking_with_trending() = runTest {
        val feed = PortFeed()
        val store = PostInteractionStore(feed, dispatchers)
        val home = HomeViewModel(SavedStateHandle(), feed, store, dispatchers).also { jobs += it.viewModelScope }
        feed.timelineGate = CompletableDeferred()
        feed.timelinePage = PagedResult(persistentListOf(portPost("trending")), PageCursor.Offset(20), true, FeedSource.Trending, false)
        store.relationshipsChanged()
        assertEquals(listOf("old"), home.state.value.posts.map { it.id })
        assertTrue(home.state.value.isRefreshing)
        feed.timelineGate!!.complete(Unit)
        assertEquals(listOf("trending"), home.state.value.posts.map { it.id })
        assertTrue(home.state.value.isTrending)
        assertTrue(home.state.value.hasMore)
        assertFalse(home.state.value.isRefreshing)
    }

    @Test fun manual_refresh_wins_over_older_relationship_read() = runTest {
        val oldRead = CompletableDeferred<Unit>()
        var reads = 0
        val feed = object : PortFeed() {
            override suspend fun fetchTimeline(cursor: PageCursor): AppResult<PagedResult<Post>, AppError> {
                val call = ++reads
                if (call == 2) oldRead.await()
                return AppResult.success(PagedResult(persistentListOf(portPost(if (call == 3) "latest" else "old")), null, false))
            }
        }
        val store = PostInteractionStore(feed, dispatchers)
        val home = HomeViewModel(SavedStateHandle(), feed, store, dispatchers).also { jobs += it.viewModelScope }
        store.relationshipsChanged()
        home.onIntent(HomeContract.Intent.Refresh)
        assertEquals(listOf("latest"), home.state.value.posts.map { it.id })
        oldRead.complete(Unit)
        assertEquals(listOf("latest"), home.state.value.posts.map { it.id })
    }

    @Test fun compose_limits_match_each_endpoint() {
        assertEquals(5000, ComposeTarget(ComposeKind.Question).textLimit)
        assertEquals(5000, ComposeTarget(ComposeKind.Comment).textLimit)
        listOf(ComposeKind.Post, ComposeKind.Quote, ComposeKind.Answer).forEach { assertEquals(1000, ComposeTarget(it).textLimit) }
    }
}

internal fun portPost(id: String) = Post(id, "author-$id", "user", "User", null, false,
    Instant.fromEpochMilliseconds(0), PostContent.Text(id), null, null,
    PostEngagement(0, 0, 0, 0, 0), ViewerActions(false, false, false, false), threadId = "thread-$id")

internal open class PortFeed : FeedRepository {
    var writes = 0; var failWrite = false
    var publicationGate: CompletableDeferred<Unit>? = null
    var timelineGate: CompletableDeferred<Unit>? = null
    var timelinePage = PagedResult(persistentListOf(portPost("old")), null, false)
    var attachment: UploadedMedia? = null
    var audience = PostVisibility.Public
    val recordedViews = mutableListOf<List<String>>()
    override suspend fun createPost(content: PostContent, visibility: PostVisibility, attachment: UploadedMedia?, category: me.onvo.domain.feature.feed.PostCategory?): AppResult<Post, AppError> {
        writes++; audience = visibility; this.attachment = attachment; publicationGate?.await()
        return if (failWrite) AppResult.failure(AppError.Network.NoConnection()) else AppResult.success(portPost("created").copy(content = content, visibility = visibility))
    }
    override suspend fun quotePost(messageId: String, content: PostContent, attachment: UploadedMedia?) = createPost(content, PostVisibility.Public, attachment)
    override suspend fun recordViews(ids: List<String>): AppResult<List<PostViewCount>, AppError> {
        recordedViews += ids; return AppResult.success(ids.map { PostViewCount(it, 1) })
    }
    override suspend fun fetchTimeline(cursor: PageCursor): AppResult<PagedResult<Post>, AppError> {
        timelineGate?.await(); return AppResult.success(timelinePage)
    }
    override suspend fun fetchPost(id: String, threadId: String?): AppResult<Post, AppError> = AppResult.success(portPost(id).copy(threadId = threadId ?: "thread-$id"))
    override suspend fun fetchThread(rootId: String, threadId: String?): AppResult<PostThread, AppError> = AppResult.success(PostThread(portPost(rootId)))
    override suspend fun createPost(content: PostContent, anonymous: Boolean) = AppResult.success(portPost("created"))
    override suspend fun fetchCategoryFeed(category: PostCategory, cursor: PageCursor) = emptyPosts()
    override suspend fun fetchUserPosts(userId: String, cursor: PageCursor) = emptyPosts()
    override suspend fun fetchUserReposts(userId: String, cursor: PageCursor) = emptyPosts()
    override suspend fun fetchUserLikes(userId: String, cursor: PageCursor) = emptyPosts()
    override suspend fun fetchBookmarks(cursor: PageCursor) = emptyPosts()
    override suspend fun fetchPostLikers(postId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<me.onvo.domain.feature.profile.User>())
    override suspend fun fetchReposters(messageId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<me.onvo.domain.feature.profile.User>())
    override suspend fun deletePost(id: String) = AppResult.success(Unit)
    override suspend fun undoDelete(id: String) = AppResult.success(Unit)
    override suspend fun like(id: String) = AppResult.success(Unit)
    override suspend fun unlike(id: String) = AppResult.success(Unit)
    override suspend fun repost(id: String) = AppResult.success(Unit)
    override suspend fun unrepost(id: String) = AppResult.success(Unit)
    override suspend fun bookmark(id: String) = AppResult.success(Unit)
    override suspend fun unbookmark(id: String) = AppResult.success(Unit)
    private fun emptyPosts() = AppResult.success(PagedResult.empty<Post>())
}

private class PortMedia : MediaRepository {
    var uploads = 0; var gate: CompletableDeferred<Unit>? = null
    override suspend fun uploadPng(bytes: ByteArray, isDrawing: Boolean, forReply: Boolean): AppResult<UploadedMedia, AppError> {
        uploads++; gate?.await(); return AppResult.success(UploadedMedia(if (isDrawing) "draw" else "image/png", "https://example.test/drawing.png", "upload-1"))
    }
    override suspend fun uploadImage(localPath: String) = AppResult.success("unused")
}

private class PortMessages : MessagingRepository {
    var answers = 0; var answerId: String? = null
    var comments = 0; var failComment = false
    var commentThread: String? = null; var commentParent: String? = null
    var questions = 0; var failQuestion = false
    var questionGate: CompletableDeferred<Unit>? = null
    var questionRecipient: String? = null
    var questionContent: PostContent? = null
    var questionAnonymous = false
    var questionAttachment: UploadedMedia? = null
    override suspend fun sendQuestion(recipient: String, content: PostContent, anonymous: Boolean,
        attachment: UploadedMedia?): EmptyResult<AppError> {
        questions++; questionRecipient = recipient; questionContent = content
        questionAnonymous = anonymous; questionAttachment = attachment
        questionGate?.await()
        return if (failQuestion) AppResult.failure(AppError.Network.NoConnection()) else AppResult.success(Unit)
    }
    override suspend fun answerQuestion(messageId: String, content: PostContent, attachment: UploadedMedia?): AppResult<Post, AppError> {
        answers++; answerId = messageId; return AppResult.success(portPost("answer"))
    }
    override suspend fun createComment(postId: String, parentMessageId: String?, content: PostContent, anonymous: Boolean, attachment: UploadedMedia?): AppResult<Post, AppError> {
        comments++; commentThread = postId; commentParent = parentMessageId
        return if (failComment) AppResult.failure(AppError.Network.NoConnection()) else AppResult.success(portPost("comment").copy(isRoot = false))
    }
    override suspend fun fetchInbox(tab: InboxTab, cursor: PageCursor) = AppResult.success(InboxBucket(tab, persistentListOf(), false))
    override suspend fun fetchConversation(id: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<Message>())
    override suspend fun sendDirectMessage(toUserId: String, content: PostContent, anonymous: Boolean) = AppResult.success(Unit)
    override suspend fun replyToPost(messageId: String, threadId: String?, content: PostContent, anonymous: Boolean): EmptyResult<AppError> = error("Legacy mixed reply path must not be used")
    override suspend fun archive(conversationId: String) = AppResult.success(Unit)
    override suspend fun unarchive(conversationId: String) = AppResult.success(Unit)
    override suspend fun mute(conversationId: String) = AppResult.success(Unit)
    override suspend fun unmute(conversationId: String) = AppResult.success(Unit)
    override suspend fun deleteConversation(conversationId: String) = AppResult.success(Unit)
    override suspend fun fetchInboxRules() = AppResult.success(InboxRules(false, false, false, null))
    override suspend fun updateInboxRules(rules: InboxRules) = AppResult.success(Unit)
}
