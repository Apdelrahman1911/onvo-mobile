package me.onvo.presentation.feature.home

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.AppResult
import me.onvo.core.result.onFailure
import me.onvo.core.ui.UiText
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.repository.FeedRepository
import me.onvo.presentation.feature.home.HomeContract.*

class HomeViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val feedRepository: FeedRepository,
    private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val _effect = Channel<Effect>(Channel.BUFFERED)
    val effect: Flow<Effect> = _effect.receiveAsFlow()
    private var lastCursor: PageCursor = PageCursor.FirstPage
    private var generation = 0
    private val confirmed = linkedMapOf<String, Post>()
    private val views = QualifiedPostViews(viewModelScope, feedRepository, interactions)

    init {
        load(reset = true)
        viewModelScope.launch {
            interactions.posts.collect { cache ->
                if (cache.isEmpty()) {
                    if (_state.value.posts.isNotEmpty()) { generation++; confirmed.clear(); views.clear(); _state.value = State() }
                } else {
                    confirmed.keys.toList().forEach { id -> cache[id]?.let { confirmed[id] = it } ?: confirmed.remove(id) }
                    _state.update { s ->
                    val rows = s.posts.mapNotNull { cache[it.id] }
                    if (rows == s.posts) s else s.copy(posts = rows.toPersistentList())
                    }
                }
            }
        }
        viewModelScope.launch {
            var initial = true
            var session = interactions.sessionVersion
            interactions.relationshipRevision.collect {
                if (initial) initial = false
                else if (session == interactions.sessionVersion) load(reset = true, refreshing = true)
                else {
                    session = interactions.sessionVersion
                    generation++; confirmed.clear(); views.clear(); _state.value = State()
                }
            }
        }
        viewModelScope.launch {
            interactions.publications.collect { post ->
                if (post.isRoot) {
                    confirmed.remove(post.id); confirmed[post.id] = post
                    if (confirmed.size > 20) confirmed.remove(confirmed.keys.first())
                    _state.update { it.copy(posts = (listOf(post) + it.posts.filterNot { row -> row.id == post.id }).toPersistentList()) }
                }
            }
        }
    }

    fun onIntent(intent: Intent) {
        when (intent) {
            Intent.Refresh -> load(reset = true, refreshing = true)
            Intent.LoadMore -> load(reset = false)
            is Intent.VisiblePosts -> views.visible(intent.ids)
            is Intent.PostClicked -> sendEffect(Effect.NavigateToPostDetails(intent.postId))
            is Intent.AuthorClicked -> sendEffect(Effect.NavigateToProfile(intent.userId))
            is Intent.LikeToggled -> viewModelScope.launch { interactions.toggleLike(intent.postId).onFailure { error() } }
            is Intent.BookmarkToggled -> viewModelScope.launch { interactions.toggleBookmark(intent.postId).onFailure { error() } }
            is Intent.RepostToggled -> viewModelScope.launch { interactions.toggleRepost(intent.postId).onFailure { error() } }
            is Intent.ShareClicked -> sendEffect(Effect.ShowShareSheet(interactions.posts.value[intent.postId]?.threadId ?: intent.postId))
            Intent.ComposeClicked -> sendEffect(Effect.NavigateToCompose)
        }
    }

    private fun load(reset: Boolean, refreshing: Boolean = false) {
        val snapshot = _state.value
        if (!reset && (!snapshot.hasMore || snapshot.isLoading || snapshot.isRefreshing || snapshot.isLoadingMore)) return
        val request = if (reset) ++generation else generation
        val session = interactions.sessionVersion
        val cursor = if (reset) PageCursor.FirstPage else lastCursor
        _state.update { it.copy(isLoading = reset && !refreshing, isRefreshing = reset && refreshing,
            isLoadingMore = !reset, error = null) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { feedRepository.fetchTimeline(cursor, refresh = refreshing) }
            if (request != generation || session != interactions.sessionVersion) return@launch
            when (result) {
                is AppResult.Success -> {
                    val page = result.value
                    val items = page.items.filter { it.isRoot }.distinctBy { it.id }
                    interactions.seed(items + items.flatMap { it.replies }, session)
                    val advanced = page.nextCursor != null && page.nextCursor != cursor
                    lastCursor = page.nextCursor ?: lastCursor
                    _state.update { current ->
                        val rows = (if (reset) confirmed.values.toList().asReversed() + items else current.posts + items).distinctBy { it.id }
                        current.copy(posts = rows.toPersistentList(), isLoading = false, isRefreshing = false, isLoadingMore = false,
                            hasMore = page.hasMore && advanced && (reset || rows.size > current.posts.size),
                            isTrending = if (reset) page.feedSource?.name == "Trending" else current.isTrending)
                    }
                }
                is AppResult.Failure -> _state.update { it.copy(isLoading = false, isRefreshing = false, isLoadingMore = false, error = UiText.Resource("error_generic")) }
            }
        }
    }

    private fun error() = sendEffect(Effect.ShowError(UiText.Resource("error_generic")))
    private fun sendEffect(effect: Effect) { viewModelScope.launch { _effect.send(effect) } }
}
