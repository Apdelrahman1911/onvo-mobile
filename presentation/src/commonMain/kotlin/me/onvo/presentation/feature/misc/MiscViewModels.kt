package me.onvo.presentation.feature.misc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.core.ui.UiText
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.MediaKind
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.feed.PostMedia
import me.onvo.domain.feature.feed.PostThread
import me.onvo.domain.feature.music.Lyrics
import me.onvo.domain.feature.music.MediaTrack
import me.onvo.domain.feature.music.MusicQueue
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.FeedRepository
import me.onvo.domain.repository.MediaRepository
import me.onvo.domain.repository.MessagingRepository
import me.onvo.domain.repository.MusicRepository
import me.onvo.domain.repository.UserRepository

// ─── Post Details / Thread ───────────────────────────────────────────────────

interface PostDetailsContract {
    data class State(
        val thread: PostThread? = null,
        val isLoading: Boolean = true,
        val error: UiText? = null,
        /** Selected MESSAGE id; [thread]'s root remains the canonical published post. */
        val focusedPostId: String? = null,
        /** Confirmed local reply to reveal once; ordinary thread reads never create this event. */
        val lastPublishedReplyId: String? = null,
    )

    sealed interface Intent {
        data class Load(
            val postId: String?,
            val threadId: String? = null,
            val force: Boolean = false,
        ) : Intent

        /** Toggle like on any post in the thread (root/reply/parent). New state derived from current. */
        data class LikeToggled(
            val postId: String,
        ) : Intent

        data class BookmarkToggled(
            val postId: String,
        ) : Intent

        data class RepostToggled(
            val postId: String,
        ) : Intent

        data class ReplyClicked(
            val postId: String,
        ) : Intent

        data class ShareClicked(
            val postId: String,
        ) : Intent
    }

    sealed interface Effect {
        data class NavigateToReply(
            val postId: String,
            val threadId: String? = null,
        ) : Effect

        data class ShowShareSheet(
            val postId: String,
        ) : Effect
    }
}

