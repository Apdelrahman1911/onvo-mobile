package me.onvo.presentation.feature.generic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.AppResult
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.core.ui.UiText
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostCategory
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.messaging.Conversation
import me.onvo.domain.feature.messaging.InboxTab
import me.onvo.domain.feature.profile.User
import me.onvo.domain.feature.stories.Story
import me.onvo.domain.feature.stories.StoryFeed
import me.onvo.domain.feature.stories.StoryGroup
import me.onvo.domain.repository.FeedRepository
import me.onvo.domain.repository.MessagingRepository
import me.onvo.domain.repository.ReportTarget
import me.onvo.domain.repository.ReportingRepository
import me.onvo.domain.repository.StoriesRepository
import me.onvo.domain.repository.UserRepository

// ─── Discovery ────────────────────────────────────────────────────────────────

interface DiscoveryContract {
    data class State(
        val activeTab: PostCategory = PostCategory.Technology,
        val loadFailed: Boolean = false,
        val posts: ImmutableList<Post> = persistentListOf(),
        val isLoading: Boolean = false,
        /** RN parity (`PostsFetch` RefreshControl): true while a pull-to-refresh is in flight. */
        val isRefreshing: Boolean = false,
        /** True while a LoadMore page is in flight (bottom append spinner). */
        val isLoadingMore: Boolean = false,
        /** Whether another page may exist (stops cleanly when the backend doesn't paginate). */
        val hasMore: Boolean = false,
    )

    sealed interface Intent {
        data class TabChanged(
            val tab: PostCategory,
        ) : Intent

        /** Paginate the active category feed (near end of list). */
        data object LoadMore : Intent

        /** RN parity (`PostsFetch` RefreshControl): reload the active category. */
        data object Refresh : Intent

        data class PostClicked(
            val postId: String,
        ) : Intent

        data class LikeToggled(
            val postId: String,
        ) : Intent

        data class BookmarkToggled(
            val postId: String,
        ) : Intent

        data class RepostToggled(
            val postId: String,
        ) : Intent
    }

    sealed interface Effect {
        data class NavigateToPost(
            val postId: String,
        ) : Effect
    }
}

