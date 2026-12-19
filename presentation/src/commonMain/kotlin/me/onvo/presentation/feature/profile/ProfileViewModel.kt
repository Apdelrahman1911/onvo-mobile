package me.onvo.presentation.feature.profile

import me.onvo.core.result.map
import me.onvo.domain.repository.FollowState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.core.ui.UiText
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.FeedRepository
import me.onvo.domain.repository.UserRepository

interface ProfileContract {
    /**
     * RN parity (`ProfileBody.jsx:152-163`): the visible tab strip is
     * `Threads / Collections / Posts`. `Threads` is the real feed; `Collections`
     * and `Posts` are `CommingSoon` placeholders in RN. The enum keeps
     * `Reposts` / `Likes` for historical SavedStateHandle compatibility but the
     * Profile screen no longer routes to them.
     *
     * - `Posts`  — the "Threads" tab; real user posts.
     * - `Collections` — placeholder; RN's "Profile collection will be available soon".
     * - `PostsPlaceholder` — placeholder; RN's "User posts will be available soon".
     */
    enum class Tab { Posts, Reposts, Likes, Collections, PostsPlaceholder }

    /**
     * Lifecycle of the THREADS section, tracked independently of the header/user fetch ([State.isLoading]).
     * RN treats the threads list as its own unit (`PostsFetch.jsx`: PageLoader → onEmpty → list), so the
     * profile must distinguish "header loaded but threads still loading" from "no threads" from "threads
     * failed to load".
     */
    enum class ThreadsState { Loading, Content, Empty, Error }

    data class State(
        val user: User = User.EMPTY,
        val activeTab: Tab = Tab.Posts,
        val posts: ImmutableList<Post> = persistentListOf(),
        val isLoading: Boolean = true,
        /** RN parity (`ProfileBody.jsx:90-98`): true while an overscroll-triggered refresh is in flight. */
        val isRefreshing: Boolean = false,
        /** Threads-section state (skeleton / content / empty / error+retry), separate from [isLoading]. */
        val threadsState: ThreadsState = ThreadsState.Loading,
        /** True while a LoadMore page is in flight (drives the bottom append spinner). */
        val isLoadingMore: Boolean = false,
        val hasMore: Boolean = false,
        val error: UiText? = null,
        /**
         * RN parity (`components/profile/Header.jsx:14`): the header branches on
         * an `isSelf` flag passed down from the routed screen. In this port it
         * lives in state so the ViewModel can recompute it after the user fetch
         * resolves and the action row recomposes without needing the route
         * argument plumbed through every composable.
         */
        val isSelf: Boolean = false,
        val isActing: Boolean = false,
    )

    sealed interface Intent {
        data class Open(
            val userId: String?,
            val username: String?,
        ) : Intent

        data class TabClicked(
            val tab: Tab,
        ) : Intent

        data object FollowToggle : Intent

        /** "Ask me a question" (other user) — opens the DM composer. */
        data object MessageClicked : Intent

        /** Self "Post" pill — opens the public-post composer (NOT a DM). */
        data object ComposeClicked : Intent

        data object ShareClicked : Intent

        /** Paginate the active feed tab. */
        data object LoadMore : Intent

        /** Retry the threads fetch after a [ThreadsState.Error]. */
        data object RetryThreads : Intent

        /** RN parity (`ProfileBody.jsx:90-98`): pull-to-refresh — reload header + active tab. */
        data object Refresh : Intent

        data class LikeToggled(
            val postId: String,
        ) : Intent

        data class BookmarkToggled(
            val postId: String,
        ) : Intent

        data class RepostToggled(
            val postId: String,
        ) : Intent

        /** RN `Header.jsx:89` opens Followers screen with `type='followers-list'`. */
        data object FollowersClicked : Intent

        /** RN `Header.jsx:95` opens Followers screen with `type='following-list'`. */
        data object FollowingClicked : Intent

        /**
         * RN `Header.jsx:120-125` self-only: the gear button opens the profile EDIT form. RN's
         * `openSettings()` navigates to `SettingsModal` with `modal: 'ProfileModal'`, i.e. it presents
         * `ProfileModal` (the edit screen) — NOT a settings list. The settings list is reached from the
         * drawer instead. (Was `SettingsClicked` → Settings screen, which deviated from RN.)
         */
        data object EditProfileClicked : Intent

