package me.onvo.presentation.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.AppResult
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.core.ui.UiText
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.SearchRepository

interface SearchContract {
    /**
     * RN parity (`screens/tabs/SearchScreen.jsx:60-86`): RN keeps a single
     * `data` array that's empty until the user types 1+ char — there is NO
     * "suggested users" panel. Closed by task #115; the previous `suggested`
     * field + the `loadSuggested()` flow were removed along with the panel
     * in `SearchRoot.kt`.
     */
    data class State(
        val query: String = "",
        val results: ImmutableList<User> = persistentListOf(),
        val isLoading: Boolean = false,
        val error: UiText? = null,
        val pendingFollowIds: Set<String> = emptySet(),
    )

    sealed interface Intent {
        data class QueryChanged(
            val query: String,
        ) : Intent

        data class UserClicked(
            val userId: String,
        ) : Intent

        /** Follow / unfollow a search result (RN `SearchList.jsx` Follow button). */
        data class FollowToggled(
            val userId: String,
        ) : Intent
    }

    sealed interface Effect {
        data object FollowFailed : Effect
        data object FollowUpdated : Effect

        data class NavigateToProfile(
            val userId: String,
        ) : Effect
    }
}

class SearchViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: SearchRepository,
    private val userRepository: me.onvo.domain.repository.UserRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state =
        MutableStateFlow(
            SearchContract.State(query = savedStateHandle.get<String>(KEY_QUERY).orEmpty()),
        )
    val state: StateFlow<SearchContract.State> = _state.asStateFlow()

    private val _effect = Channel<SearchContract.Effect>(Channel.BUFFERED)
    val effect: Flow<SearchContract.Effect> = _effect.receiveAsFlow()

    private var searchJob: Job? = null
    private var searchVersion = 0
    private var followVersion = 0L
    private val confirmedFollows = mutableMapOf<String, Pair<Long, me.onvo.domain.repository.FollowState>>()

    fun onIntent(intent: SearchContract.Intent) {
        when (intent) {
            is SearchContract.Intent.QueryChanged -> {
                savedStateHandle[KEY_QUERY] = intent.query
                _state.update { it.copy(query = intent.query) }
                debounceSearch(intent.query)
            }
            is SearchContract.Intent.UserClicked ->
                viewModelScope.launch {
                    _effect.send(SearchContract.Effect.NavigateToProfile(intent.userId))
                }
            is SearchContract.Intent.FollowToggled -> toggleFollow(intent.userId)
        }
    }

    private fun toggleFollow(userId: String) {
        val current = _state.value
        if (userId in current.pendingFollowIds) return
        val target = current.results.firstOrNull { it.id == userId } ?: return
        val newFollowing = !target.isFollowing && !target.followRequested
        _state.update { it.copy(pendingFollowIds = it.pendingFollowIds + userId) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) {
                if (newFollowing) userRepository.follow(userId) else userRepository.unfollow(userId)
            }
            if (result is AppResult.Success) {
                confirmedFollows[userId] = ++followVersion to result.value
                _state.update { currentState -> currentState.copy(
                    results = currentState.results.map {
                        if (it.id == userId) it.copy(isFollowing = result.value.following, followRequested = result.value.requested) else it
                    }.toPersistentList(),
                ) }
                _effect.send(SearchContract.Effect.FollowUpdated)
            } else {
                // The confirmed state and row ordering were never changed, so failure needs no
                // speculative rollback and the same button remains available to retry.
                _effect.send(SearchContract.Effect.FollowFailed)
            }
            _state.update { it.copy(pendingFollowIds = it.pendingFollowIds - userId) }
        }
    }

    private fun debounceSearch(query: String) {
        searchJob?.cancel()
        val request = ++searchVersion
        _state.update { it.copy(error = null) }
        if (query.length < 2) {
            _state.update { it.copy(results = persistentListOf(), isLoading = false) }
            return
        }
        searchJob =
            viewModelScope.launch {
                delay(DEBOUNCE_MS)
                if (request != searchVersion) return@launch
                _state.update { it.copy(isLoading = true) }
                val relationshipsAtStart = followVersion
                withContext(dispatchers.io) { repository.searchUsers(query) }
                    // Dedupe by id: duplicate keys crash the keyed results list on measure/scroll.
                    .onSuccess { users ->
                        if (request != searchVersion) return@onSuccess
                        _state.update { current ->
                            current.copy(results = users.distinctBy { it.id }.map { user ->
                                // A response requested before Follow completed must not undo that
                                // confirmed action. Later searches can read fresh server state.
                                confirmedFollows[user.id]?.takeIf { it.first > relationshipsAtStart }
                                    ?.let { user.copy(isFollowing = it.second.following, followRequested = it.second.requested) } ?: user
                            }.toPersistentList(), isLoading = false, error = null)
                        }
                    }.onFailure {
                        if (request == searchVersion) _state.update { s -> s.copy(isLoading = false, error = UiText.Resource("error_generic")) }
                    }
            }
    }

    companion object {
        private const val KEY_QUERY = "search.query"

        // RN parity (`SearchScreen.jsx:32`): debounce is 200ms, not 300.
        private const val DEBOUNCE_MS = 200L
    }
}