class DiscoveryViewModel(
    private val feedRepository: FeedRepository,
    private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(DiscoveryContract.State())
    val state: StateFlow<DiscoveryContract.State> = _state.asStateFlow()
    private val _effect = Channel<DiscoveryContract.Effect>(Channel.BUFFERED)
    val effect: Flow<DiscoveryContract.Effect> = _effect.receiveAsFlow()

    // Pagination cursor for the active category (advances on LoadMore).
    private var lastCursor: PageCursor = PageCursor.FirstPage
    private var isPaging = false
    private var requestVersion = 0
    private var categoryJob: Job? = null

    init {
        loadTab(PostCategory.Technology)
        observeInteractions()
    }

    fun onIntent(intent: DiscoveryContract.Intent) = when (intent) {
        is DiscoveryContract.Intent.TabChanged -> {
            if (intent.tab != _state.value.activeTab) {
                _state.update { it.copy(activeTab = intent.tab, posts = persistentListOf(), hasMore = false) }
                loadTab(intent.tab)
            } else Unit
        }
        DiscoveryContract.Intent.LoadMore -> loadMore()
        DiscoveryContract.Intent.Refresh -> loadTab(_state.value.activeTab, refreshing = true)
        is DiscoveryContract.Intent.PostClicked ->
            viewModelScope.launch {
                _effect.send(DiscoveryContract.Effect.NavigateToPost(intent.postId))
            }
        is DiscoveryContract.Intent.LikeToggled -> toggleLike(intent.postId)
        is DiscoveryContract.Intent.BookmarkToggled -> toggleBookmark(intent.postId)
        is DiscoveryContract.Intent.RepostToggled -> toggleRepost(intent.postId)
    }

    // Keep discovery cards in sync with engagement made elsewhere (the shared store).
    private fun observeInteractions() {
        viewModelScope.launch {
            interactions.posts.collect { cache ->
                if (cache.isEmpty()) return@collect
                // Emit only when the overlay changes something (see ProfileViewModel for the rationale).
                _state.update { s ->
                    if (s.posts.none { cache.containsKey(it.id) }) return@update s
                    val overlaid = s.posts.map { cache[it.id] ?: it }
                    if (overlaid == s.posts) s else s.copy(posts = overlaid.toPersistentList())
                }
            }
        }
    }

    // Engagement toggles delegate to the shared store (optimistic flip + rollback live there).
    private fun toggleLike(postId: String) {
        viewModelScope.launch { interactions.toggleLike(postId) }
    }

    private fun toggleBookmark(postId: String) {
        viewModelScope.launch { interactions.toggleBookmark(postId) }
    }

    private fun toggleRepost(postId: String) {
        viewModelScope.launch { interactions.toggleRepost(postId) }
    }

    private fun loadTab(category: PostCategory, refreshing: Boolean = false) {
        val request = ++requestVersion
        val session = interactions.sessionVersion
        categoryJob?.cancel()
        isPaging = false
        _state.update { it.copy(isRefreshing = refreshing, isLoading = !refreshing, isLoadingMore = false, loadFailed = false) }
        categoryJob = viewModelScope.launch {
            val result = withContext(dispatchers.io) { feedRepository.fetchCategoryFeed(category, PageCursor.FirstPage) }
            if (request != requestVersion || session != interactions.sessionVersion) return@launch
            when (result) {
                is AppResult.Success -> {
                    val page = result.value
                    lastCursor = page.nextCursor ?: PageCursor.FirstPage
                    val items = page.items.filter { it.isRoot }.distinctBy { it.id }
                    interactions.seed(items, session)
                    _state.update { it.copy(posts = items.toPersistentList(), isLoading = false, isRefreshing = false,
                        hasMore = page.hasMore && page.nextCursor != null) }
                }
                is AppResult.Failure -> _state.update { it.copy(isLoading = false, isRefreshing = false, loadFailed = true) }
            }
        }
    }

    private fun loadMore() {
        val snapshot = _state.value
        if (isPaging || !snapshot.hasMore || snapshot.isLoading || snapshot.isRefreshing) return
        val request = requestVersion
        val session = interactions.sessionVersion
        val cursor = lastCursor
        isPaging = true
        _state.update { it.copy(isLoadingMore = true) }
        categoryJob = viewModelScope.launch {
            val result = withContext(dispatchers.io) { feedRepository.fetchCategoryFeed(snapshot.activeTab, cursor) }
            if (request != requestVersion || session != interactions.sessionVersion) return@launch
            if (result is AppResult.Success) {
                val page = result.value
                val items = page.items.filter { it.isRoot }
                interactions.seed(items, session)
                lastCursor = page.nextCursor ?: lastCursor
                _state.update {
                    val merged = (it.posts + items).distinctBy { p -> p.id }.toPersistentList()
                    it.copy(posts = merged, hasMore = page.hasMore && page.nextCursor != cursor && merged.size > it.posts.size)
                }
            }
            _state.update { it.copy(isLoadingMore = false) }
            isPaging = false
        }
    }

}

// ─── Messages ─────────────────────────────────────────────────────────────────

interface MessagesContract {
    data class State(
        val activeTab: InboxTab = InboxTab.Inbox,
        val conversations: ImmutableList<Conversation> = persistentListOf(),
        val isLoading: Boolean = false,
        /** RN parity (`MessagesBody` RefreshControl): true while a pull-to-refresh is in flight. */
        val isRefreshing: Boolean = false,
        /** True while a LoadMore page is in flight (bottom append spinner). */
        val isLoadingMore: Boolean = false,
        /** Whether another page may exist for the active tab (offset pagination). */
        val hasMore: Boolean = false,
        /** Set when the inbox fetch fails so the UI can show an error + retry instead of the empty state. */
        val errorMessage: UiText? = null,
        /** RN parity: drives `InboxPromo` variant selection. */
        val isPlus: Boolean = false,
        /** Retry must repeat the failed operation, not request a different page. */
        val errorIsLoadMore: Boolean = false,
        /** RN parity: `userData.rules?.length` controls Active vs Setup variant. */
        val rulesCount: Int = 0,
    )

