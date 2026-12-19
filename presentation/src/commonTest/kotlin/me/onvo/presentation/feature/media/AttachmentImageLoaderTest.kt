package me.onvo.presentation.feature.media

import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.test.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.media.DownloadedMedia
import me.onvo.domain.repository.MediaRepository
import me.onvo.presentation.feature.profile.CollectionDispatchers

@OptIn(ExperimentalCoroutinesApi::class)
class AttachmentImageLoaderTest {
    private fun TestScope.loader(repo: Images, session: () -> Long = { 1L }): AttachmentImageLoader {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        return AttachmentImageLoader(repo, CoroutineScope(backgroundScope.coroutineContext + dispatcher),
            CollectionDispatchers(dispatcher), session)
    }
    private val privateKey = AttachmentImageKey("42", "https://media.test/image.png", 1)

    @Test fun failedDownloadPreservesUnavailableStateAndOnlyExplicitRetryReauthorizes() = runTest {
        val repo = Images(); val model = loader(repo)
        model.select(privateKey)
        assertEquals(listOf("42"), repo.ids)
        repo.requests[0].failure(AppError.Network.ClientError(404, "Gone"))
        assertEquals(AttachmentImagePhase.Failed, model.state.value.phase)
        assertTrue(model.state.value.unavailable)
        model.select(privateKey)
        assertEquals(1, repo.requests.size)
        repeat(3) { model.retry() }
        assertEquals(2, repo.requests.size)
        assertEquals(AttachmentImagePhase.Loading, model.state.value.phase)
        repo.requests[1].success()
        assertEquals(AttachmentImagePhase.Decoding, model.state.value.phase)
        assertTrue(model.imageDecoded(model.state.value.request))
        assertEquals(AttachmentImagePhase.Ready, model.state.value.phase)
        model.close()
    }

    @Test fun corruptImageClearsBytesAndRetryRunsTheAuthorizedRequestAgain() = runTest {
        val repo = Images(); val model = loader(repo)
        model.select(privateKey); repo.requests[0].success()
        model.imageFailed(model.state.value.request)
        assertNull(model.state.value.image)
        assertEquals(AttachmentImagePhase.Failed, model.state.value.phase)
        model.retry(); repo.requests[1].success()
        assertEquals(2, repo.requests.size)
        assertTrue(model.imageDecoded(model.state.value.request))
        model.close()
    }

    @Test fun changedAttachmentIgnoresLateDownloadAndDecodeFromRecycledRow() = runTest {
        val repo = Images(); val model = loader(repo)
        model.select(privateKey)
        val old = model.state.value.request
        model.select(privateKey.copy(messageId = "43", url = "https://media.test/new.png"))
        assertNull(model.state.value.image)
        repo.requests[0].success()
        assertNull(model.state.value.image)
        assertFalse(model.imageDecoded(old))
        repo.requests[1].success()
        assertTrue(model.imageDecoded(model.state.value.request))
        assertEquals("43", model.state.value.key?.messageId)
        model.close()
    }

    @Test fun publicRetryRestartsOnlyTheImageAndIgnoresPriorCallbacks() = runTest {
        val repo = Images(); val model = loader(repo)
        model.select(AttachmentImageKey(null, "https://public.test/image.png", 1))
        val original = model.state.value.request
        assertTrue(repo.requests.isEmpty())
        model.imageFailed(original)
        repeat(3) { model.retry() }
        assertEquals(original + 1, model.state.value.request)
        assertFalse(model.imageDecoded(original))
        assertTrue(model.imageDecoded(model.state.value.request))
        assertTrue(repo.requests.isEmpty())
        advanceTimeBy(60_000); runCurrent()
        assertEquals(AttachmentImagePhase.Ready, model.state.value.phase)
        model.close()
    }

    @Test fun missingPublicUrlFailsImmediatelyInsteadOfShowingAnEndlessSpinner() = runTest {
        val repo = Images(); val model = loader(repo)
        model.select(AttachmentImageKey(null, "", 1))
        assertEquals(AttachmentImagePhase.Failed, model.state.value.phase)
        assertTrue(model.state.value.unavailable)
        assertTrue(repo.requests.isEmpty())
        model.close()
    }

    @Test fun stalledPublicRequestTimesOutAndCanBeRetried() = runTest {
        val model = loader(Images())
        model.select(AttachmentImageKey(null, "https://public.test/slow.png", 1))
        val original = model.state.value.request
        advanceTimeBy(30_000); runCurrent()
        assertEquals(AttachmentImagePhase.Failed, model.state.value.phase)
        assertFalse(model.imageDecoded(original))
        model.retry()
        assertEquals(AttachmentImagePhase.Loading, model.state.value.phase)
        assertTrue(model.imageDecoded(model.state.value.request))
        model.close()
    }

    @Test fun unexpectedTransportExceptionBecomesAnActionableFailure() = runTest {
        val repo = Images(); val model = loader(repo)
        model.select(privateKey)
        repo.requests[0].crash()
        assertEquals(AttachmentImagePhase.Failed, model.state.value.phase)
        assertFalse(model.state.value.unavailable)
        model.close()
    }

    @Test fun accountChangeAndDisposalCannotPublishPreviousPrivatePixels() = runTest {
        var session = 1L
        val repo = Images(); val model = loader(repo) { session }
        model.select(privateKey)
        val old = model.state.value.request
        session = 2
        model.select(privateKey.copy(session = session))
        repo.requests[0].success()
        assertFalse(model.imageDecoded(old))
        assertNull(model.state.value.image)
        repo.requests[1].success()
        val current = model.state.value.request
        model.close()
        assertNull(model.state.value.image)
        assertFalse(model.imageDecoded(current))
    }
}

private class Images : MediaRepository {
    val ids = mutableListOf<String>()
    val requests = mutableListOf<ImageReply>()
    override suspend fun uploadImage(localPath: String) = error("Retry must never upload or send")
    override suspend fun downloadImage(messageId: String): AppResult<DownloadedMedia, AppError> {
        ids += messageId
        return ImageReply().also { requests += it }.await()
    }
}
private class ImageReply {
    private lateinit var continuation: Continuation<AppResult<DownloadedMedia, AppError>>
    suspend fun await(): AppResult<DownloadedMedia, AppError> = suspendCoroutine { continuation = it }
    fun success() = continuation.resume(AppResult.success(DownloadedMedia(byteArrayOf(1, 2, 3), "image/png", "test.png")))
    fun failure(error: AppError) = continuation.resume(AppResult.failure(error))
    fun crash() = continuation.resumeWithException(IllegalStateException("Transport failed"))
}
