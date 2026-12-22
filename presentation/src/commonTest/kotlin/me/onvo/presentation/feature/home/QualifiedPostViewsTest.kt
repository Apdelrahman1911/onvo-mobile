package me.onvo.presentation.feature.home

import kotlin.test.*
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.feed.*
import me.onvo.domain.feature.media.UploadedMedia
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.FeedRepository

private fun qualifiedTestPost(id: String) =
    Post(
        id = id,
        authorId = "author-$id",
        authorUsername = "user",
        authorFullname = "User",
        authorAvatarUrl = null,
        authorIsVerified = false,
        createdAt = Instant.fromEpochMilliseconds(0),
        content = PostContent.Text(id),
        replyToId = null,
        originalPostId = null,
        engagement = PostEngagement(0, 0, 0, 0, 0),
        viewerActions = ViewerActions(false, false, false, false),
        threadId = "thread-$id",
    )

private class RecordingViewsFeed : FeedRepository {
    val recordedViews = mutableListOf<List<String>>()

    override suspend fun recordViews(ids: List<String>): AppResult<List<PostViewCount>, AppError> {
        recordedViews += ids
        return AppResult.success(ids.map { PostViewCount(it, 1) })
    }

    override suspend fun fetchTimeline(cursor: PageCursor) = AppResult.success(PagedResult.empty<Post>())
    override suspend fun fetchPost(id: String, threadId: String?) = AppResult.success(qualifiedTestPost(id))
    override suspend fun fetchThread(rootId: String, threadId: String?) = AppResult.success(PostThread(qualifiedTestPost(rootId)))
    override suspend fun createPost(content: PostContent, anonymous: Boolean) = AppResult.success(qualifiedTestPost("created"))
    override suspend fun createPost(
        content: PostContent,
        visibility: PostVisibility,
        attachment: UploadedMedia?,
        category: PostCategory?,
    ) = AppResult.success(qualifiedTestPost("created"))
    override suspend fun quotePost(messageId: String, content: PostContent, attachment: UploadedMedia?) =
        AppResult.success(qualifiedTestPost("created"))
    override suspend fun fetchCategoryFeed(category: PostCategory, cursor: PageCursor) = AppResult.success(PagedResult.empty<Post>())
    override suspend fun fetchUserPosts(userId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<Post>())
    override suspend fun fetchUserReposts(userId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<Post>())
    override suspend fun fetchUserLikes(userId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<Post>())
    override suspend fun fetchBookmarks(cursor: PageCursor) = AppResult.success(PagedResult.empty<Post>())
    override suspend fun fetchPostLikers(postId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<User>())
    override suspend fun fetchReposters(messageId: String, cursor: PageCursor) = AppResult.success(PagedResult.empty<User>())
    override suspend fun deletePost(id: String) = AppResult.success(Unit)
    override suspend fun undoDelete(id: String) = AppResult.success(Unit)
    override suspend fun like(id: String) = AppResult.success(Unit)
    override suspend fun unlike(id: String) = AppResult.success(Unit)
    override suspend fun repost(id: String) = AppResult.success(Unit)
    override suspend fun unrepost(id: String) = AppResult.success(Unit)
    override suspend fun bookmark(id: String) = AppResult.success(Unit)
    override suspend fun unbookmark(id: String) = AppResult.success(Unit)
}

@OptIn(ExperimentalCoroutinesApi::class)
class QualifiedPostViewsTest {
    private fun dispatchers(dispatcher: CoroutineDispatcher) = object : DispatcherProvider {
        override val main = dispatcher; override val io = dispatcher
        override val default = dispatcher; override val unconfined = dispatcher
    }

    @Test fun fast_scroll_cancels_unearned_views() = runTest {
        val feed = RecordingViewsFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(qualifiedTestPost("one")))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("one")); runCurrent()
        advanceTimeBy(900); tracker.visible(emptySet())
        advanceTimeBy(500); runCurrent()
        assertTrue(feed.recordedViews.isEmpty())
        tracker.clear()
    }

    @Test fun qualified_posts_batch_once_and_survive_leaving_after_earning() = runTest {
        val feed = RecordingViewsFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(qualifiedTestPost("one"), qualifiedTestPost("two")))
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
        val feed = RecordingViewsFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(qualifiedTestPost("private").copy(visibility = PostVisibility.Private), qualifiedTestPost("comment").copy(isRoot = false)))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("private", "comment", "missing")); runCurrent()
        advanceTimeBy(2000); runCurrent()
        assertTrue(feed.recordedViews.isEmpty())
        tracker.clear()
    }

    @Test fun logout_during_qualification_does_not_write_under_new_session() = runTest {
        val feed = RecordingViewsFeed()
        val store = PostInteractionStore(feed, dispatchers(StandardTestDispatcher(testScheduler)))
        store.seed(listOf(qualifiedTestPost("one")))
        val tracker = QualifiedPostViews(backgroundScope, feed, store)
        tracker.visible(setOf("one")); runCurrent()
        advanceTimeBy(600); store.clearSession()
        advanceTimeBy(1000); runCurrent()
        assertTrue(feed.recordedViews.isEmpty())
        tracker.clear()
    }
}