    sealed interface Intent {
        data class TabChanged(
            val tab: InboxTab,
        ) : Intent

        /** Retry the inbox fetch for the active tab after a failure. */
        data object Retry : Intent

        /** View-driven receipts; the screen emits only sufficiently visible inbound rows. */
        data class MessagesVisible(val ids: Set<String>) : Intent

        /** RN parity (`MessagesBody` RefreshControl): reload the active inbox tab. */
        data object Refresh : Intent

        /** Paginate the active inbox tab (near end of list). */
        data object LoadMore : Intent

        data class ConversationClicked(
            val conversationId: String,
            val userId: String,
        ) : Intent

        /** Tap on the sender name/avatar → open their profile (RN `MessageItem` `handleProfilePress`). */
        data class ProfileClicked(
            val userId: String,
        ) : Intent
    }

    sealed interface Effect {
        data class NavigateToConversation(
            val userId: String,
        ) : Effect

        data class NavigateToProfile(
            val userId: String,
        ) : Effect
    }
}

class MessagesViewModel(
    private val repository: MessagingRepository,
    private val settings: me.onvo.domain.repository.SettingsRepository,
    private val userRepository: UserRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(MessagesContract.State())
    val state: StateFlow<MessagesContract.State> = _state.asStateFlow()
    private val _effect = Channel<MessagesContract.Effect>(Channel.BUFFERED)
    val effect: Flow<MessagesContract.Effect> = _effect.receiveAsFlow()

    private var isPagingInbox = false
    private var inboxVersion = 0
    private val seenAttempted = mutableSetOf<String>()
    private val seenInFlight = mutableSetOf<String>()

    // Keyset cursor for the next (older) inbox page — production `/v2/posts/dm` pages by `ls` (date),
    // not offset. The repo hands it back per page; reset on tab change. Null until the first page loads.
    private var inboxCursor: PageCursor? = null

    init {
        load(InboxTab.Inbox)
        observePremium()
        loadRulesCount()
        viewModelScope.launch {
            var first = true
            var identity: String? = null
            userRepository.currentUser.collect { current ->
                val next = current?.user?.id
                if (!first && next != identity) {
                    inboxVersion++; inboxCursor = null; isPagingInbox = false
                    seenAttempted.clear(); seenInFlight.clear()
                    _state.value = MessagesContract.State()
                    if (next != null) load(InboxTab.Inbox)
                }
                first = false; identity = next
            }
        }
    }

    fun onIntent(intent: MessagesContract.Intent) {
        when (intent) {
        is MessagesContract.Intent.TabChanged -> {
            if (intent.tab != _state.value.activeTab) {
                inboxCursor = null
                _state.update { it.copy(activeTab = intent.tab, conversations = persistentListOf(), hasMore = false) }
                load(intent.tab)
            }
        }
        MessagesContract.Intent.Retry -> {
            val current = _state.value
            if (!current.isLoading && !current.isRefreshing && !current.isLoadingMore) {
                if (current.errorIsLoadMore) loadMore()
                else load(current.activeTab, refreshing = current.conversations.isNotEmpty())
            }
        }
        MessagesContract.Intent.Refresh -> {
            if (!_state.value.isLoading && !_state.value.isRefreshing) load(_state.value.activeTab, refreshing = true)
        }
        MessagesContract.Intent.LoadMore -> loadMore()
        is MessagesContract.Intent.MessagesVisible -> markVisibleSeen(intent.ids)
        is MessagesContract.Intent.ConversationClicked ->
            viewModelScope.launch {
                _effect.send(MessagesContract.Effect.NavigateToConversation(intent.userId))
            }
        is MessagesContract.Intent.ProfileClicked ->
            viewModelScope.launch {
                _effect.send(MessagesContract.Effect.NavigateToProfile(intent.userId))
            }
    }
    }

    private fun load(tab: InboxTab, refreshing: Boolean = false) {
        val request = ++inboxVersion
        seenAttempted.clear(); seenInFlight.clear()
        isPagingInbox = false
        _state.update { it.copy(isLoading = !refreshing, isRefreshing = refreshing, isLoadingMore = false, errorMessage = null, errorIsLoadMore = false) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { repository.fetchInbox(tab, PageCursor.FirstPage) }
            if (request != inboxVersion) return@launch
            when (result) {
                is AppResult.Success -> {
                    val bucket = result.value
                    inboxCursor = bucket.nextCursor
                    _state.update { it.copy(isLoading = false, isRefreshing = false,
                        conversations = bucket.conversations.distinctBy { c -> c.id }.toPersistentList(),
                        hasMore = bucket.hasMore && bucket.nextCursor != null, errorMessage = null) }
                }
                is AppResult.Failure -> _state.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = UiText.Resource("error_generic")) }
            }
        }
    }

    private fun loadMore() {
        val snapshot = _state.value
        if (isPagingInbox || !snapshot.hasMore || snapshot.isLoading || snapshot.isRefreshing) return
        val cursor = inboxCursor ?: return
        val request = inboxVersion
        isPagingInbox = true
        _state.update { it.copy(isLoadingMore = true, errorMessage = null, errorIsLoadMore = false) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { repository.fetchInbox(snapshot.activeTab, cursor) }
            if (request != inboxVersion) return@launch
            when (result) {
                is AppResult.Success -> {
                    val bucket = result.value
                    inboxCursor = bucket.nextCursor
                    _state.update {
                        val rows = (it.conversations + bucket.conversations).distinctBy { c -> c.id }.toPersistentList()
                        it.copy(conversations = rows, hasMore = bucket.hasMore && bucket.nextCursor != null && bucket.nextCursor != cursor && rows.size > it.conversations.size)
                    }
                }
                is AppResult.Failure -> _state.update { it.copy(errorMessage = UiText.Resource("error_generic"), errorIsLoadMore = true) }
            }
            _state.update { it.copy(isLoadingMore = false) }; isPagingInbox = false
        }
    }

    private fun markVisibleSeen(visible: Set<String>) {
        seenAttempted.retainAll(visible)
        val snapshot = _state.value
        if (snapshot.activeTab == InboxTab.Sent || snapshot.isLoading || snapshot.isRefreshing) return
        val ids = snapshot.conversations.filter {
            it.id in visible && it.unreadCount > 0 && it.lastMessage?.isFromMe != true &&
                it.id !in seenAttempted && it.id !in seenInFlight
        }.map { it.id }.take(200)
        if (ids.isEmpty()) return
        val request = inboxVersion
        seenAttempted.addAll(ids); seenInFlight.addAll(ids)
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { repository.markSeen(ids) }
            if (request != inboxVersion) return@launch
            seenInFlight.removeAll(ids.toSet())
            if (result is AppResult.Success) {
                _state.update { current -> current.copy(conversations = current.conversations.map {
                    if (it.id in ids) it.copy(unreadCount = 0) else it
                }.toPersistentList()) }
            }
            // On failure the rows stay unread; re-entering the viewport or refreshing retries.
        }
    }

    // Inbox controls are gated by the signed-in account on the API.
    private fun observePremium() {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                _state.update { it.copy(isPlus = user?.permissions?.isPlusSubscriber == true) }
            }
        }
    }

    /** RN parity: `userData?.rules?.length` from /v2/settings/info. */
    private fun loadRulesCount() {
        viewModelScope.launch {
            withContext(dispatchers.io) { settings.fetchInboxPrefs() }
                .onSuccess { prefs ->
                    // Count enabled rules. RN counts `userData.rules` array length but
                    // the equivalent here is the number of inbox toggles flipped on.
                    val count =
                        listOf(
                            prefs.allowOnlyFollowing,
                            prefs.stopDrawing,
                            prefs.stopMusic,
                            prefs.stopMovie,
                            prefs.stopAll,
                        ).count { it }
                    _state.update { it.copy(rulesCount = count) }
                }
        }
    }
}

