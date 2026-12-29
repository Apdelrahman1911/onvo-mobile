package me.onvo.feature.studio.chat

import androidx.compose.runtime.Immutable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.build.BuildAiModel
import me.onvo.domain.build.MindwireAgentInfo
import me.onvo.domain.build.MindwireAttachment
import me.onvo.domain.build.MindwireChatClient
import me.onvo.domain.build.MindwireEvent
import me.onvo.domain.build.MindwireInteraction
import me.onvo.domain.build.MindwireInteractionReply
import me.onvo.domain.build.MindwireMessage
import me.onvo.domain.build.MindwirePart
import me.onvo.domain.build.MindwireRun
import me.onvo.domain.build.MindwireToolCall
import me.onvo.domain.build.MindwireTurnOptions
import me.onvo.domain.build.MindwireUserInput

/** Staged local image waiting to be sent with the next chat message. */
@Immutable
data class PendingChatPhoto(
    val id: String,
    val name: String,
    val mime: String,
    val bytes: ByteArray,
)

@Immutable
data class MindwireChatState(
    val sessionId: String,
    val agentInfo: MindwireAgentInfo? = null,
    val models: ImmutableList<BuildAiModel> = persistentListOf(),
    val selectedModelId: String? = null,
    val selectedEffort: String? = null,
    val fastMode: Boolean? = null,
    val messages: ImmutableList<MindwireMessage> = persistentListOf(),
    val hasMore: Boolean = false,
    val nextBefore: String? = null,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isSubmitting: Boolean = false,
    val activeRun: MindwireRun? = null,
    /** Live streaming parts of the currently active assistant turn. */
    val liveParts: ImmutableList<MindwirePart> = persistentListOf(),
    val queuedInputs: ImmutableList<MindwireUserInput> = persistentListOf(),
    val statusMessage: String? = null,
    val isReconnecting: Boolean = false,
    val draft: String = "",
    val photos: ImmutableList<PendingChatPhoto> = persistentListOf(),
    val error: String? = null,
    val lastAppError: AppError? = null,
) {
    val isRunning: Boolean get() = activeRun?.isActive == true

    val pendingPrompts: List<MindwireInteraction>
        get() =
            liveParts
                .filterIsInstance<MindwirePart.Prompt>()
                .map { it.interaction }
                .filter { it.status == MindwireInteraction.Status.Pending }

    val selectedModel: BuildAiModel?
        get() = models.firstOrNull { it.id == selectedModelId } ?: models.firstOrNull { it.isDefault } ?: models.firstOrNull()

    val canSend: Boolean
        get() = (draft.isNotBlank() || photos.isNotEmpty()) && !isSubmitting

    val canSwitchModelLive: Boolean get() = agentInfo?.capabilities?.setModel == true
}

/**
 * Native KMP MindWire chat session controller.
 *
 * Manages:
 * - Initial connection (`agent`, `models`, paged `chats/{id}/messages`, `chats/{id}/run`)
 * - Live run recovery (`runs/{runId}/snapshot` + SSE `runs/{runId}/stream?after={seq}` with auto-reconnect)
 * - Delta folding into ordered [MindwirePart]s (text, thinking, tool calls, diffs, interactive prompts, compaction)
 * - Attachment upload (`PUT chats/{id}/attachments/{hex32}`), turn submission (`POST turns`), mid-run queued input,
 *   interactive prompt responses (`POST runs/{runId}/respond`), live model switching (`POST runs/{runId}/set-model`),
 *   and cancellation (`POST runs/{runId}/cancel`).
 */