class PostDetailsViewModel(
    private val feedRepository: FeedRepository,
    private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(PostDetailsContract.State())
    val state: StateFlow<PostDetailsContract.State> = _state.asStateFlow()
    private val _effect = Channel<PostDetailsContract.Effect>(Channel.BUFFERED)
    val effect: Flow<PostDetailsContract.Effect> = _effect.receiveAsFlow()

    private var requestVersion = 0
    private var currentId: String? = null
    private var currentThreadId: String? = null
    private var currentSession = interactions.sessionVersion
    private val unacknowledgedReplies = linkedMapOf<String, Post>()

    init {
        observeInteractions()
        viewModelScope.launch {
            var observed = interactions.revision.value
            interactions.revision.collect {
                if (it != observed) {
                    observed = it
                    if (!resetForChangedSession() && (currentId != null || currentThreadId != null))
                        load(currentId, currentThreadId, force = true)
                }
            }
        }
        viewModelScope.launch {
            interactions.publications.collect { post ->
                val canonical = currentThreadId ?: _state.value.thread?.root?.threadId
                if (currentSession != interactions.sessionVersion || post.isRoot ||
                    canonical == null || post.threadId != canonical) return@collect
                unacknowledgedReplies[post.id] = post
                _state.update { state ->
                    val thread = state.thread ?: return@update state
                    state.copy(lastPublishedReplyId = post.id, thread = thread.copy(
                        replies = (thread.replies + post).distinctBy { it.id }.toPersistentList(),
                    ).overlay(interactions.posts.value))
                }
            }
        }
    }

    fun onIntent(intent: PostDetailsContract.Intent) = when (intent) {
        is PostDetailsContract.Intent.Load -> load(intent.postId, intent.threadId, intent.force)
        is PostDetailsContract.Intent.LikeToggled -> toggleLike(intent.postId)
        is PostDetailsContract.Intent.BookmarkToggled -> toggleBookmark(intent.postId)
        is PostDetailsContract.Intent.RepostToggled -> toggleRepost(intent.postId)
        is PostDetailsContract.Intent.ReplyClicked -> {
            val canonical = interactions.posts.value[intent.postId]?.threadId ?: currentThreadId ?: _state.value.thread?.root?.threadId
            _state.update { it.copy(focusedPostId = intent.postId) }
            viewModelScope.launch { _effect.send(PostDetailsContract.Effect.NavigateToReply(intent.postId, canonical)) }
        }
        is PostDetailsContract.Intent.ShareClicked ->
            viewModelScope.launch { _effect.send(PostDetailsContract.Effect.ShowShareSheet(interactions.posts.value[intent.postId]?.threadId ?: intent.postId)) }
    }

    /**
     * Overlay the shared [PostInteractionStore] onto every node of the thread so an engagement
     * change made here is what the Home/Profile feeds pick up — and vice-versa (a like made on the
     * feed shows here too). This is the cross-screen sync fix.
     */
    private fun observeInteractions() {
        viewModelScope.launch {
            interactions.posts.collect { cache ->
                if (resetForChangedSession()) return@collect
                // An empty initial cache is normal for a deep link; it must not cancel that read.
                val root = _state.value.thread?.root
                if (root != null && !cache.containsKey(root.id)) {
                    requestVersion++
                    currentId = null
                    currentThreadId = null
                    unacknowledgedReplies.clear()
                    _state.value = PostDetailsContract.State(isLoading = false)
                    return@collect
                }
                unacknowledgedReplies.keys.retainAll(cache.keys)
                unacknowledgedReplies.keys.toList().forEach { id ->
                    cache[id]?.let { unacknowledgedReplies[id] = it }
                }
                _state.update { s ->
                    val thread = s.thread ?: return@update s
                    s.copy(thread = thread.overlay(cache))
                }
            }
        }
    }

    private fun resetForChangedSession(): Boolean {
        if (currentSession == interactions.sessionVersion) return false
        currentSession = interactions.sessionVersion
        requestVersion++
        currentId = null
        currentThreadId = null
        unacknowledgedReplies.clear()
        _state.value = PostDetailsContract.State(isLoading = false)
        return true
    }

    private fun load(postId: String?, threadId: String? = null, force: Boolean = false) {
        resetForChangedSession()
        val canonical = threadId?.takeIf { it.isNotBlank() }
            ?: postId?.let { interactions.posts.value[it]?.threadId }?.takeIf { it.isNotBlank() }
            ?: currentThreadId?.takeIf { postId != null && currentId == postId }
        // The container is a valid fetch key, but it never identifies a selected message.
        val fetchId = postId ?: canonical ?: return
        if (!force && currentId == postId && currentThreadId == canonical && (_state.value.isLoading || _state.value.thread != null)) return
        val selectedRouteChanged = currentId != postId
        val sameThread = if (canonical != null) canonical == currentThreadId else postId != null && currentId == postId
        if (!sameThread) unacknowledgedReplies.clear()
        currentId = postId
        currentThreadId = canonical
        val request = ++requestVersion
        val session = interactions.sessionVersion
        currentSession = session
        _state.update { it.copy(thread = it.thread.takeIf { sameThread }, isLoading = !sameThread || it.thread == null,
            error = null, focusedPostId = if (sameThread && !selectedRouteChanged) it.focusedPostId ?: postId else postId,
            lastPublishedReplyId = it.lastPublishedReplyId.takeIf { sameThread }) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { feedRepository.fetchThread(fetchId, canonical) }
            if (request != requestVersion || session != interactions.sessionVersion) return@launch
            when (result) {
                is AppResult.Success -> {
                    val thread = reconcilePublishedReplies(result.value)
                    currentThreadId = thread.root.threadId ?: canonical
                    interactions.seed(listOf(thread.root) + listOfNotNull(thread.root.question) + thread.replies + thread.previous, session)
                    val selected = _state.value.focusedPostId ?: postId
                    val focused = (listOf(thread.root) + thread.replies + thread.previous).firstOrNull { it.id == selected }?.id ?: thread.root.id
                    _state.update { it.copy(thread = thread.overlay(interactions.posts.value), focusedPostId = focused,
                        isLoading = false, error = null) }
                }
                is AppResult.Failure -> _state.update {
                    val denied = (result.error as? AppError.Network.ClientError)?.statusCode in listOf(403, 404)
                    if (denied) unacknowledgedReplies.clear()
                    it.copy(thread = if (denied) null else it.thread, isLoading = false, error = UiText.Resource("error_generic"),
                        lastPublishedReplyId = it.lastPublishedReplyId.takeUnless { denied })
                }
            }
        }
    }

    /** A committed reply survives a lagging read; a later authoritative response acknowledges it. */
    private fun reconcilePublishedReplies(server: PostThread): PostThread {
        val acknowledged = (listOf(server.root) + server.replies + server.previous).map { it.id }.toSet()
        unacknowledgedReplies.keys.removeAll(acknowledged)
        val pending = unacknowledgedReplies.values.filter { it.threadId == server.root.threadId }
            .map { it.copy(visibility = server.root.visibility) }
        if (pending.isEmpty()) return server
        val affectedParents = pending.mapNotNull { it.replyToId }.toSet()
        val cache = interactions.posts.value
        fun Post.retainConfirmedCount(): Post {
            val confirmedCount = cache[id]?.engagement?.replyCount ?: return this
            return if (id in affectedParents) copy(engagement = engagement.copy(replyCount = maxOf(engagement.replyCount, confirmedCount))) else this
        }
        return server.copy(
            root = server.root.retainConfirmedCount(),
            replies = (server.replies.map { it.retainConfirmedCount() } + pending).distinctBy { it.id }.toPersistentList(),
            previous = server.previous.map { it.retainConfirmedCount() }.toPersistentList(),
        )
    }

    // Engagement toggles delegate to the shared store (optimistic flip + rollback live there);
    // [observeInteractions] reflects the result into the thread. Works for the root or any reply.
    private fun toggleLike(postId: String) {
        viewModelScope.launch { interactions.toggleLike(postId) }
    }

    private fun toggleBookmark(postId: String) {
        viewModelScope.launch { interactions.toggleBookmark(postId) }
    }

    private fun toggleRepost(postId: String) {
        viewModelScope.launch { interactions.toggleRepost(postId) }
    }
}