// ─── Stories Viewer ───────────────────────────────────────────────────────────

interface StoriesContract {
    /**
     * `currentUserId` is the signed-in user's id, resolved at refresh time from
     * [UserRepository.currentUser]. The viewer Composable compares it to the
     * group authorId to branch between the other-user footer (heart + reply)
     * and the self footer (views + delete) — matches RN `MyStory` vs `Stories`
     * route split in `StoriesButtons.jsx:103`.
     */
    data class State(
        val feed: StoryFeed = StoryFeed(),
        val isLoading: Boolean = false,
        /** True while a LoadMore page is in flight (horizontal strip / in-viewer trailing spinner). */
        val isLoadingMore: Boolean = false,
        /** Whether another page of story rings may exist (offset pagination, RN `stories.js`). */
        val hasMore: Boolean = false,
        val currentUserId: String? = null,
    )

    sealed interface Intent {
        data object Refresh : Intent

        /** Paginate the stories feed (near end of the horizontal strip / last author in the viewer). */
        data object LoadMore : Intent

        data class StoryViewed(
            val storyId: String,
        ) : Intent

        data class StoryLiked(
            val storyId: String,
            val liked: Boolean,
        ) : Intent

        /** RN parity: `UserStoryFooter.jsx:94-99#deleteStory`. */
        data class StoryDeleted(
            val storyId: String,
        ) : Intent

