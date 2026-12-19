package me.onvo.presentation.feature.misc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.ui.UiText
import me.onvo.domain.feature.feed.*
import me.onvo.domain.feature.media.UploadedMedia
import me.onvo.domain.repository.*

enum class ComposeKind { Post, Quote, Comment, Answer, Question }

data class ComposeTarget(val kind: ComposeKind, val id: String? = null, val threadId: String? = null) {
    val textLimit: Int get() = if (kind == ComposeKind.Comment || kind == ComposeKind.Question) 5000 else 1000
}

interface SendBoxContract {
    data class State(
        val target: ComposeTarget = ComposeTarget(ComposeKind.Post),
        val text: String = "",
        val isSending: Boolean = false,
        val isAnonymous: Boolean = false,
        val visibility: PostVisibility = PostVisibility.Public,
        val category: PostCategory? = null,
        val mediaPath: String? = null,
        val mediaBytes: ByteArray? = null,
        val isDrawing: Boolean = false,
        val recommendation: PostContent? = null,
        val source: Post? = null,
        val sourceLoading: Boolean = false,
        val error: UiText? = null,
    ) {
        val hasAttachment: Boolean get() = mediaBytes != null || mediaPath != null || recommendation != null
        val canSend: Boolean get() = !isSending && !sourceLoading && text.length <= target.textLimit &&
            (text.isNotBlank() || (hasAttachment && (target.kind == ComposeKind.Post || target.kind == ComposeKind.Question))) &&
            (target.kind != ComposeKind.Quote || source?.visibility == PostVisibility.Public) &&
            (target.kind != ComposeKind.Comment || source?.id == target.id)
    }
    sealed interface Intent {
        data class Configure(val target: ComposeTarget) : Intent
        data class ViewerChanged(val user: me.onvo.domain.feature.profile.User?) : Intent
        data class TextChanged(val v: String) : Intent
        data class CategoryChanged(val value: PostCategory?) : Intent
        data class AudienceChanged(val value: PostVisibility) : Intent
        data object AnonymousToggled : Intent
        data class Recommend(val item: PostContent) : Intent
        data class MediaSelected(val localPath: String) : Intent
        data class MediaBytesSelected(val bytes: ByteArray, val isDrawing: Boolean) : Intent
        data object MediaCleared : Intent
        data object RetrySource : Intent
        data object Submit : Intent
        data class SubmitDirectMessage(val toUserId: String) : Intent
        data class SubmitPostReply(val postId: String) : Intent
        data object SubmitPublicPost : Intent
    }
    sealed interface Effect {
        data object Sent : Effect
        data object MessageSent : Effect
        data class Published(val postId: String?) : Effect
        data class Error(val message: UiText) : Effect
    }
}