/** Overlay the shared interaction cache onto every node of the thread (root, replies, parents). */
private fun PostThread.overlay(cache: Map<String, Post>): PostThread = copy(
    root = cache[root.id] ?: root,
    replies = replies.mapNotNull { cache[it.id] }.toPersistentList(),
    previous = previous.mapNotNull { cache[it.id] }.toPersistentList(),
)

// ─── Bookmarks ───────────────────────────────────────────────────────────────

interface BookmarksContract {
    data class State(
        val posts: ImmutableList<Post> = persistentListOf(),
        val isLoading: Boolean = true,
    )

    sealed interface Intent {
        data object Load : Intent

        data class PostClicked(
            val postId: String,
        ) : Intent
    }

    sealed interface Effect {
        data class NavigateToPost(
            val postId: String,
        ) : Effect
    }
}

class BookmarksViewModel(
    private val feedRepository: FeedRepository,
    private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(BookmarksContract.State())
    val state: StateFlow<BookmarksContract.State> = _state.asStateFlow()
    private val _effect = Channel<BookmarksContract.Effect>(Channel.BUFFERED)
    val effect: Flow<BookmarksContract.Effect> = _effect.receiveAsFlow()

    init {
        load()
        observeInteractions()
    }

    fun onIntent(intent: BookmarksContract.Intent) = when (intent) {
        BookmarksContract.Intent.Load -> load()
        is BookmarksContract.Intent.PostClicked ->
            viewModelScope.launch {
                _effect.send(BookmarksContract.Effect.NavigateToPost(intent.postId))
            }
    }

    // Keep saved rows in sync with engagement changes made elsewhere (the shared store).
    private fun observeInteractions() {
        viewModelScope.launch {
            interactions.posts.collect { cache ->
                if (cache.isEmpty()) return@collect
                _state.update { s -> s.copy(posts = s.posts.map { cache[it.id] ?: it }.toPersistentList()) }
            }
        }
    }

    private fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            withContext(dispatchers.io) { feedRepository.fetchBookmarks(PageCursor.FirstPage) }
                .onSuccess { paged ->
                    interactions.seed(paged.items)
                    // Dedupe by id: the bookmarks endpoint can return the same post twice, and
                    // BookmarksRoot's LazyColumn keys by post id — duplicate keys crash the list with
                    // "Key … was already used" on measure/scroll. distinctBy keeps the first occurrence.
                    _state.update { s -> s.copy(isLoading = false, posts = paged.items.distinctBy { it.id }.toPersistentList()) }
                }.onFailure { _state.update { it.copy(isLoading = false) } }
        }
    }
}