        /**
         * RN parity (`screens/stories/AddStory.jsx:65` `setSelf(image)`): after the user posts a
         * story, optimistically promote it to their own ring in the home strip — and make it
         * viewable — without waiting for a feed refetch. [story] is the value returned by
         * [StoriesRepository.createStory].
         */
        data class StoryCreated(
            val story: Story,
        ) : Intent
    }

    sealed interface Effect {
        data class Error(
            val message: UiText,
        ) : Effect

        /** Emitted after the user successfully deletes their own story. */
        data object StoryDeleted : Effect
    }
}

class StoriesViewModel(
    private val repository: StoriesRepository,
    private val userRepository: UserRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(StoriesContract.State())
    val state: StateFlow<StoriesContract.State> = _state.asStateFlow()
    private val _effect = Channel<StoriesContract.Effect>(Channel.BUFFERED)
    val effect: Flow<StoriesContract.Effect> = _effect.receiveAsFlow()

    private var isPagingStories = false

    // Cumulative RAW story count fetched so far = the next offset (RN passes `stories.length`). Tracked
    // separately from the rendered (deduped-by-author) list so the offset keeps advancing even when a
    // page only repeats already-shown authors (the backend uses random ordering for offset>0).
    private var storiesOffset = 0

    init {
        refresh()
    }

    fun onIntent(intent: StoriesContract.Intent) = when (intent) {
        StoriesContract.Intent.Refresh -> refresh()
        StoriesContract.Intent.LoadMore -> loadMore()
        is StoriesContract.Intent.StoryViewed -> {
            // Optimistically dim the ring immediately — RN's markStoryAsViewed is a local
            // `is_viewed=true` update. Home + the viewer share this VM (Activity-scoped), so the
            // home ring updates too. The server call records the view for the author's count.
            _state.update { it.copy(feed = it.feed.withStoryViewed(intent.storyId)) }
            viewModelScope.launch {
                withContext(dispatchers.io) { repository.markViewed(intent.storyId) }
            }
        }
        is StoriesContract.Intent.StoryLiked ->
            viewModelScope.launch {
                withContext(dispatchers.io) {
                    if (intent.liked) repository.like(intent.storyId) else repository.unlike(intent.storyId)
                }.onFailure { _effect.trySend(StoriesContract.Effect.Error(UiText.Resource("error_generic"))) }
                Unit
            }
        is StoriesContract.Intent.StoryDeleted ->
            viewModelScope.launch {
                withContext(dispatchers.io) { repository.delete(intent.storyId) }
                    .onSuccess {
                        // RN parity (`UserStoryFooter#deleteCallback` → setSelf(null)): drop the deleted
                        // story from the shared feed so the home strip's self-ring vanishes and the
                        // "Add story" tile returns immediately — no app restart needed.
                        _state.update { s -> s.copy(feed = s.feed.removeStory(intent.storyId)) }
                        _effect.trySend(StoriesContract.Effect.StoryDeleted)
                    }.onFailure { _effect.trySend(StoriesContract.Effect.Error(UiText.Resource("error_generic"))) }
                Unit
            }
        is StoriesContract.Intent.StoryCreated -> setOwnStory(intent.story)
    }

    /**
     * Optimistically promote a freshly-posted story to the viewer's own ring (RN
     * `AddStory.jsx#handleUpload` → `setSelf(image)`). The upload response can omit the user block,
     * so author id/username/avatar are backfilled from [UserRepository.currentUser] exactly as RN's
     * `StoriesButtons#AddButton` enriches `self` from `userData`. This app has one active story per
     * user (the backend `self` is a single object), so it replaces any prior own story. The home
     * strip and the viewer share this (Activity-scoped) VM, so both reflect it immediately; a later
     * [refresh] reconciles with server truth (view counts, etc.).
     */
    private fun setOwnStory(story: Story) {
        viewModelScope.launch {
            val me = currentUserOrFetch()
            val enriched = story.enrichSelf(me)
            _state.update { s ->
                s.copy(
                    feed = s.feed.copy(ownStories = persistentListOf(enriched)),
                    currentUserId = s.currentUserId ?: enriched.authorId.takeIf { it.isNotBlank() },
                )
            }
        }
    }

    /** The signed-in user, fetching `/status` once if not yet cached (the self story is enriched from it). */
    private suspend fun currentUserOrFetch(): User? = withContext(dispatchers.io) {
        userRepository.currentUser.firstOrNull()?.user
            ?: run {
                userRepository.fetchCurrentUser()
                userRepository.currentUser.firstOrNull()?.user
            }
    }

    // The backend `self` story carries NO user block (stories/index.js#mstory), so its name/avatar are
    // blank — enrich them from the signed-in user (RN's StoriesButtons enriches `self` from userData),
    // otherwise the own-story header shows "User" with no picture.
    private fun Story.enrichSelf(me: User?) = copy(
        authorId = authorId.takeIf { it.isNotBlank() && it != "0" } ?: me?.id.orEmpty(),
        authorUsername = authorUsername.ifBlank { me?.username.orEmpty() },
        authorFullname = authorFullname.ifBlank { me?.fullName.orEmpty() },
        authorAvatarUrl = authorAvatarUrl ?: me?.avatarUrl,
    )

    private fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val me = currentUserOrFetch()
            val currentUserId = me?.id?.takeIf { it.isNotBlank() }
            withContext(dispatchers.io) { repository.fetchStoriesFeed(PageCursor.FirstPage) }
                .onSuccess { feed ->
                    // Enrich the own story (the backend `self` has no user block) with the signed-in
                    // user so the own-story header shows the real name/avatar instead of "User".
                    val enriched =
                        feed.copy(ownStories = feed.ownStories.map { it.enrichSelf(me) }.toPersistentList())
                    storiesOffset = enriched.followedStories.sumOf { it.stories.size }
                    _state.update { s ->
                        s.copy(isLoading = false, feed = enriched, hasMore = enriched.hasMore, currentUserId = currentUserId)
                    }
                }.onFailure { _state.update { it.copy(isLoading = false, currentUserId = currentUserId) } }
        }
    }

    /**
     * Load the next page of story rings (RN parity: home strip + in-viewer near-end). The offset is the
     * cumulative RAW story count (RN passes `stories.length`) and ADVANCES by each page's raw size — even
     * if the page only repeats already-shown authors — so pagination keeps progressing against the
     * backend's random offset>0 ordering. Merges by author so a repeated author doesn't create a duplicate
     * ring (a duplicate authorId key would crash the LazyRow). Stops on the backend's `load=="done"`
     * (StoryFeed.hasMore) or an empty page.
     */
    private fun loadMore() {
        val snapshot = _state.value
        if (isPagingStories || !snapshot.hasMore || snapshot.isLoading) return
        isPagingStories = true
        _state.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            withContext(dispatchers.io) { repository.fetchStoriesFeed(PageCursor.Offset(offset = storiesOffset)) }
                .onSuccess { more ->
                    val raw = more.followedStories.sumOf { it.stories.size }
                    storiesOffset += raw
                    _state.update {
                        val merged = it.feed.mergeMore(more)
                        // Stop on the server end-signal or an empty page (raw==0) — NOT on "no new author"
                        // (the offset still advanced, so the next page is different).
                        it.copy(feed = merged, hasMore = more.hasMore && raw > 0)
                    }
                }
            _state.update { it.copy(isLoadingMore = false) }
            isPagingStories = false
        }
    }
}

