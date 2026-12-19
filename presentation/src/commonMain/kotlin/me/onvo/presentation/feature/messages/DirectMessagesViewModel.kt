package me.onvo.presentation.feature.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.AppResult
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.messaging.Message
import me.onvo.domain.repository.DirectConversation
import me.onvo.domain.repository.DirectMessagesRepository

/** A navigation entry owns either the conversation list or one peer's messages. */
class DirectMessagesViewModel(
    private val repository: DirectMessagesRepository,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    data class State(
        val conversations: List<DirectConversation> = emptyList(),
        val messages: List<Message> = emptyList(),
        val loading: Boolean = false,
        val more: Boolean = false,
        val loadFailed: Boolean = false,
        val draft: String = "",
        val sending: Boolean = false,
        val sendFailed: Boolean = false,
        val sent: Int = 0,
    )

    private val mutable = MutableStateFlow(State())
    val state = mutable.asStateFlow()
    private var peer: String? = null
    private var next: PageCursor? = null
    private var loading: Job? = null
    private var generation = 0

    fun open(peerId: String? = null) {
        if (peer != peerId) {
            peer = peerId
            mutable.value = State()
        }
        load()
    }

    fun load(older: Boolean = false) {
        if (older && (next == null || state.value.loading)) return
        val cursor = if (older) next ?: return else PageCursor.FirstPage
        val id = peer
        val request = ++generation
        loading?.cancel()
        if (!older) next = null
        mutable.update { it.copy(loading = true, loadFailed = false) }
        loading = viewModelScope.launch {
            if (id == null) {
                val result = withContext(dispatchers.io) { repository.conversations(cursor) }
                if (request != generation) return@launch
                when (result) {
                    is AppResult.Failure -> failed()
                    is AppResult.Success -> finish(result.value, cursor) { state ->
                        val rows = if (older) state.conversations + result.value.items else result.value.items
                        state.copy(conversations = rows.distinctBy { it.userId })
                    }
                }
            } else {
                val result = withContext(dispatchers.io) { repository.fetchConversation(id, cursor) }
                if (request != generation) return@launch
                when (result) {
                    is AppResult.Failure -> failed()
                    is AppResult.Success -> {
                        finish(result.value, cursor) { state ->
                            val rows = if (older) state.messages + result.value.items else result.value.items
                            state.copy(messages = rows.distinctBy { it.id })
                        }
                        if (!older && result.value.items.any { !it.isFromMe }) {
                            withContext(dispatchers.io) { repository.readConversation(id) }
                        }
                    }
                }
            }
        }
    }

    private fun finish(page: PagedResult<*>, cursor: PageCursor, merge: (State) -> State) {
        next = page.nextCursor?.takeIf { page.hasMore && it != cursor }
        mutable.update { merge(it).copy(loading = false, more = next != null) }
    }

    private fun failed() = mutable.update { it.copy(loading = false, more = next != null, loadFailed = true) }

    fun edit(text: String) {
        if (text.length <= 5000 && !state.value.sending) mutable.update { it.copy(draft = text, sendFailed = false) }
    }

    fun send() {
        val id = peer ?: return
        val text = state.value.draft.trim()
        if (text.isEmpty() || state.value.sending) return
        mutable.update { it.copy(sending = true, sendFailed = false) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { repository.sendPrivateMessage(id, text) }
            if (peer != id) return@launch
            if (result is AppResult.Success) {
                mutable.update { it.copy(draft = "", sending = false, sent = it.sent + 1) }
                load()
            } else mutable.update { it.copy(sending = false, sendFailed = true) }
        }
    }
}
