package me.onvo.presentation.feature.profile

import me.onvo.domain.repository.FollowState
import me.onvo.domain.repository.FollowerAction
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.domain.feature.feed.ViewerActions
import me.onvo.domain.feature.profile.CurrentUser
import me.onvo.domain.feature.profile.User
import me.onvo.domain.feature.profile.UserPermissions
import me.onvo.domain.feature.profile.UserSettings
import me.onvo.domain.repository.BlockingRepository
import me.onvo.domain.repository.FeedRepository
import me.onvo.domain.repository.SocialLinkInput
import me.onvo.domain.repository.UserRepository

/**
 * Locks the Profile fixes:
 *  - threads source: the Profile "Threads" tab must call FeedRepository.fetchUserPosts(userId),
 *    NEVER fetchTimeline (the Home feed source). [open_loads_user_posts_not_the_home_timeline]
 *  - self vs other resolution. [self_profile_resolves_to_current_user_id]
 *  - the threads-section lifecycle: Loading → Content / Empty / Error(+retry), independent of the
 *    header/user load. [empty_threads_yields_empty_state], [failed_threads_fetch_recovers_on_retry]
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun vm(
        feed: FakeFeedRepository,
        user: FakeUserRepository = FakeUserRepository(currentUserId = "me"),
        blocking: BlockingRepository = FakeBlockingRepository(),
        interactions: PostInteractionStore = PostInteractionStore(feed, TestDispatchers(testDispatcher)),
    ) = ProfileViewModel(user, feed, interactions, TestDispatchers(testDispatcher), blocking)

    @Test
    fun open_loads_user_posts_not_the_home_timeline() = runTest {
        val feed = FakeFeedRepository()
        feed.userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("p1"), post("p2")), null, hasMore = false))
        val sut = vm(feed)

        sut.onIntent(ProfileContract.Intent.Open(userId = "42", username = null))

        assertEquals(listOf("42"), feed.userPostsCalls, "Profile must fetch THIS user's posts via fetchUserPosts(42)")
        assertEquals(0, feed.timelineCalls, "Profile must NOT reuse the Home timeline source")
        assertEquals(
            listOf("p1", "p2"),
            sut.state.value.posts
                .map { it.id },
        )
        assertEquals(ProfileContract.ThreadsState.Content, sut.state.value.threadsState)
        assertFalse(sut.state.value.isSelf, "viewing user 42 while signed in as 'me' is NOT self")
    }

    @Test
    fun self_profile_resolves_to_current_user_id() = runTest {
        val feed = FakeFeedRepository()
        feed.userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("a")), null, hasMore = false))
        val sut = vm(feed, FakeUserRepository(currentUserId = "me"))

        // Drawer "Profile" entry passes no args — self is implied and must resolve to the signed-in id.
        sut.onIntent(ProfileContract.Intent.Open(userId = null, username = null))

        assertEquals(listOf("me"), feed.userPostsCalls)
        assertTrue(sut.state.value.isSelf)
    }

    @Test
    fun empty_threads_yields_empty_state() = runTest {
        val feed = FakeFeedRepository()
        feed.userPostsPages += AppResult.Success(PagedResult(persistentListOf(), null, hasMore = false))
        val sut = vm(feed)

        sut.onIntent(ProfileContract.Intent.Open(userId = "42", username = null))

        assertEquals(ProfileContract.ThreadsState.Empty, sut.state.value.threadsState)
    }

    @Test
    fun failed_threads_fetch_recovers_on_retry() = runTest {
        val feed = FakeFeedRepository()
        feed.userPostsPages += AppResult.Failure(AppError.Network.NoConnection())
        feed.userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("x")), null, hasMore = false))
        val sut = vm(feed)

        sut.onIntent(ProfileContract.Intent.Open(userId = "42", username = null))
        assertEquals(ProfileContract.ThreadsState.Error, sut.state.value.threadsState)

        sut.onIntent(ProfileContract.Intent.RetryThreads)
        assertEquals(ProfileContract.ThreadsState.Content, sut.state.value.threadsState)
        assertEquals(
            listOf("x"),
            sut.state.value.posts
                .map { it.id },
        )
    }

    @Test
    fun confirmed_follow_survives_failed_profile_read_and_refreshes_current_account_counts() = runTest {
        val feed = FakeFeedRepository()
        val user = FakeUserRepository("me").apply {
            userResults += AppResult.Success(User.EMPTY.copy(id = "42", followersCount = "10"))
            userResults += AppResult.Failure(AppError.Network.NoConnection())
        }
        val interactions = PostInteractionStore(feed, TestDispatchers(testDispatcher))
        val sut = vm(feed, user, interactions = interactions)
        sut.onIntent(ProfileContract.Intent.Open("42", null))

        sut.onIntent(ProfileContract.Intent.FollowToggle)

        assertEquals(listOf("42"), user.followCalls)
        assertTrue(sut.state.value.user.isFollowing, "a failed read cannot undo the committed follow")
        assertEquals("11", sut.state.value.user.followersCount)
        assertEquals(1, user.currentUserFetches, "the signed-in account's following count must also refresh")
        assertEquals(1L, interactions.relationshipRevision.value)
        assertFalse(sut.state.value.isActing)
    }

    @Test
    fun confirmed_follow_keeps_abbreviated_count_when_authoritative_refresh_fails() = runTest {
        val feed = FakeFeedRepository()
        val user = FakeUserRepository("me").apply {
            userResults += AppResult.Success(User.EMPTY.copy(id = "42", followersCount = "1.2K"))
            userResults += AppResult.Failure(AppError.Network.NoConnection())
        }
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))

        sut.onIntent(ProfileContract.Intent.FollowToggle)

        assertTrue(sut.state.value.user.isFollowing)
        assertEquals("1.2K", sut.state.value.user.followersCount, "formatted counts cannot safely be incremented as zero")
    }

    @Test
    fun block_then_unblock_clears_relationships_without_refollow_and_emits_each_change() = runTest {
        val feed = FakeFeedRepository().apply {
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("original")), null, false))
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("original")), null, false))
        }
        val user = FakeUserRepository("me").apply {
            userResults += AppResult.Success(User.EMPTY.copy(id = "42", isFollowing = true, isFollowedBy = true))
            userResults += AppResult.Failure(AppError.Network.NoConnection())
            userResults += AppResult.Failure(AppError.Network.NoConnection())
        }
        val blocking = FakeBlockingRepository()
        val interactions = PostInteractionStore(feed, TestDispatchers(testDispatcher))
        val sut = vm(feed, user, blocking, interactions)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        assertEquals(1, sut.state.value.posts.size)

        sut.onIntent(ProfileContract.Intent.BlockClicked)

        assertTrue(sut.state.value.user.isBlocked)
        assertTrue(sut.state.value.user.isMuted)
        assertFalse(sut.state.value.user.isFollowing)
        assertFalse(sut.state.value.user.isFollowedBy)
        assertTrue(sut.state.value.posts.isEmpty())
        assertEquals(listOf("42"), blocking.blockCalls)
        assertEquals(1, feed.userPostsCalls.size, "blocked profile must not refetch its feed")
        assertEquals(1L, interactions.relationshipRevision.value)

        sut.onIntent(ProfileContract.Intent.BlockClicked)

        assertFalse(sut.state.value.user.isBlocked)
        assertFalse(sut.state.value.user.isMuted)
        assertFalse(sut.state.value.user.isFollowing, "unblock never restores either former follow")
        assertFalse(sut.state.value.user.isFollowedBy)
        assertEquals(listOf("42"), blocking.unblockCalls)
        assertTrue(user.followCalls.isEmpty())
        assertTrue(user.unfollowCalls.isEmpty())
        assertEquals(listOf("original"), sut.state.value.posts.map { it.id })
        assertEquals(2L, interactions.relationshipRevision.value)
        assertEquals(2, user.currentUserFetches)
    }

    @Test
    fun own_profile_keeps_originals_and_answers_but_excludes_parentless_and_anonymous_comments() = runTest {
        val answer = post("answer").copy(question = post("question").copy(isRoot = false))
        val privateDrawing = post("drawing").copy(authorId = "me", content = PostContent.Drawing(null, "https://cdn.test/d.png"), visibility = PostVisibility.Private)
        val feed = FakeFeedRepository().apply {
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(
                post("original"), answer, privateDrawing,
                post("orphan-comment").copy(isRoot = false, replyToId = null),
                post("anonymous-comment").copy(isRoot = false, isAnonymous = true),
            ), null, false))
        }
        val sut = vm(feed)

        sut.onIntent(ProfileContract.Intent.Open("me", null))

        assertTrue(sut.state.value.isSelf)
        assertEquals(listOf("original", "answer", "drawing"), sut.state.value.posts.map { it.id })
        assertEquals("question", sut.state.value.posts[1].question?.id)
        assertEquals(PostVisibility.Private, sut.state.value.posts[2].visibility, "owners retain their actual private roots")
    }

    @Test
    fun explicit_self_route_uses_session_identity_and_refreshes_after_current_user_changes() = runTest {
        val feed = FakeFeedRepository()
        val user = FakeUserRepository("me")
        val blocking = FakeBlockingRepository()
        val sut = vm(feed, user, blocking)
        sut.onIntent(ProfileContract.Intent.Open("me", null))
        assertTrue(sut.state.value.isSelf, "explicit own ID is self, not just the no-argument route")

        sut.onIntent(ProfileContract.Intent.FollowToggle)
        sut.onIntent(ProfileContract.Intent.BlockClicked)
        assertTrue(user.followCalls.isEmpty())
        assertTrue(blocking.blockCalls.isEmpty())

        user.userResults += AppResult.Success(User.EMPTY.copy(id = "me", followersCount = "17", followingCount = "8"))
        user.currentUserState.value = currentUser("me").copy(user = User.EMPTY.copy(id = "me", followingCount = "8"))

        assertEquals(2, user.fetchUserCalls.size)
        assertEquals("17", sut.state.value.user.followersCount)
        assertEquals("8", sut.state.value.user.followingCount)
        assertTrue(sut.state.value.isSelf)
    }

    @Test
    fun refresh_keeps_rows_and_indicator_until_header_and_first_page_both_complete() = runTest {
        val feed = FakeFeedRepository().apply {
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("old")), null, false))
        }
        val user = FakeUserRepository("me")
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        val header = DeferredProfileReply<User>()
        val posts = DeferredCollectionReply<Post>()
        user.fetchUserHandler = { _, _ -> header.await() }
        feed.userPostsHandler = { _, _ -> posts.await() }

        sut.onIntent(ProfileContract.Intent.Refresh)
        sut.onIntent(ProfileContract.Intent.Refresh)
        assertEquals(2, user.fetchUserCalls.size)
        assertTrue(sut.state.value.isRefreshing)
        assertEquals(listOf("old"), sut.state.value.posts.map { it.id })
        header.success(User.EMPTY.copy(id = "42", fullName = "Updated"))
        assertTrue(sut.state.value.isRefreshing, "header completion is only half of refresh")
        assertEquals(ProfileContract.ThreadsState.Content, sut.state.value.threadsState)
        assertEquals(listOf("old"), sut.state.value.posts.map { it.id })
        sut.onIntent(ProfileContract.Intent.Refresh)
        sut.onIntent(ProfileContract.Intent.LoadMore)
        assertEquals(2, user.fetchUserCalls.size)
        assertEquals(2, feed.userPostsCalls.size)
        posts.success(post("new"))
        assertFalse(sut.state.value.isRefreshing)
        assertEquals(listOf("new"), sut.state.value.posts.map { it.id })
    }

    @Test
    fun failed_refresh_retains_posts_and_clears_flags_for_both_fetch_stages() = runTest {
        val feed = FakeFeedRepository().apply {
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("old")), null, false))
        }
        val user = FakeUserRepository("me")
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        user.userResults += AppResult.Failure(AppError.Network.NoConnection())
        sut.onIntent(ProfileContract.Intent.Refresh)
        assertFalse(sut.state.value.isRefreshing)
        assertEquals(listOf("old"), sut.state.value.posts.map { it.id })
        assertEquals(ProfileContract.ThreadsState.Content, sut.state.value.threadsState)

        feed.userPostsPages += AppResult.Failure(AppError.Network.NoConnection())
        sut.onIntent(ProfileContract.Intent.Refresh)
        assertFalse(sut.state.value.isRefreshing)
        assertFalse(sut.state.value.isLoadingMore)
        assertEquals(listOf("old"), sut.state.value.posts.map { it.id })
        assertEquals(ProfileContract.ThreadsState.Content, sut.state.value.threadsState)
        assertTrue(sut.state.value.error != null)
    }

    @Test
    fun switching_profile_rejects_a_late_refresh_page_and_mismatched_header() = runTest {
        val feed = FakeFeedRepository().apply {
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("old")), null, false))
        }
        val user = FakeUserRepository("me")
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        val oldPage = DeferredCollectionReply<Post>()
        feed.userPostsHandler = { _, _ -> oldPage.await() }
        sut.onIntent(ProfileContract.Intent.Refresh)
        feed.userPostsHandler = null
        feed.userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("new-profile")), null, false))
        sut.onIntent(ProfileContract.Intent.Open("43", null))
        oldPage.success(post("stale"))
        assertEquals("43", sut.state.value.user.id)
        assertEquals(listOf("new-profile"), sut.state.value.posts.map { it.id })
        assertFalse(sut.state.value.isRefreshing)

        user.userResults += AppResult.Success(User.EMPTY.copy(id = "wrong-user"))
        sut.onIntent(ProfileContract.Intent.Refresh)
        assertEquals("43", sut.state.value.user.id)
        assertEquals(listOf("new-profile"), sut.state.value.posts.map { it.id })
        assertFalse(sut.state.value.isRefreshing)
    }

    @Test
    fun blocked_refresh_clears_posts_and_ends_without_starting_another_page() = runTest {
        val feed = FakeFeedRepository().apply {
            userPostsPages += AppResult.Success(PagedResult(persistentListOf(post("old")), null, false))
        }
        val user = FakeUserRepository("me")
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        user.userResults += AppResult.Success(User.EMPTY.copy(id = "42", isBlocked = true))
        sut.onIntent(ProfileContract.Intent.Refresh)
        assertFalse(sut.state.value.isRefreshing)
        assertTrue(sut.state.value.posts.isEmpty())
        assertEquals(ProfileContract.ThreadsState.Empty, sut.state.value.threadsState)
        assertEquals(1, feed.userPostsCalls.size)
    }

    @Test
    fun refresh_during_initial_load_is_coalesced_and_late_header_cannot_replace_new_profile() = runTest {
        val feed = FakeFeedRepository()
        val user = FakeUserRepository("me")
        val oldHeader = DeferredProfileReply<User>()
        user.fetchUserHandler = { _, _ -> oldHeader.await() }
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        sut.onIntent(ProfileContract.Intent.Refresh)
        assertEquals(1, user.fetchUserCalls.size)
        user.fetchUserHandler = null
        sut.onIntent(ProfileContract.Intent.Open("43", null))
        oldHeader.success(User.EMPTY.copy(id = "42"))
        assertEquals("43", sut.state.value.user.id)
        assertEquals(listOf("43"), feed.userPostsCalls)
        assertFalse(sut.state.value.isRefreshing)
    }

    @Test
    fun pull_during_initial_posts_fetch_does_not_restart_the_profile_request() = runTest {
        val initialPage = DeferredCollectionReply<Post>()
        val feed = FakeFeedRepository().apply { userPostsHandler = { _, _ -> initialPage.await() } }
        val user = FakeUserRepository("me")
        val sut = vm(feed, user)
        sut.onIntent(ProfileContract.Intent.Open("42", null))
        assertFalse(sut.state.value.isLoading)
        assertEquals(ProfileContract.ThreadsState.Loading, sut.state.value.threadsState)
        repeat(3) { sut.onIntent(ProfileContract.Intent.Refresh) }
        assertEquals(1, user.fetchUserCalls.size)
        assertEquals(1, feed.userPostsCalls.size)
        initialPage.success(post("first"))
        assertEquals(listOf("first"), sut.state.value.posts.map { it.id })
        assertFalse(sut.state.value.isRefreshing)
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

private fun post(id: String): Post = Post(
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
    engagement = PostEngagement(0, 0, 0, 0, 0),
    viewerActions = ViewerActions(liked = false, bookmarked = false, reposted = false, muted = false),
)

/** Records which feed source the Profile uses; fails loudly if it ever touches the Home timeline. */
private class FakeFeedRepository : FeedRepository {
    var userPostsHandler: (suspend (String, PageCursor) -> AppResult<PagedResult<Post>, AppError>)? = null
    val userPostsPages = ArrayDeque<AppResult<PagedResult<Post>, AppError>>()
    val userPostsCalls = mutableListOf<String>()
    var timelineCalls = 0

