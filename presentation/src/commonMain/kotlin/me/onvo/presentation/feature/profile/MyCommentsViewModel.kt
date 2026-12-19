package me.onvo.presentation.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.repository.FeedRepository

data class MyCommentsState(val items: ImmutableList<Post> = persistentListOf(), val loading: Boolean = false,
    val loaded: Boolean = false, val hasMore: Boolean = false, val error: Boolean = false)

class MyCommentsViewModel(private val repository: FeedRepository, private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider) : ViewModel() {
    private val _state = MutableStateFlow(MyCommentsState())
    val state = _state.asStateFlow()
    private var job: Job? = null
    private var revision = 0
    private var cursor: PageCursor = PageCursor.FirstPage
    private var failedMore = false
    private var loadedRevision = -1L

    fun resume() {
        if (!state.value.loading && (!state.value.loaded || loadedRevision != interactions.revision.value)) load()
    }

    fun load(more: Boolean = false) {
        if (more && (state.value.loading || !state.value.hasMore)) return
        job?.cancel()
        val request = ++revision
        val session = interactions.sessionVersion
        val dataRevision = interactions.revision.value
        val requestedCursor = if (more) cursor else PageCursor.FirstPage
        failedMore = more
        _state.value = state.value.copy(loading = true, error = false)
        job = viewModelScope.launch {
            withContext(dispatchers.io) { repository.fetchOwnComments(requestedCursor) }
                .onSuccess { page ->
                    if (request != revision || session != interactions.sessionVersion) return@onSuccess
                    val rows = ((if (more) state.value.items else emptyList()) + page.items).distinctBy { it.id }.toPersistentList()
                    interactions.seed(page.items, session)
                    _state.value = MyCommentsState(rows, loaded = true, hasMore = page.hasMore && page.nextCursor != null && page.nextCursor != requestedCursor)
                    loadedRevision = dataRevision
                    cursor = page.nextCursor ?: PageCursor.FirstPage
                }.onFailure {
                    if (request == revision && session == interactions.sessionVersion) _state.value = state.value.copy(loading = false, error = true)
                }
        }
    }
    fun retry() = load(failedMore)
}
