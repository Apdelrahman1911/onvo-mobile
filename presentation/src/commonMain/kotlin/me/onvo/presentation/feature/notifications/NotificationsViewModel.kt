package me.onvo.presentation.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.core.ui.UiText
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.notifications.AppNotification
import me.onvo.domain.feature.notifications.NotificationDestination
import me.onvo.domain.repository.NotificationFilter
import me.onvo.domain.repository.NotificationsRepository

interface NotificationsContract {
    data class State(
        val filter: NotificationFilter = NotificationFilter.All,
        val items: ImmutableList<AppNotification> = persistentListOf(),
        val isLoading: Boolean = false,
        val isRefreshing: Boolean = false,
        val isLoadingMore: Boolean = false,
        val hasMore: Boolean = false,
        val error: UiText? = null,
        val pendingReads: Set<String> = emptySet(),
    )
    sealed interface Intent {
        data class SelectFilter(val filter: NotificationFilter) : Intent
        data object Refresh : Intent
        data object LoadMore : Intent
        data object Retry : Intent
        data class ItemClicked(val notification: AppNotification) : Intent
        data class MarkRead(val id: String) : Intent
        data class Remove(val id: String) : Intent
        data class Mute(val id: String) : Intent
    }
    sealed interface Effect {
        data class Open(val destination: NotificationDestination) : Effect
        data object ReadFailed : Effect
        data object ActionFailed : Effect
        data object Muted : Effect
    }
}

class NotificationsViewModel(
    private val repository: NotificationsRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(NotificationsContract.State())
    val state: StateFlow<NotificationsContract.State> = _state.asStateFlow()
    private val _effect = Channel<NotificationsContract.Effect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()
    private var loadJob: Job? = null
    private var generation = 0
    private var cursor: PageCursor? = null
    private var failedAppend = false
    // Only the acknowledged activity revision is read; a newer grouped event stays unread.
    private val acknowledgedReads = mutableMapOf<String, kotlin.time.Instant>()

    private val removed = mutableSetOf<String>()
    private val changing = mutableSetOf<String>()

    init { load(initial = true) }

    fun onIntent(intent: NotificationsContract.Intent) {
        when (intent) {
            is NotificationsContract.Intent.SelectFilter -> {
                if (intent.filter == state.value.filter) return
                cursor = null
                failedAppend = false
                _state.update { NotificationsContract.State(filter = intent.filter, pendingReads = it.pendingReads) }
                load(initial = true)
            }
            NotificationsContract.Intent.Refresh -> load()
            NotificationsContract.Intent.LoadMore -> load(append = true)
            NotificationsContract.Intent.Retry -> load(append = failedAppend)
            is NotificationsContract.Intent.ItemClicked -> {
                val n = state.value.items.firstOrNull { it.id == intent.notification.id } ?: return
                val target = n.destination ?: return
                if (n.id in state.value.pendingReads) return
                _effect.trySend(NotificationsContract.Effect.Open(target))
                markRead(n)
            }
            is NotificationsContract.Intent.Remove -> change(intent.id, mute = false)
            is NotificationsContract.Intent.Mute -> change(intent.id, mute = true)
            is NotificationsContract.Intent.MarkRead -> state.value.items.firstOrNull { it.id == intent.id }?.let(::markRead)
        }
    }

    private fun change(id: String, mute: Boolean) {
        val item = state.value.items.find { it.id == id } ?: return
        val target = (item.destination as? NotificationDestination.Post)?.postId
        if ((mute && target == null) || !changing.add(id)) return
        viewModelScope.launch {
            try {
                withContext(dispatchers.io) {
                    if (mute) repository.muteSource(requireNotNull(target)) else repository.remove(id)
                }.onSuccess {
                    if (mute) _effect.trySend(NotificationsContract.Effect.Muted)
                    else {
                        removed += id
                        _state.update { state -> state.copy(items = state.items.filterNot { it.id == id }.toPersistentList()) }
                    }
                }.onFailure { _effect.trySend(NotificationsContract.Effect.ActionFailed) }
            } finally { changing.remove(id) }
        }
    }

    private fun load(initial: Boolean = false, append: Boolean = false) {
        if (state.value.isLoading || state.value.isRefreshing || (append && state.value.isLoadingMore)) return
        if (append && (!state.value.hasMore || cursor == null)) return
        // Refresh supersedes pagination and rejects even non-cooperative stale results.
        loadJob?.cancel()
        val request = ++generation
        val filter = state.value.filter
        val requestCursor = if (append) cursor!! else PageCursor.Offset()
        _state.update { it.copy(isLoading = initial, isRefreshing = !initial && !append, isLoadingMore = append, error = null) }
        loadJob = viewModelScope.launch {
            try {
                withContext(dispatchers.io) { repository.fetch(requestCursor, filter) }
                    .onSuccess { page ->
                        if (request != generation) return@onSuccess
                        cursor = page.nextCursor
                        failedAppend = false
                        _state.update { old ->
                            val incoming = page.items.filterNot { it.id in removed }.map { n ->
                                if (acknowledgedReads[n.id] == n.updatedAt) n.copy(isRead = true) else n
                            }
                            old.copy(items = ((if (append) old.items else emptyList()) + incoming)
                                .distinctBy { it.id }.toPersistentList(), hasMore = page.hasMore && cursor != null && cursor != requestCursor)
                        }
                    }.onFailure { if (request == generation) fail(append) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (request == generation) fail(append)
            } finally {
                if (request == generation) _state.update { it.copy(isLoading = false, isRefreshing = false, isLoadingMore = false) }
            }
        }
    }

    private fun fail(append: Boolean) {
        failedAppend = append
        _state.update { it.copy(error = UiText.Resource("error_generic")) }
    }

    private fun markRead(n: AppNotification) {
        if (n.isRead || n.id in state.value.pendingReads) return
        _state.update { it.copy(pendingReads = it.pendingReads + n.id) }
        viewModelScope.launch {
            try {
                withContext(dispatchers.io) { repository.markRead(n.id, n.updatedAt.toString()) }
                    .onSuccess {
                        acknowledgedReads[n.id] = n.updatedAt
                        _state.update { state -> state.copy(items = state.items.map {
                            if (it.id == n.id && it.updatedAt == n.updatedAt) it.copy(isRead = true) else it
                        }.toPersistentList()) }
                    }.onFailure { _effect.trySend(NotificationsContract.Effect.ReadFailed) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _effect.trySend(NotificationsContract.Effect.ReadFailed)
            } finally {
                _state.update { it.copy(pendingReads = it.pendingReads - n.id) }
            }
        }
    }
}