    override suspend fun fetchUserPosts(
        userId: String,
        cursor: PageCursor,
    ): AppResult<PagedResult<Post>, AppError> {
        userPostsCalls += userId
        userPostsHandler?.let { return it(userId, cursor) }
        return userPostsPages.removeFirstOrNull() ?: AppResult.Success(PagedResult.empty())
    }

    override suspend fun fetchTimeline(cursor: PageCursor): AppResult<PagedResult<Post>, AppError> {
        timelineCalls++
        return AppResult.Success(PagedResult.empty())
    }

    override suspend fun like(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun unlike(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun bookmark(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun unbookmark(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun repost(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun unrepost(id: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun fetchUserReposts(
        userId: String,
        cursor: PageCursor,
    ) = fetchUserPosts(userId, cursor)

    override suspend fun fetchUserLikes(
        userId: String,
        cursor: PageCursor,
    ) = fetchUserPosts(userId, cursor)

    override suspend fun fetchCategoryFeed(
        category: PostCategory,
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

/** Minimal UserRepository fake: a signed-in [currentUserId] + a fetchUser that echoes the requested id. */
private class FakeUserRepository(
    private val currentUserId: String,
) : UserRepository {
    var fetchUserHandler: (suspend (String?, String?) -> AppResult<User, AppError>)? = null
    val currentUserState = MutableStateFlow<CurrentUser?>(currentUser(currentUserId))
    override val currentUser: Flow<CurrentUser?> = currentUserState
    val userResults = ArrayDeque<AppResult<User, AppError>>()
    val fetchUserCalls = mutableListOf<Pair<String?, String?>>()
    val followCalls = mutableListOf<String>()
    val unfollowCalls = mutableListOf<String>()
    var currentUserFetches = 0

    override suspend fun fetchUser(
        id: String?,
        username: String?,
    ): AppResult<User, AppError> {
        fetchUserCalls += id to username
        fetchUserHandler?.let { return it(id, username) }
        return userResults.removeFirstOrNull() ?: AppResult.Success(User.EMPTY.copy(id = id ?: currentUserId))
    }

    override suspend fun fetchCurrentUser(): AppResult<CurrentUser, AppError> {
        currentUserFetches++
        return AppResult.Success(currentUserState.value ?: currentUser(currentUserId))
    }

    override suspend fun fetchFollowRequests(cursor: PageCursor) = error("Unexpected follow requests")
    override suspend fun manageFollower(userId: String, action: FollowerAction) = error("Unexpected review")

    override suspend fun follow(userId: String): AppResult<FollowState, AppError> {
        followCalls += userId
        return AppResult.Success(FollowState(true))
    }

    override suspend fun unfollow(userId: String): AppResult<FollowState, AppError> {
        unfollowCalls += userId
        return AppResult.Success(FollowState(false))
    }

    override suspend fun fetchFollowers(
        userId: String,
        cursor: PageCursor,
    ) = AppResult.Success(PagedResult.empty<User>())

    override suspend fun fetchFollowing(
        userId: String,
        cursor: PageCursor,
    ) = AppResult.Success(PagedResult.empty<User>())

    override suspend fun updateProfile(
        fullName: String?,
        nickname: String?,
        bio: String?,
        socialLinks: List<SocialLinkInput>?,
        avatarUrl: String?,
    ): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun checkUsernameAvailable(username: String) = AppResult.Success(true)

    override suspend fun updateUsername(username: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun updateEmail(email: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun updatePhone(phone: String): EmptyResult<AppError> = AppResult.Success(Unit)

    override suspend fun uploadProfilePhoto(localPath: String) = AppResult.Success("")

    override suspend fun requestAccountControlNotify(): EmptyResult<AppError> = AppResult.Success(Unit)
}

/** Models a callback response which can arrive even after its request was cancelled. */
private class DeferredProfileReply<T> {
    private var continuation: Continuation<AppResult<T, AppError>>? = null
    suspend fun await(): AppResult<T, AppError> = suspendCoroutine { continuation = it }
    fun success(value: T) {
        val waiting = checkNotNull(continuation)
        continuation = null
        waiting.resume(AppResult.Success(value))
    }
}

private class FakeBlockingRepository : BlockingRepository {
    val blockCalls = mutableListOf<String>()
    val unblockCalls = mutableListOf<String>()
    override suspend fun fetchBlocked(): AppResult<ImmutableList<User>, AppError> = AppResult.Success(persistentListOf())

    override suspend fun block(userId: String): EmptyResult<AppError> {
        blockCalls += userId
        return AppResult.Success(Unit)
    }

    override suspend fun unblock(userId: String): EmptyResult<AppError> {
        unblockCalls += userId
        return AppResult.Success(Unit)
    }
}

internal fun currentUser(id: String): CurrentUser = CurrentUser(
    user = User.EMPTY.copy(id = id),
    email = "",
    phone = null,
    permissions = UserPermissions(canPostStory = false, canSendAnonymousReply = false, canExtendMedia = false, isPlusSubscriber = false),
    settings =
        UserSettings(
            onlyRegisteredCanMessage = false,
            onlyVerifiedCanMessage = false,
            filterProfanity = false,
            countryFilter = null,
            hideStoryViews = false,
            notifyOnNewQuestion = true,
            notifyOnFollower = true,
            notifyOnReply = true,
            notifyOnRecommendation = true,
            notifyOnStoryLike = true,
            notifyOnStoryView = true,
        ),
)