/**
 * Merge a freshly-paged [StoryFeed] into this one for load-more: append new author rings, and for an
 * author already present append their new stories (deduped by story id). Insertion order preserved.
 * `ownStories` is kept from the original; `hasMore` follows the new page.
 */
private fun StoryFeed.mergeMore(next: StoryFeed): StoryFeed {
    val byAuthor = followedStories.associateBy { it.authorId }.toMutableMap()
    val order = followedStories.map { it.authorId }.toMutableList()
    next.followedStories.forEach { g ->
        val existing = byAuthor[g.authorId]
        if (existing == null) {
            byAuthor[g.authorId] = g
            order += g.authorId
        } else {
            val mergedStories = (existing.stories + g.stories).distinctBy { it.id }.toPersistentList()
            byAuthor[g.authorId] = existing.copy(stories = mergedStories, hasUnviewed = mergedStories.any { !it.viewerHasViewed })
        }
    }
    return copy(followedStories = order.mapNotNull { byAuthor[it] }.toPersistentList(), hasMore = next.hasMore)
}

/**
 * Remove a story (by id) from the feed after a successful delete — clears it from [ownStories] (RN's
 * setSelf(null)) and from any followed author group, dropping a group that becomes empty so its ring
 * disappears from the strip immediately.
 */
private fun StoryFeed.removeStory(storyId: String): StoryFeed {
    val own = ownStories.filterNot { it.id == storyId }.toPersistentList()
    val followed =
        followedStories
            .mapNotNull { g ->
                val remaining = g.stories.filterNot { it.id == storyId }
                if (remaining.isEmpty()) {
                    null
                } else {
                    g.copy(
                        stories = remaining.toPersistentList(),
                        hasUnviewed = remaining.any { !it.viewerHasViewed },
                    )
                }
            }.toPersistentList()
    return copy(ownStories = own, followedStories = followed)
}