// ─── Followers ───────────────────────────────────────────────────────────────

interface FollowersContract {
    data class State(
        val users: ImmutableList<User> = persistentListOf(),
        val isLoading: Boolean = true,
        val showingFollowing: Boolean = false,
        /** True while a LoadMore page is in flight (bottom append spinner). */
        val isLoadingMore: Boolean = false,
        /** Whether another offset page may exist. */
        val hasMore: Boolean = false,
    )

    sealed interface Intent {
        data class Load(
            val userId: String,
            val showFollowing: Boolean,
        ) : Intent

        data class TabChanged(
            val showFollowing: Boolean,
        ) : Intent

        /** Paginate the active list (near end). */
        data object LoadMore : Intent

        data class UserClicked(
            val userId: String,
        ) : Intent
    }

    sealed interface Effect {
        data class NavigateToProfile(
            val userId: String,
        ) : Effect
    }
}

class FollowersViewModel(
    private val userRepository: UserRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(FollowersContract.State())
    val state: StateFlow<FollowersContract.State> = _state.asStateFlow()
    private val _effect = Channel<FollowersContract.Effect>(Channel.BUFFERED)
    val effect: Flow<FollowersContract.Effect> = _effect.receiveAsFlow()

    private var currentUserId: String = ""
    private var lastCursor: PageCursor = PageCursor.FirstPage
    private var isPaging = false

    fun onIntent(intent: FollowersContract.Intent) = when (intent) {
        is FollowersContract.Intent.Load -> {
            currentUserId = intent.userId
            load(intent.userId, intent.showFollowing)
        }
        is FollowersContract.Intent.TabChanged -> {
            if (currentUserId.isNotBlank() && _state.value.showingFollowing != intent.showFollowing) {
                load(currentUserId, intent.showFollowing)
            } else {
                Unit
            }
        }
        FollowersContract.Intent.LoadMore -> loadMore()
        is FollowersContract.Intent.UserClicked ->
            viewModelScope.launch {
                _effect.send(FollowersContract.Effect.NavigateToProfile(intent.userId))
            }
    }

    private suspend fun fetch(
        userId: String,
        showFollowing: Boolean,
        cursor: PageCursor,
    ) = withContext(dispatchers.io) {
        if (showFollowing) userRepository.fetchFollowing(userId, cursor) else userRepository.fetchFollowers(userId, cursor)
    }

    private fun load(
        userId: String,
        showFollowing: Boolean,
    ) {
        // Idempotent: skip if this (user, tab) is already loaded (e.g. returning from a profile). The
        // Load intent re-fires on every re-composition; re-fetching would clear the list and reset the
        // saved scroll position. A genuine tab switch changes showFollowing (handled by TabChanged), so
        // this only suppresses the redundant re-Load of the same tab.
        if (_state.value.showingFollowing == showFollowing && _state.value.users.isNotEmpty() && !_state.value.isLoading) {
            return
        }
        lastCursor = PageCursor.FirstPage
        _state.update {
            it.copy(isLoading = true, showingFollowing = showFollowing, users = persistentListOf(), hasMore = false)
        }
        viewModelScope.launch {
            fetch(userId, showFollowing, PageCursor.FirstPage)
                .onSuccess { paged ->
                    lastCursor = paged.nextCursor ?: PageCursor.FirstPage
                    // Dedupe by id (load-more does too): duplicate keys crash the keyed user list.
                    _state.update { s ->
                        s.copy(
                            isLoading = false,
                            users =
                                paged.items
                                    .distinctBy { u ->
                                        u.id
                                    }.toPersistentList(),
                            hasMore = paged.hasMore,
                        )
                    }
                }.onFailure { _state.update { it.copy(isLoading = false) } }
        }
    }

    private fun loadMore() {
        val snapshot = _state.value
        if (isPaging || !snapshot.hasMore || snapshot.isLoading || currentUserId.isBlank()) return
        isPaging = true
        _state.update { it.copy(isLoadingMore = true) }
        viewModelScope.launch {
            fetch(currentUserId, snapshot.showingFollowing, lastCursor)
                .onSuccess { paged ->
                    lastCursor = paged.nextCursor ?: lastCursor
                    _state.update {
                        val merged = (it.users + paged.items).distinctBy { u -> u.id }.toPersistentList()
                        val grew = merged.size > it.users.size
                        it.copy(users = merged, hasMore = paged.hasMore && grew)
                    }
                }
            _state.update { it.copy(isLoadingMore = false) }
            isPaging = false
        }
    }
}

