package me.onvo.presentation.feature.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.media.DownloadedMedia
import me.onvo.domain.repository.MediaRepository

/** A preview never retains bytes, an error, or a late decode across attachment/account changes. */
data class AttachmentImageKey(val messageId: String?, val url: String, val session: Long)
enum class AttachmentImagePhase { Loading, Decoding, Ready, Failed }
data class AttachmentImageState(
    val key: AttachmentImageKey? = null,
    val request: Long = 0,
    val phase: AttachmentImagePhase = AttachmentImagePhase.Loading,
    val image: DownloadedMedia? = null,
    val unavailable: Boolean = false,
)

class AttachmentImageLoader(
    private val repository: MediaRepository,
    private val scope: CoroutineScope,
    private val dispatchers: DispatcherProvider,
    private val currentSession: () -> Long,
    private val timeoutMillis: Long = 30_000,
) {
    private val mutableState = MutableStateFlow(AttachmentImageState())
    val state = mutableState.asStateFlow()
    private var download: Job? = null
    private var deadline: Job? = null
    private var closed = false

    fun select(key: AttachmentImageKey) {
        if (closed || state.value.key == key) return
        start(key)
    }

    fun retry() {
        val current = state.value
        if (!closed && current.phase == AttachmentImagePhase.Failed) current.key?.let(::start)
    }

    private fun start(key: AttachmentImageKey) {
        download?.cancel(); deadline?.cancel()
        val request = state.value.request + 1
        mutableState.value = AttachmentImageState(key = key, request = request)
        if (currentSession() != key.session || (key.messageId == null && key.url.isBlank())) {
            mutableState.value = state.value.copy(phase = AttachmentImagePhase.Failed, unavailable = true)
            return
        }
        // Mirrors the API's 30-second request budget and also bounds public URL/decode loading.
        deadline = scope.launch { delay(timeoutMillis); imageFailed(request) }
        val id = key.messageId ?: return // Coil reports completion for public previews.
        download = scope.launch {
            try {
                val result = withContext(dispatchers.io) { repository.downloadImage(id) }
                if (!accepts(request) || state.value.phase != AttachmentImagePhase.Loading) return@launch
                when (result) {
                    is AppResult.Success -> mutableState.value = state.value.copy(phase = AttachmentImagePhase.Decoding, image = result.value)
                    is AppResult.Failure -> imageFailed(request, (result.error as? me.onvo.core.error.AppError.Network.ClientError)?.statusCode in listOf(403, 404, 410))
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { imageFailed(request) }
        }
    }

    /** Returns false when a callback belongs to a recycled row or a prior retry/account. */
    fun imageDecoded(request: Long): Boolean {
        if (!accepts(request) || state.value.phase == AttachmentImagePhase.Failed) return false
        deadline?.cancel()
        mutableState.value = state.value.copy(phase = AttachmentImagePhase.Ready)
        return true
    }

    fun imageFailed(request: Long, unavailable: Boolean = false) {
        if (!accepts(request)) return
        mutableState.value = state.value.copy(phase = AttachmentImagePhase.Failed, image = null, unavailable = unavailable)
        deadline?.cancel(); download?.cancel()
    }

    private fun accepts(request: Long) = !closed && state.value.request == request &&
        state.value.key?.session == currentSession()

    fun close() {
        closed = true
        download?.cancel(); deadline?.cancel()
        mutableState.value = state.value.copy(image = null)
    }
}