/**
 * Optimistically mark a story viewed: flip its `viewerHasViewed` and recompute the owning group's
 * `hasUnviewed` so the ring dims to the seen color immediately (RN `markStoryAsViewed` parity).
 */
private fun StoryFeed.withStoryViewed(storyId: String): StoryFeed {
    fun mark(group: StoryGroup): StoryGroup {
        if (group.stories.none { it.id == storyId }) return group
        val updated =
            group.stories
                .map { if (it.id == storyId) it.copy(viewerHasViewed = true) else it }
                .toPersistentList()
        return group.copy(stories = updated, hasUnviewed = updated.any { !it.viewerHasViewed })
    }
    return copy(followedStories = followedStories.map(::mark).toPersistentList())
}

// ─── Plus status ────────────────────────────────────────────────────────

data class PremiumState(
    val isPlus: Boolean = false,
    val isLoading: Boolean = false,
    val loadFailed: Boolean = false,
)

class PremiumViewModel(
    private val userRepository: UserRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(PremiumState())
    val state: StateFlow<PremiumState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                _state.update { it.copy(isPlus = user?.permissions?.isPlusSubscriber == true) }
            }
        }
        refresh()
    }

    fun refresh() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = true, loadFailed = false) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { userRepository.fetchCurrentUser() }
            _state.update { it.copy(isLoading = false, loadFailed = result is AppResult.Failure) }
        }
    }
}