// ─── QR Identity / Account-Control hub ───────────────────────────────────────

/**
 * RN parity — `screens/ID/Main.jsx` "Account Control" hub. The screen only
 * needs two things from a VM: the current user (for the avatar + which id to
 * POST to `/v2/notify`) and a one-shot effect when the notify call succeeds.
 *
 * The earlier shape of this contract carried a 12-element `QrStyle` enum
 * picker for a renderer that was never actually shipped (only RN's
 * `CustomPieces` style was active — the other eleven `QRCode.jsx` imports
 * are commented out). Both the picker and the renderer were dead code per
 * OD-025; they've been removed in tasks #131 + #132.
 */
interface QrIdentityContract {
    data class State(
        val isNotified: Boolean = false,
        val isSending: Boolean = false,
    )

    sealed interface Intent {
        /** RN parity: POST `/v2/notify` `{ user: <currentUserId> }`. */
        data object NotifyClicked : Intent
    }

    sealed interface Effect {
        data object Notified : Effect

        data class Error(
            val message: UiText,
        ) : Effect
    }
}

class QrIdentityViewModel(
    private val userRepository: UserRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(QrIdentityContract.State())
    val state: StateFlow<QrIdentityContract.State> = _state.asStateFlow()
    private val _effect = Channel<QrIdentityContract.Effect>(Channel.BUFFERED)
    val effect: Flow<QrIdentityContract.Effect> = _effect.receiveAsFlow()

    fun onIntent(intent: QrIdentityContract.Intent) = when (intent) {
        QrIdentityContract.Intent.NotifyClicked -> submitNotify()
    }

    /**
     * RN `Main.jsx:34-46` flips `isNotified` to `true` *before* awaiting the
     * network call (optimistic). We mirror that: the state is flipped
     * immediately, the call runs in the background, and on failure we emit
     * an Error effect so the UI can surface a snackbar (we deliberately
     * don't roll back `isNotified` since RN doesn't either — the user
     * shouldn't be able to enqueue duplicate POSTs by hammering the button).
     */
    private fun submitNotify() {
        if (_state.value.isNotified) return
        _state.update { it.copy(isNotified = true, isSending = true) }
        viewModelScope.launch {
            withContext(dispatchers.io) { userRepository.requestAccountControlNotify() }
                .onSuccess {
                    _state.update { it.copy(isSending = false) }
                    _effect.send(QrIdentityContract.Effect.Notified)
                }.onFailure {
                    _state.update { it.copy(isSending = false) }
                    _effect.send(QrIdentityContract.Effect.Error(UiText.Resource("error_send_failed")))
                }
        }
    }
}

// ─── Music Player ────────────────────────────────────────────────────────────

interface MusicPlayerContract {
    /**
     * RN parity (`QueueMenu.jsx:17-21`): the bottom-sheet tabs are presented in
     * the order UP NEXT → RELATED → LYRICS, with UP NEXT as the default — NOT
     * alphabetical. Reordered + default changed to match.
     */
    enum class Tab { Queue, Related, Lyrics }