class MindwireChatController(
    val sessionId: String,
    private val client: MindwireChatClient,
    private val scope: CoroutineScope,
    private val onEvent: (MindwireEvent) -> Unit = {},
) {
    private val _state = MutableStateFlow(MindwireChatState(sessionId = sessionId))
    val state: StateFlow<MindwireChatState> = _state.asStateFlow()

    private var streamJob: Job? = null
    private var lastSequence: Long = 0L
    private var connected: Boolean = false

    val isRunning: Boolean get() = _state.value.isRunning
    val isSubmitting: Boolean get() = _state.value.isSubmitting
    val isLoading: Boolean get() = _state.value.isLoading
    val draft: String get() = _state.value.draft
    val pendingPromptCount: Int get() = _state.value.pendingPrompts.size
    val needsReconnect: Boolean get() = _state.value.isRunning && (streamJob?.isActive != true)

    fun updateDraft(text: String) {
        _state.update { it.copy(draft = text) }
    }

    @OptIn(ExperimentalUuidApi::class)
    fun addPhoto(
        bytes: ByteArray,
        name: String = "photo.jpg",
        mime: String = "image/jpeg",
    ) {
        _state.update { s ->
            if (s.photos.size >= MAX_PHOTOS) return@update s
            s.copy(photos = (s.photos + PendingChatPhoto(Uuid.random().toString(), name, mime, bytes)).toImmutableList())
        }
    }

    fun removePhoto(id: String) {
        _state.update { s -> s.copy(photos = s.photos.filterNot { it.id == id }.toImmutableList()) }
    }

    fun clearError() {
        _state.update { it.copy(error = null, lastAppError = null) }
    }

    fun selectModel(modelId: String) {
        val model = _state.value.models.firstOrNull { it.id == modelId }
        _state.update {
            it.copy(
                selectedModelId = modelId,
                selectedEffort = model?.defaultReasoningEffort ?: it.selectedEffort,
                fastMode = if (model?.fast == false) false else it.fastMode,
            )
        }
        val active = _state.value.activeRun
        if (active != null && active.isActive && _state.value.canSwitchModelLive) {
            scope.launch { client.setModel(sessionId, active.id, modelId) }
        }
    }

    fun selectEffort(effort: String?) {
        _state.update { it.copy(selectedEffort = effort) }
    }

    fun toggleFastMode(enabled: Boolean) {
        _state.update { it.copy(fastMode = enabled) }
    }

    /** Connects or reconnects to the MindWire chat, loading history, models, and any running turn. */
    suspend fun connect() {
        if (_state.value.isLoading) return
        _state.update { it.copy(isLoading = !connected, error = null, lastAppError = null) }
        val infoResult = client.agentInfo(sessionId)
        val info = (infoResult as? AppResult.Success)?.value
        val models =
            if (info?.capabilities?.models != false) {
                (client.models(sessionId) as? AppResult.Success)?.value.orEmpty()
            } else {
                emptyList()
            }
        val defaultModel = models.firstOrNull { it.isDefault } ?: models.firstOrNull()
        _state.update { current ->
            current.copy(
                agentInfo = info ?: current.agentInfo,
                models = if (models.isNotEmpty()) models.toImmutableList() else current.models,
                selectedModelId = current.selectedModelId ?: defaultModel?.id,
                selectedEffort = current.selectedEffort ?: defaultModel?.defaultReasoningEffort,
            )
        }

        when (val history = client.messages(sessionId)) {
            is AppResult.Success -> {
                connected = true
                _state.update {
                    it.copy(
                        messages = history.value.messages,
                        hasMore = history.value.hasMore,
                        nextBefore = history.value.before,
                        isLoading = false,
                    )
                }
            }
            is AppResult.Failure -> {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = history.error.refusal?.message ?: "Could not connect to build chat",
                        lastAppError = history.error,
                    )
                }
                return
            }
        }

        when (val runResult = client.activeRun(sessionId)) {
            is AppResult.Success -> {
                val run = runResult.value
                if (run != null && run.isActive) {
                    attachToRun(run)
                } else {
                    _state.update { it.copy(activeRun = null, liveParts = persistentListOf(), queuedInputs = persistentListOf()) }
                }
            }
            is AppResult.Failure -> Unit
        }
    }

    suspend fun loadOlder() {
        val before = _state.value.nextBefore ?: return
        if (!_state.value.hasMore || _state.value.isLoadingMore) return
        _state.update { it.copy(isLoadingMore = true) }
        when (val page = client.messages(sessionId, before = before)) {
            is AppResult.Success -> {
                _state.update { current ->
                    val existingIds = current.messages.mapTo(HashSet()) { it.id }
                    val older = page.value.messages.filterNot { it.id in existingIds }
                    current.copy(
                        messages = (older + current.messages).toImmutableList(),
                        hasMore = page.value.hasMore,
                        nextBefore = page.value.before,
                        isLoadingMore = false,
                    )
                }
            }
            is AppResult.Failure -> _state.update { it.copy(isLoadingMore = false) }
        }
    }

    /** Sends either the current draft or an explicit message + optional photos. */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun send(
        explicitText: String? = null,
        explicitPhotos: List<PendingChatPhoto>? = null,
    ): Boolean {
        val current = _state.value
        val text = (explicitText ?: current.draft).trim()
        val photos = explicitPhotos ?: current.photos
        if (text.isEmpty() && photos.isEmpty()) return false
        if (current.isSubmitting) return false

        val requestId = Uuid.random().toString()
        val isExplicit = explicitText != null
        _state.update {
            it.copy(
                isSubmitting = true,
                error = null,
                lastAppError = null,
                draft = if (isExplicit) it.draft else "",
                photos = if (isExplicit) it.photos else persistentListOf(),
            )
        }

        val uploaded = mutableListOf<MindwireAttachment>()
        for (photo in photos) {
            val hex32 = Uuid.random().toString().replace("-", "").lowercase()
            when (val up = client.uploadAttachment(sessionId, hex32, photo.name, photo.mime, photo.bytes)) {
                is AppResult.Success -> uploaded += up.value
                is AppResult.Failure -> {
                    _state.update {
                        it.copy(
                            isSubmitting = false,
                            draft = if (isExplicit) it.draft else text,
                            photos = if (isExplicit) it.photos else photos.toImmutableList(),
                            error = up.error.refusal?.message ?: "Could not upload image",
                            lastAppError = up.error,
                        )
                    }
                    return false
                }
            }
        }

        val active = _state.value.activeRun
        val result =
            if (active != null && active.isActive) {
                client.sendInput(sessionId, active.id, text, requestId, uploaded)
            } else {
                val opts =
                    MindwireTurnOptions(
                        model = current.selectedModelId,
                        reasoningEffort = current.selectedEffort,
                        fast = current.fastMode,
                        attachments = uploaded,
                    )
                client.startTurn(sessionId, text, requestId, queueIfRunning = true, options = opts)
            }

        return when (result) {
            is AppResult.Success -> {
                val run = result.value
                val optimisticUser =
                    MindwireMessage(
                        id = "local-$requestId",
                        role = MindwireMessage.Role.User,
                        text = text,
                        parts = if (text.isNotEmpty()) persistentListOf(MindwirePart.Text("local-$requestId-t", text)) else persistentListOf(),
                        attachments = uploaded.toImmutableList(),
                    )
                _state.update { s ->
                    if (active != null && active.isActive) {
                        s.copy(
                            isSubmitting = false,
                            activeRun = run,
                            queuedInputs = run.inputs.ifEmpty { (s.queuedInputs + MindwireUserInput(requestId, text, "queued", uploaded.toImmutableList())).toImmutableList() },
                        )
                    } else {
                        s.copy(
                            isSubmitting = false,
                            messages = (s.messages + optimisticUser).toImmutableList(),
                            activeRun = run,
                            liveParts = persistentListOf(),
                        )
                    }
                }
                if (active == null || !active.isActive) {
                    attachToRun(run)
                }
                true
            }
            is AppResult.Failure -> {
                _state.update {
                    it.copy(
                        isSubmitting = false,
                        draft = if (isExplicit) it.draft else text,
                        photos = if (isExplicit) it.photos else photos.toImmutableList(),
                        error = result.error.refusal?.message ?: "Message could not be sent",
                        lastAppError = result.error,
                    )
                }
                false
            }
        }
    }

    suspend fun respond(reply: MindwireInteractionReply): Boolean {
        val runId = _state.value.activeRun?.id ?: return false
        val targetId =
            when (reply) {
                is MindwireInteractionReply.Approve -> reply.interactionId
                is MindwireInteractionReply.Answers -> reply.interactionId
            }
        return when (val result = client.respond(sessionId, runId, reply)) {
            is AppResult.Success -> {
                _state.update { s ->
                    s.copy(
                        liveParts =
                            s.liveParts.map { part ->
                                if (part is MindwirePart.Prompt && part.interaction.id == targetId) {
                                    part.copy(interaction = part.interaction.copy(status = MindwireInteraction.Status.Resolved))
                                } else {
                                    part
                                }
                            }.toImmutableList(),
                    )
                }
                true
            }
            is AppResult.Failure -> {
                _state.update { it.copy(error = result.error.refusal?.message ?: "Could not send answer", lastAppError = result.error) }
                false
            }
        }
    }

    suspend fun cancel() {
        val runId = _state.value.activeRun?.id ?: return
        client.cancel(sessionId, runId)
        streamJob?.cancel()
        streamJob = null
        _state.update { it.copy(activeRun = it.activeRun?.copy(status = MindwireRun.Status.Cancelled), statusMessage = null, isReconnecting = false) }
        refreshHistory()
    }

    fun detach() {
        streamJob?.cancel()
        streamJob = null
    }

    // -----------------------------------------------------------------------
    // Live Run Snapshot + SSE Event Folding
    // -----------------------------------------------------------------------

    private suspend fun attachToRun(run: MindwireRun) {
        streamJob?.cancel()
        lastSequence = 0L
        _state.update { it.copy(activeRun = run, isReconnecting = false) }
        // Fetch current snapshot so mid-run joins immediately render prior parts.
        when (val snap = client.snapshot(sessionId, run.id)) {
            is AppResult.Success -> {
                lastSequence = snap.value.sequence
                _state.update {
                    it.copy(
                        activeRun = snap.value.run,
                        liveParts = snap.value.parts,
                        queuedInputs = snap.value.run.inputs,
                        statusMessage = snap.value.statusMessage,
                        error = snap.value.error ?: it.error,
                    )
                }
                if (!snap.value.run.isActive) {
                    refreshHistory()
                    return
                }
            }
            is AppResult.Failure -> Unit
        }
        startStreaming(run.id)
    }

    private fun startStreaming(runId: String) {
        streamJob?.cancel()
        streamJob =
            scope.launch {
                var retries = 0
                while (true) {
                    var terminated = false
                    try {
                        client.stream(sessionId, runId, afterSequence = lastSequence).collect { event ->
                            retries = 0
                            _state.update { it.copy(isReconnecting = false) }
                            applyEvent(event)
                            onEvent(event)
                            if (event.type == MindwireEvent.Type.Result || event.type == MindwireEvent.Type.Error) {
                                terminated = true
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Throwable) {
                        // Fall through to reconnect check below.
                    }
                    if (terminated || _state.value.activeRun?.isActive != true) {
                        refreshHistory()
                        break
                    }
                    if (++retries > MAX_RETRIES) {
                        _state.update { it.copy(isReconnecting = false, error = "Connection lost") }
                        break
                    }
                    _state.update { it.copy(isReconnecting = true) }
                    delay((retries * 1_500L).coerceAtMost(6_000L))
                    // Check if run finished while disconnected.
                    val latest = (client.activeRun(sessionId) as? AppResult.Success)?.value
                    if (latest == null || !latest.isActive) {
                        _state.update { it.copy(activeRun = null, isReconnecting = false, statusMessage = null) }
                        refreshHistory()
                        break
                    }
                }
            }
    }

    internal fun applyEvent(event: MindwireEvent) {
        event.sequence?.let { seq ->
            if (seq <= lastSequence && event.replay) return
            if (seq > lastSequence) lastSequence = seq
        }
        _state.update { current ->
            when (event.type) {
                MindwireEvent.Type.Text -> {
                    val chunk = event.delta ?: event.text.orEmpty()
                    if (chunk.isEmpty()) return@update current
                    val id = event.itemId ?: "text-live"
                    val parts = current.liveParts.toMutableList()
                    val idx = parts.indexOfLast { it is MindwirePart.Text && (it.id == id || event.itemId == null) }
                    if (idx >= 0) {
                        val prev = parts[idx] as MindwirePart.Text
                        val nextText = if (event.delta != null) prev.text + chunk else chunk
                        parts[idx] = prev.copy(text = nextText)
                    } else {
                        parts += MindwirePart.Text(id, chunk)
                    }
                    current.copy(liveParts = parts.toImmutableList())
                }

                MindwireEvent.Type.Thinking -> {
                    val chunk = event.delta ?: event.text.orEmpty()
                    val id = event.itemId ?: "thinking-live"
                    val parts = current.liveParts.toMutableList()
                    val idx = parts.indexOfLast { it is MindwirePart.Thinking && (it.id == id || event.itemId == null) }
                    if (idx >= 0) {
                        val prev = parts[idx] as MindwirePart.Thinking
                        val nextText = if (event.delta != null) prev.text + chunk else chunk.ifEmpty { prev.text }
                        parts[idx] = prev.copy(text = nextText, durationSeconds = event.durationSeconds ?: prev.durationSeconds, isStreaming = true)
                    } else {
                        parts += MindwirePart.Thinking(id, chunk, durationSeconds = event.durationSeconds, isStreaming = true)
                    }
                    current.copy(liveParts = parts.toImmutableList())
                }

                MindwireEvent.Type.ToolUse -> {
                    val call = event.tool ?: return@update current
                    val parts = finishStreamingThinking(current.liveParts)
                    val idx = parts.indexOfFirst { it is MindwirePart.Tool && it.call.id == call.id }
                    if (idx >= 0) parts[idx] = MindwirePart.Tool(call.id, call) else parts += MindwirePart.Tool(call.id, call)
                    current.copy(liveParts = parts.toImmutableList())
                }

                MindwireEvent.Type.ToolResult -> {
                    val call = event.tool ?: return@update current
                    val parts = current.liveParts.toMutableList()
                    val idx = parts.indexOfFirst { it is MindwirePart.Tool && it.call.id == call.id }
                    val merged =
                        if (idx >= 0) {
                            val existing = (parts[idx] as MindwirePart.Tool).call
                            existing.copy(
                                name = call.name ?: existing.name,
                                status = if (call.isError) MindwireToolCall.Status.Failed else MindwireToolCall.Status.Completed,
                                output = call.output ?: existing.output,
                                isError = call.isError,
                                changes = if (call.changes.isNotEmpty()) call.changes else existing.changes,
                                finishedAt = call.finishedAt ?: existing.finishedAt,
                            )
                        } else {
                            call.copy(status = if (call.isError) MindwireToolCall.Status.Failed else MindwireToolCall.Status.Completed)
                        }
                    if (idx >= 0) parts[idx] = MindwirePart.Tool(merged.id, merged) else parts += MindwirePart.Tool(merged.id, merged)
                    current.copy(liveParts = parts.toImmutableList())
                }

                MindwireEvent.Type.Interaction -> {
                    val interaction = event.interaction ?: return@update current
                    val parts = current.liveParts.toMutableList()
                    val idx = parts.indexOfFirst { it is MindwirePart.Prompt && it.interaction.id == interaction.id }
                    if (idx >= 0) parts[idx] = MindwirePart.Prompt(interaction.id, interaction)
                    else parts += MindwirePart.Prompt(interaction.id, interaction)
                    current.copy(liveParts = parts.toImmutableList())
                }

                MindwireEvent.Type.Input -> {
                    val input = event.input ?: return@update current
                    val updated = current.queuedInputs.filterNot { it.id == input.id } + input
                    current.copy(queuedInputs = updated.toImmutableList())
                }

                MindwireEvent.Type.Status -> {
                    current.copy(statusMessage = event.statusMessage ?: event.text)
                }

                MindwireEvent.Type.Compaction -> {
                    val id = event.itemId ?: "compaction-$lastSequence"
                    current.copy(liveParts = (current.liveParts + MindwirePart.Compaction(id, event.text)).toImmutableList())
                }

                MindwireEvent.Type.Result -> {
                    val finalParts = finishStreamingThinking(current.liveParts)
                    val resultText = event.text
                    if (finalParts.isEmpty() && !resultText.isNullOrBlank()) {
                        finalParts += MindwirePart.Text("result-$lastSequence", resultText)
                    }
                    val committed =
                        if (finalParts.isNotEmpty()) {
                            current.messages +
                                MindwireMessage(
                                    id = "run-${current.activeRun?.id ?: lastSequence}",
                                    role = MindwireMessage.Role.Assistant,
                                    text = event.text.orEmpty(),
                                    parts = finalParts.toImmutableList(),
                                )
                        } else {
                            current.messages
                        }
                    current.copy(
                        messages = committed.toImmutableList(),
                        activeRun = current.activeRun?.copy(status = MindwireRun.Status.Completed),
                        liveParts = persistentListOf(),
                        queuedInputs = persistentListOf(),
                        statusMessage = null,
                        isReconnecting = false,
                    )
                }

                MindwireEvent.Type.Error -> {
                    current.copy(
                        activeRun = current.activeRun?.copy(status = MindwireRun.Status.Failed, error = event.error),
                        statusMessage = null,
                        isReconnecting = false,
                        error = event.error ?: "The AI ran into a problem",
                    )
                }

                MindwireEvent.Type.Session, MindwireEvent.Type.Continuation, MindwireEvent.Type.Unknown -> current
            }
        }
    }

    private fun finishStreamingThinking(parts: List<MindwirePart>): MutableList<MindwirePart> =
        parts.mapTo(ArrayList(parts.size)) { part ->
            if (part is MindwirePart.Thinking && part.isStreaming) part.copy(isStreaming = false) else part
        }

    private suspend fun refreshHistory() {
        val page = (client.messages(sessionId) as? AppResult.Success)?.value ?: return
        _state.update {
            it.copy(
                messages = page.messages,
                hasMore = page.hasMore,
                nextBefore = page.before,
                activeRun = if (it.activeRun?.isActive == true) it.activeRun else null,
                liveParts = if (it.activeRun?.isActive == true) it.liveParts else persistentListOf(),
            )
        }
    }

    private companion object {
        const val MAX_PHOTOS = 4
        const val MAX_RETRIES = 4
    }
}