// ─── Reporting ────────────────────────────────────────────────────────────────

/**
 * RN parity (`components/draggable-menus/ReportDialog.jsx:37-62`): the four
 * report categories presented as radio buttons. Order matches RN's array — do
 * not reorder for cosmetic reasons; the wire identifier (`name`) is what the
 * backend persists.
 */
enum class ReportCategory(
    val wire: String,
) {
    Violence("violence"),
    Spam("spam"),
    Inappropriate("inappropriate"),
    Other("other"),
}

interface ReportContract {
    /**
     * RN parity (`ReportDialog.jsx:10-11,115`): tracks the radio-selected
     * [category] plus the multiline free-text [reason] (capped at 500 chars).
     * Submit is gated on `category != null && reason.isNotBlank()`.
     */
    data class State(
        val category: ReportCategory? = null,
        val reason: String = "",
        val isSubmitting: Boolean = false,
    ) {
        companion object {
            /** RN parity (`ReportDialog.jsx:115`): `maxLength={500}`. */
            const val MAX_REASON_LENGTH: Int = 500
        }
    }

    sealed interface Intent {
        data class CategoryChanged(
            val category: ReportCategory,
        ) : Intent

        data class ReasonChanged(
            val v: String,
        ) : Intent

        data class Submit(
            val targetId: String,
            val targetType: ReportTarget = ReportTarget.Message,
        ) : Intent
    }

    sealed interface Effect {
        data object Submitted : Effect

        data class ShowError(
            val message: UiText,
        ) : Effect
    }
}

class ReportViewModel(
    private val repository: ReportingRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(ReportContract.State())
    val state: StateFlow<ReportContract.State> = _state.asStateFlow()
    private val _effect = Channel<ReportContract.Effect>(Channel.BUFFERED)
    val effect: Flow<ReportContract.Effect> = _effect.receiveAsFlow()

    fun onIntent(intent: ReportContract.Intent) = when (intent) {
        is ReportContract.Intent.CategoryChanged -> _state.update { it.copy(category = intent.category) }
        // RN parity (`ReportDialog.jsx:115`): the TextInput's `maxLength={500}`
        // hard-caps input — we apply the same clamp here so the truncation is
        // enforced by the contract, not (only) by the UI primitive.
        is ReportContract.Intent.ReasonChanged ->
            _state.update {
                it.copy(reason = intent.v.take(ReportContract.State.MAX_REASON_LENGTH))
            }
        is ReportContract.Intent.Submit -> submit(intent.targetId, intent.targetType)
    }

    private fun submit(
        targetId: String,
        targetType: ReportTarget,
    ) {
        val (category, reason) = _state.value.run { category to reason }
        if (category == null || reason.isBlank()) return
        // RN parity (`ReportDialog.jsx:64-70`): submit posts a `{category, text}`
        // tuple. Our `ReportingRepository.report` takes a single `reason` string;
        // we serialise both fields into it as `"<category>: <text>"` so the
        // backend gets the category context without an interface migration.
        // The wire format mirrors what RN's `submitReport` ends up sending.
        val combined = "${category.wire}: $reason"
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true) }
            withContext(dispatchers.io) { repository.report(targetType, targetId, combined) }
                .onSuccess { _effect.send(ReportContract.Effect.Submitted) }
                .onFailure { _effect.send(ReportContract.Effect.ShowError(UiText.Resource("error_report_failed"))) }
            _state.update { it.copy(isSubmitting = false) }
        }
    }
}