/** An attachment is uploaded once; a failed publication keeps the exact confirmed upload and draft. */
class SendBoxViewModel(
    private val messaging: MessagingRepository,
    private val feed: FeedRepository,
    private val media: MediaRepository,
    private val interactions: PostInteractionStore,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {
    private val _state = MutableStateFlow(SendBoxContract.State())
    val state: StateFlow<SendBoxContract.State> = _state.asStateFlow()
    private val _effect = Channel<SendBoxContract.Effect>(Channel.BUFFERED)
    val effect: Flow<SendBoxContract.Effect> = _effect.receiveAsFlow()
    private var uploaded: UploadedMedia? = null
    private var viewer: me.onvo.domain.feature.profile.User? = null
    private var configured: ComposeTarget? = null
    private var generation = 0

    fun onIntent(intent: SendBoxContract.Intent) {
        if (_state.value.isSending) return
        when (intent) {
            is SendBoxContract.Intent.Configure -> configure(intent.target)
            is SendBoxContract.Intent.ViewerChanged -> { viewer = intent.user }
            is SendBoxContract.Intent.TextChanged -> _state.update { it.copy(text = intent.v.take(it.target.textLimit), error = null) }
            is SendBoxContract.Intent.CategoryChanged -> _state.update { it.copy(category = intent.value) }
            is SendBoxContract.Intent.AudienceChanged -> _state.update { it.copy(visibility = intent.value) }
            SendBoxContract.Intent.AnonymousToggled -> _state.update { it.copy(isAnonymous = !it.isAnonymous) }
            is SendBoxContract.Intent.Recommend -> {
                if (_state.value.target.kind !in listOf(ComposeKind.Post, ComposeKind.Answer, ComposeKind.Question)) return
                if (intent.item !is PostContent.Movie && intent.item !is PostContent.Music) return
                uploaded = null
                _state.update { it.copy(recommendation = intent.item, mediaBytes = null, mediaPath = null, isDrawing = false, error = null) }
            }
            is SendBoxContract.Intent.MediaSelected -> if (_state.value.target.kind != ComposeKind.Comment) { uploaded = null; _state.update { it.copy(recommendation = null, mediaPath = intent.localPath, mediaBytes = null, isDrawing = false, error = null) } }
            is SendBoxContract.Intent.MediaBytesSelected -> if (_state.value.target.kind != ComposeKind.Comment) {
                if (intent.bytes.isEmpty() || intent.bytes.size > 3 * 1024 * 1024) return
                uploaded = null
                _state.update { it.copy(recommendation = null, mediaBytes = intent.bytes, mediaPath = null, isDrawing = intent.isDrawing, error = null) }
            }
            SendBoxContract.Intent.MediaCleared -> { uploaded = null; _state.update { it.copy(mediaPath = null, mediaBytes = null, recommendation = null, isDrawing = false) } }
            SendBoxContract.Intent.RetrySource -> { val draft = _state.value; configured = null; configure(draft.target); _state.update { it.copy(isAnonymous = draft.isAnonymous) } }
            SendBoxContract.Intent.Submit -> submit()
            is SendBoxContract.Intent.SubmitDirectMessage -> { configure(ComposeTarget(ComposeKind.Question, intent.toUserId)); submit() }
            is SendBoxContract.Intent.SubmitPostReply -> {
                val draft = _state.value
                val retainedThread = if (draft.target.kind == ComposeKind.Comment && draft.target.id == intent.postId)
                    draft.target.threadId ?: draft.source?.threadId else null
                configure(ComposeTarget(ComposeKind.Comment, intent.postId, retainedThread ?: interactions.posts.value[intent.postId]?.threadId))
                submit()
            }
            SendBoxContract.Intent.SubmitPublicPost -> submit()
        }
    }

    private fun configure(target: ComposeTarget) {
        if (configured == target) return
        val first = configured == null
        // Resolving a canonical thread does not change the selected parent or discard its draft.
        val sameDestination = configured?.let { it.kind == target.kind && it.id == target.id } == true
        configured = target; generation++
        if (!first && !sameDestination) uploaded = null
        _state.update { if (sameDestination) it.copy(target = target)
            else if (first) it.copy(target = target, isAnonymous = target.kind == ComposeKind.Question)
            else SendBoxContract.State(target = target, isAnonymous = target.kind == ComposeKind.Question) }
        val id = target.id ?: return
        if (target.kind == ComposeKind.Question) return
        val cached = interactions.posts.value[id]
        if (cached != null) { _state.update { it.copy(source = cached, sourceLoading = false, error = null) }; return }
        if (target.kind == ComposeKind.Answer) return
        val request = generation
        val session = interactions.sessionVersion
        _state.update { it.copy(sourceLoading = true) }
        viewModelScope.launch {
            val result = withContext(dispatchers.io) { feed.fetchPost(id, target.threadId) }
            if (request != generation || session != interactions.sessionVersion) return@launch
            // A canonical root is not a substitute for the explicitly selected comment.
            val source = (result as? AppResult.Success)?.value?.takeIf { it.id == id }
            _state.update { it.copy(sourceLoading = false, source = source,
                error = if (source == null) UiText.Resource("error_generic") else null) }
        }
    }

    private fun submit() {
        val draft = _state.value
        if (!draft.canSend) return
        val session = interactions.sessionVersion
        val request = generation
        val author = viewer
        // Latch before launch: double taps cannot produce two writes.
        _state.update { it.copy(isSending = true, error = null) }
        viewModelScope.launch {
            try {
                if (uploaded == null && draft.hasAttachment && draft.recommendation == null) {
                    val result = withContext(dispatchers.io) {
                        val forReply = draft.target.kind == ComposeKind.Answer || draft.target.kind == ComposeKind.Quote
                        draft.mediaBytes?.let { media.uploadPng(it, draft.isDrawing, forReply) }
                            ?: media.uploadImageMedia(draft.mediaPath!!, forReply)
                    }
                    if (session != interactions.sessionVersion || request != generation) return@launch
                    when (result) {
                        is AppResult.Success -> uploaded = result.value
                        is AppResult.Failure -> { failed(); return@launch }
                    }
                }
                val attachment = uploaded
                val text = draft.text.trim()
                val content: PostContent = when {
                    draft.recommendation is PostContent.Movie -> draft.recommendation.copy(text = text.ifBlank { null })
                    draft.recommendation is PostContent.Music -> draft.recommendation.copy(text = text.ifBlank { null })
                    attachment == null -> PostContent.Text(text)
                    draft.isDrawing -> PostContent.Drawing(text.ifBlank { null }, attachment.mediaUrl)
                    else -> PostContent.Media(text.ifBlank { null }, persistentListOf(PostMedia(attachment.mediaUrl, MediaKind.Image, null, null)))
                }
                val target = draft.target
                val commentThread = target.threadId?.takeIf { it.isNotBlank() }
                    ?: draft.source?.threadId?.takeIf { it.isNotBlank() }
                val result: AppResult<*, AppError> = withContext(dispatchers.io) {
                    when (target.kind) {
                        ComposeKind.Post -> feed.createPost(content, draft.visibility, attachment, draft.category)
                        ComposeKind.Quote -> feed.quotePost(target.id!!, content, attachment)
                        ComposeKind.Answer -> messaging.answerQuestion(target.id!!, content, attachment)
                        ComposeKind.Question -> messaging.sendQuestion(target.id!!, content, draft.isAnonymous, attachment)
                        ComposeKind.Comment -> {
                            if (commentThread == null || target.id.isNullOrBlank()) AppResult.failure(AppError.Local.NotFound())
                            else messaging.createComment(commentThread, target.id, content, draft.isAnonymous, attachment)
                        }
                    }
                }
                if (session != interactions.sessionVersion || request != generation) return@launch
                when (result) {
                    is AppResult.Failure -> failed()
                    is AppResult.Success -> {
                        val returnedPost = result.value as? Post
                        // The committed request is the authority for its parent and canonical thread,
                        // including a sparse response. Never publish a comment as an independent root.
                        val confirmed = if (returnedPost != null && target.kind == ComposeKind.Comment)
                            returnedPost.copy(threadId = commentThread, replyToId = target.id, isRoot = false)
                            else returnedPost
                        val post = if (confirmed != null && confirmed.authorId.isBlank() && !confirmed.isAnonymous && author != null)
                            confirmed.copy(authorId = author.id, authorUsername = author.username, authorFullname = author.fullName,
                                authorAvatarUrl = author.avatarUrl, authorIsVerified = author.isVerified)
                            else confirmed
                        if (post != null) interactions.publish(post, session)
                        _state.update { it.copy(text = "", mediaPath = null, mediaBytes = null, recommendation = null, isSending = false) }
                        uploaded = null
                        _effect.send(when (target.kind) {
                            ComposeKind.Question -> SendBoxContract.Effect.MessageSent
                            ComposeKind.Comment -> SendBoxContract.Effect.Sent
                            else -> SendBoxContract.Effect.Published(post?.threadId)
                        })
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            finally { if (request == generation && session == interactions.sessionVersion) _state.update { it.copy(isSending = false) } }
        }
    }

    private suspend fun failed() {
        val error = UiText.Resource("error_send_failed")
        _state.update { it.copy(error = error) }
        _effect.send(SendBoxContract.Effect.Error(error))
    }
}