    data class State(
        val nowPlaying: MediaTrack? = null,
        val isPlaying: Boolean = false,
        val positionMs: Long = 0,
        val activeTab: Tab = Tab.Queue,
        /** RN `PlayerContext.js:8-21` queue ref — exposed for the QueueTab. */
        val queue: ImmutableList<MediaTrack> = persistentListOf(),
        /** RN `getRelated()` returns `{ related, lyrics }` — surfaced for RelatedTab. */
        val related: ImmutableList<MediaTrack> = persistentListOf(),
        /** RN `LyricsTab.jsx:5-6` reads `lyrics.lines` from the same payload. */
        val lyrics: Lyrics? = null,
        /** RN `BottomBar` savedRef state — bookmark toggle. */
        val isSaved: Boolean = false,
    )

    sealed interface Intent {
        data object PlayPauseToggled : Intent

        data object NextClicked : Intent

        data object PreviousClicked : Intent

        data class SeekTo(
            val positionMs: Long,
        ) : Intent

        data class TabChanged(
            val tab: Tab,
        ) : Intent

        /** RN `removePlayer()` — clears the active player surface (mini bar `×`). */
        data object DismissPlayer : Intent

        /** RN `toggleSaved()` — bookmark / un-bookmark current track. */
        data object SaveToggled : Intent

        /** Tap-to-play a track from the QueueTab / RelatedTab. */
        data class TrackPicked(
            val track: MediaTrack,
        ) : Intent
    }
}

class MusicPlayerViewModel(
    private val repository: MusicRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(MusicPlayerContract.State())
    val state: StateFlow<MusicPlayerContract.State> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.nowPlaying.collect { track ->
                _state.update {
                    // Reset the bookmark indicator on track change — isSaved is local-only (no
                    // repository saved-state source yet), so it must not carry across tracks.
                    val sameTrack = it.nowPlaying?.id == track?.id
                    it.copy(nowPlaying = track, isSaved = if (sameTrack) it.isSaved else false)
                }
            }
        }
        viewModelScope.launch { repository.isPlaying.collect { playing -> _state.update { it.copy(isPlaying = playing) } } }
        viewModelScope.launch { repository.positionMs.collect { pos -> _state.update { it.copy(positionMs = pos) } } }
        viewModelScope.launch { repository.queue.collect { q: MusicQueue -> _state.update { it.copy(queue = q.items) } } }
        viewModelScope.launch { repository.related.collect { r -> _state.update { it.copy(related = r) } } }
        viewModelScope.launch { repository.lyrics.collect { l -> _state.update { it.copy(lyrics = l) } } }
    }

    fun onIntent(intent: MusicPlayerContract.Intent) = when (intent) {
        MusicPlayerContract.Intent.PlayPauseToggled -> {
            if (_state.value.isPlaying) repository.pause() else repository.resume()
        }
        MusicPlayerContract.Intent.NextClicked -> repository.next()
        MusicPlayerContract.Intent.PreviousClicked -> repository.previous()
        is MusicPlayerContract.Intent.SeekTo ->
            viewModelScope.launch {
                withContext(
                    dispatchers.io,
                ) { repository.seekTo(intent.positionMs) }
            }
        is MusicPlayerContract.Intent.TabChanged -> _state.update { it.copy(activeTab = intent.tab) }
        MusicPlayerContract.Intent.DismissPlayer -> {
            repository.stop()
            Unit
        }
        MusicPlayerContract.Intent.SaveToggled -> {
            val track = _state.value.nowPlaying
            if (track != null) {
                repository.toggleSaved(track)
                _state.update { it.copy(isSaved = !it.isSaved) }
            }
            Unit
        }
        is MusicPlayerContract.Intent.TrackPicked ->
            viewModelScope
                .launch {
                    withContext(dispatchers.io) { repository.play(intent.track) }
                }.let { Unit }
    }
}

// ─── SendBox (Compose post / DM) ─────────────────────────────────────────────
