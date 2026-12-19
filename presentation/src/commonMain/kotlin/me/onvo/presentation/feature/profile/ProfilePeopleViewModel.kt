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
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.UserRepository

data class PeoplePage(
    val rows: ImmutableList<User> = persistentListOf(),
    val cursor: PageCursor? = null,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val hasMore: Boolean = false,
    val error: Boolean = false,
    val failedMore: Boolean = false,
)

data class ProfilePeopleState(
    val following: Boolean = false,
    val followers: PeoplePage = PeoplePage(),
    val followees: PeoplePage = PeoplePage(),
) {
    val page: PeoplePage get() = if (following) followees else followers
}

class ProfilePeopleViewModel(private val repository: UserRepository, private val dispatchers: DispatcherProvider) : ViewModel() {
    private val _state = MutableStateFlow(ProfilePeopleState())
    val state = _state.asStateFlow()
    private var userId = ""
    private var generation = 0
    private val requests = mutableMapOf<Boolean, Int>()
    private val jobs = mutableMapOf<Boolean, Job>()

    fun open(id: String, following: Boolean) {
        if (id == userId) return
        jobs.values.forEach { it.cancel() }; jobs.clear(); requests.clear()
        generation++; userId = id
        _state.value = ProfilePeopleState(following = following)
        load()
    }

    fun select(following: Boolean) {
        _state.value = _state.value.copy(following = following)
        if (!page(following).loaded && !page(following).loading) load()
    }

    fun retry() = load(more = state.value.page.failedMore)
    fun refresh() = load()
    fun more() { if (!state.value.page.error) load(more = true) }

    private fun page(following: Boolean) = if (following) _state.value.followees else _state.value.followers
    private fun set(following: Boolean, page: PeoplePage) {
        _state.value = if (following) _state.value.copy(followees = page) else _state.value.copy(followers = page)
    }

    private fun load(more: Boolean = false) {
        if (userId.isBlank()) return
        val following = state.value.following
        val current = page(following)
        if (more && (current.loading || !current.hasMore)) return
        jobs[following]?.cancel()
        val request = (requests[following] ?: 0) + 1
        requests[following] = request
        val identity = generation
        val id = userId
        val cursor = if (more) current.cursor ?: return else PageCursor.FirstPage
        set(following, current.copy(loading = true, error = false, failedMore = false))
        jobs[following] = viewModelScope.launch {
            withContext(dispatchers.io) {
                if (following) repository.fetchFollowing(id, cursor) else repository.fetchFollowers(id, cursor)
            }.onSuccess { result ->
                if (identity != generation || requests[following] != request) return@onSuccess
                val rows = ((if (more) page(following).rows else emptyList()) + result.items).distinctBy { it.id }.toPersistentList()
                set(following, PeoplePage(rows, result.nextCursor, loaded = true,
                    hasMore = result.hasMore && result.nextCursor != null && result.nextCursor != cursor))
            }.onFailure {
                if (identity == generation && requests[following] == request) set(following, page(following).copy(loading = false, error = true, failedMore = more))
            }
        }
    }
}