        /** RN `SocialIcons.jsx:34-38` opens an external URL via `Linking.openURL`. */
        data class SocialLinkClicked(
            val url: String,
        ) : Intent

        /** Block the profile's user (RN `ProfileMore` block action). */
        data object BlockClicked : Intent
    }

    sealed interface Effect {
        data class NavigateToConversation(
            val userId: String,
        ) : Effect

        /** Open the public-post composer (self "Post" pill / FAB). */
        data object NavigateToCompose : Effect

        data class ShareUrl(
            val url: String,
        ) : Effect

        /** Push the Followers screen with the tab pre-selected. */
        data class NavigateToFollowers(
            val userId: String,
            val showFollowing: Boolean,
        ) : Effect

        /** Open the profile EDIT screen (RN's gear → "SettingsModal" → `ProfileModal` edit form). */
        data object NavigateToEditProfile : Effect

        /** Open a URL in the host browser (or fall back to a snackbar). */
        data class OpenExternalUrl(
            val url: String,
        ) : Effect

        /** Transient user-facing message (e.g. block success/failure) shown as a snackbar. */
        data class ShowMessage(
            val text: String,
        ) : Effect
    }
}

class ProfileViewModel(
    private val userRepository: UserRepository,
    private val feedRepository: FeedRepository,
    private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider,
    private val blocking: me.onvo.domain.repository.BlockingRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileContract.State())
    val state: StateFlow<ProfileContract.State> = _state.asStateFlow()
    private val _effect = Channel<ProfileContract.Effect>(Channel.BUFFERED)
    val effect: Flow<ProfileContract.Effect> = _effect.receiveAsFlow()
    private var openedUserId: String? = null
    private var openedUsername: String? = null
    private var generation = 0
    private var postsGeneration = 0
    private var headerPending: Int? = null
    private var headerJob: Job? = null
    private var postsJob: Job? = null
    private var actionJob: Job? = null
    private var cursor: PageCursor = PageCursor.FirstPage

    init {
        viewModelScope.launch {
            interactions.posts.collect { cache ->
                _state.update { s ->
                    val posts = s.posts.map { cache[it.id] ?: it }.toPersistentList()
                    if (posts == s.posts) s else s.copy(posts = posts)
                }
            }
        }
        viewModelScope.launch {
            userRepository.currentUser.drop(1).collect {
                if (_state.value.isSelf && !_state.value.isActing) load(openedUserId, openedUsername, true)
            }
        }
    }

    fun onIntent(intent: ProfileContract.Intent) {
        when (intent) {
            is ProfileContract.Intent.Open -> load(intent.userId, intent.username)
            is ProfileContract.Intent.TabClicked -> {
                if (intent.tab == state.value.activeTab) return
                _state.update { it.copy(activeTab = intent.tab) }
                loadPosts(refreshing = state.value.isRefreshing)
            }
            ProfileContract.Intent.Refresh -> load(openedUserId, openedUsername, true)
            ProfileContract.Intent.LoadMore -> loadPosts(true)
            ProfileContract.Intent.RetryThreads -> if (!state.value.isRefreshing) loadPosts()
            ProfileContract.Intent.FollowToggle -> relationship(false)
            ProfileContract.Intent.BlockClicked -> relationship(true)
            ProfileContract.Intent.MessageClicked -> {
                val user = state.value.user
                if (!user.isBlocked && !user.isMuted && user.id.isNotBlank()) emit(ProfileContract.Effect.NavigateToConversation(user.id))
            }
            ProfileContract.Intent.ComposeClicked -> emit(ProfileContract.Effect.NavigateToCompose)
            ProfileContract.Intent.ShareClicked -> {
                if (state.value.user.username.isNotBlank()) emit(ProfileContract.Effect.ShareUrl("https://onvo.me/${state.value.user.username}"))
            }
            ProfileContract.Intent.FollowersClicked -> people(false)
            ProfileContract.Intent.FollowingClicked -> people(true)
            ProfileContract.Intent.EditProfileClicked -> emit(ProfileContract.Effect.NavigateToEditProfile)
            is ProfileContract.Intent.SocialLinkClicked -> emit(ProfileContract.Effect.OpenExternalUrl(intent.url))
            is ProfileContract.Intent.LikeToggled -> viewModelScope.launch { interactions.toggleLike(intent.postId) }
            is ProfileContract.Intent.BookmarkToggled -> viewModelScope.launch { interactions.toggleBookmark(intent.postId) }
            is ProfileContract.Intent.RepostToggled -> viewModelScope.launch { interactions.toggleRepost(intent.postId) }
        }
    }

    private fun emit(effect: ProfileContract.Effect) { viewModelScope.launch { _effect.send(effect) } }
    private fun people(following: Boolean) {
        val current = state.value
        if (current.user.isPrivate && !current.isSelf && !current.user.isFollowing) return
        state.value.user.id.takeIf { it.isNotBlank() }?.let { emit(ProfileContract.Effect.NavigateToFollowers(it, following)) }
    }

    private fun load(userId: String?, username: String?, refreshing: Boolean = false) {
        if (!refreshing && userId == openedUserId && username == openedUsername
            && (headerPending != null || state.value.user.id.isNotBlank())) return
        if (refreshing && (state.value.isActing || state.value.isLoading || state.value.isRefreshing
                || (postsJob?.isActive == true && state.value.threadsState == ProfileContract.ThreadsState.Loading))) return
        val changed = userId != openedUserId || username != openedUsername
        val knownUserId = state.value.user.id.takeIf { refreshing && !changed && it.isNotBlank() }
        openedUserId = userId; openedUsername = username
        val request = ++generation
        postsGeneration++
        headerPending = request
        headerJob?.cancel(); postsJob?.cancel()
        if (changed) actionJob?.cancel()
        _state.update {
            if (changed) ProfileContract.State()
            else it.copy(isLoading = it.user.id.isBlank(), isRefreshing = refreshing, error = null, isLoadingMore = false)
        }
        headerJob = viewModelScope.launch {
            try {
                val currentId = userRepository.currentUser.firstOrNull()?.user?.id
                val effectiveId = userId ?: knownUserId ?: currentId.takeIf { username == null }
                withContext(dispatchers.io) { userRepository.fetchUser(effectiveId, username) }
                .onSuccess { user ->
                    if (request != generation) return@onSuccess
                    val wrongIdentity = user.id.isBlank() || (effectiveId != null && user.id != effectiveId)
                        || (effectiveId == null && username != null && !user.username.equals(username.removePrefix("@"), ignoreCase = true))
                    if (wrongIdentity) {
                        _state.update { it.copy(isLoading = false, isRefreshing = false, error = UiText.Resource("error_user_not_found")) }
                        return@onSuccess
                    }
                    headerPending = null
                    _state.update { it.copy(user = user, isSelf = (userId == null && username == null) || user.id == currentId, isLoading = false, error = null) }
                    loadPosts(refreshing = refreshing)
                }.onFailure {
                    if (request == generation) _state.update { it.copy(isLoading = false, isRefreshing = false, error = UiText.Resource("error_user_not_found")) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (request == generation) _state.update { it.copy(error = UiText.Resource("error_generic")) }
            } finally {
                if (request == generation && headerPending == request) {
                    headerPending = null
                    _state.update { it.copy(isLoading = false, isRefreshing = false) }
                }
            }
        }
    }

    private fun loadPosts(more: Boolean = false, refreshing: Boolean = false) {
        val current = state.value
        if (headerPending != null) return
        if (current.user.id.isBlank()) return
        if (current.user.isBlocked || current.user.isMuted ||
            (current.user.isPrivate && !current.isSelf && !current.user.isFollowing)) {
            postsGeneration++
            postsJob?.cancel()
            _state.update { it.copy(posts = persistentListOf(), hasMore = false, isRefreshing = false, isLoadingMore = false, threadsState = ProfileContract.ThreadsState.Empty) }
            return
        }
        if (more && (current.isRefreshing || current.isLoadingMore || !current.hasMore || current.threadsState == ProfileContract.ThreadsState.Loading)) return
        val request = generation
        val pageRequest = ++postsGeneration
        postsJob?.cancel()
        val requestedUser = current.user.id
        val requestedTab = current.activeTab
        val requestedCursor = if (more) cursor else PageCursor.FirstPage
        fun isCurrent() = generation == request && postsGeneration == pageRequest
            && state.value.user.id == requestedUser && state.value.activeTab == requestedTab
        _state.update { it.copy(isLoadingMore = more, isRefreshing = refreshing || it.isRefreshing, error = null,
            threadsState = if (more || it.posts.isNotEmpty() || refreshing) it.threadsState else ProfileContract.ThreadsState.Loading) }
        postsJob = viewModelScope.launch {
            try {
                withContext(dispatchers.io) { feedRepository.fetchUserPosts(requestedUser, requestedCursor) }
                .onSuccess { page ->
                    if (!isCurrent()) return@onSuccess
                    val roots = page.items.filter { it.isRoot }
                    interactions.seed(roots)
                    val next = page.nextCursor
                    cursor = next ?: PageCursor.FirstPage
                    _state.update {
                        val rows = ((if (more) it.posts else emptyList()) + roots).distinctBy { post -> post.id }.toPersistentList()
                        it.copy(posts = rows, hasMore = page.hasMore && next != null && next != requestedCursor, isLoadingMore = false,
                            threadsState = if (rows.isEmpty()) ProfileContract.ThreadsState.Empty else ProfileContract.ThreadsState.Content)
                    }
                }.onFailure {
                    if (isCurrent()) _state.update { it.copy(error = UiText.Resource("error_generic"),
                        threadsState = if (it.posts.isEmpty()) ProfileContract.ThreadsState.Error else ProfileContract.ThreadsState.Content) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (isCurrent()) _state.update { it.copy(error = UiText.Resource("error_generic"),
                    threadsState = if (it.posts.isEmpty()) ProfileContract.ThreadsState.Error else ProfileContract.ThreadsState.Content) }
            } finally {
                if (isCurrent()) _state.update { it.copy(isLoadingMore = false, isRefreshing = false) }
            }
        }
    }

    /** Serialize writes and reject stale reads, including refreshes started before the action. */
    private fun relationship(block: Boolean) {
        val before = state.value
        if (before.isSelf || before.isActing || before.user.id.isBlank()) return
        if (!block && (before.user.isBlocked || before.user.isMuted)) return
        val user = before.user
        val next = if (block) !(user.isBlocked || user.isMuted) else !user.isFollowing && !user.followRequested
        val request = ++generation
        postsGeneration++
        headerPending = null
        headerJob?.cancel(); postsJob?.cancel()
        _state.update { it.copy(isActing = true, isRefreshing = false, isLoadingMore = false) }
        actionJob = viewModelScope.launch {
            val result = withContext(dispatchers.io) {
                if (block) {
                    (if (next) blocking.block(user.id) else blocking.unblock(user.id)).map { FollowState(false) }
                }
                else { if (next) userRepository.follow(user.id) else userRepository.unfollow(user.id) }
            }
            if (request != generation) return@launch
            result.onSuccess { relationship ->
                _state.update {
                    val delta = when {
                        relationship.following == user.isFollowing -> 0
                        relationship.following -> 1
                        else -> -1
                    }
                    val confirmed = if (block) it.user.copy(isBlocked = next, isMuted = next,
                        isFollowing = false, followRequested = false, isFollowedBy = false)
                    else it.user.copy(isFollowing = relationship.following, followRequested = relationship.requested,
                        isPrivate = it.user.isPrivate || relationship.requested, followersCount =
                        it.user.followersCount.toLongOrNull()?.let { count ->
                            (count + delta).coerceAtLeast(0).toString()
                        } ?: it.user.followersCount)
                    val clear = (block && next) || (confirmed.isPrivate && !confirmed.isFollowing)
                    it.copy(user = confirmed, posts = if (clear) persistentListOf() else it.posts,
                        hasMore = if (clear) false else it.hasMore)
                }
                if (block && next) interactions.removeAuthor(user.id)
                interactions.relationshipsChanged()
                // Refresh counts from the server; failed reads must not undo a confirmed action.
                withContext(dispatchers.io) { userRepository.fetchUser(user.id) }.onSuccess { refreshed ->
                    if (request == generation && state.value.user.id == user.id && refreshed.id == user.id) _state.update { it.copy(user = refreshed) }
                }
                withContext(dispatchers.io) { userRepository.fetchCurrentUser() }
            }.onFailure { emit(ProfileContract.Effect.ShowMessage("Couldn't update this account. Try again.")) }
            if (request == generation) {
                _state.update { it.copy(isActing = false) }
                loadPosts()
            }
        }
    }
}
