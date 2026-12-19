package me.onvo.data.repository

import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.domain.feature.feed.PostContent
import me.onvo.platform.storage.LocalFileReader

/**
 * SendBox media path against LOCAL **onvo-new-api** (`/v3`); toggle-gated by `ONVO_LIVE_TESTS=1`; logs
 * in as the seeded dev account via [LiveOnvoApi].
 *
 * Two facts this pins:
 *  - TRUE BACKEND GAP (documented): there is NO media-upload endpoint on onvo-new-api — binary media is
 *    CDN-hosted out-of-band. So [MediaRepositoryImpl.uploadImage] returns a clean 501
 *    `AppError.Network.ClientError`; the image-post flow cannot complete and this asserts the gap.
 *  - Contract change vs legacy: `POST /v3/posts` ACCEPTS a text-only body (no media required), so a
 *    `PostContent.Text` create SUCCEEDS, while an anonymous authored post fails cleanly (no anon flag).
 */
class PostWithMediaContractIntegrationTest {
    private val pngBytes: ByteArray =
        Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
        )

    @Test
    fun `image upload reports the documented media-upload gap`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] PostWithMedia — set ONVO_LIVE_TESTS=1 to run against local onvo-new-api")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val tmp = File.createTempFile("kmp-postimg", ".png").apply { writeBytes(pngBytes) }
        try {
            val mediaRepo = MediaRepositoryImpl(http, LiveOnvoApi.baseUrlProvider(), LocalFileReader())
            // The media upload underpinning an image post is the backend gap — assert the clean 501 so a
            // future upload endpoint re-trips this test rather than silently leaving the path broken.
            val error =
                when (val r = mediaRepo.uploadImage(tmp.absolutePath)) {
                    is AppResult.Failure -> r.error
                    is AppResult.Success -> fail("uploadImage should report the media-upload gap, succeeded with: ${r.value}")
                }
            val clientError =
                error as? AppError.Network.ClientError
                    ?: fail("uploadImage should fail with Network.ClientError(501), got: $error")
            assertEquals(501, clientError.statusCode, "uploadImage should surface the documented 501 media-upload gap")
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `text-only public post is accepted by onvo-new-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) return@runBlocking
        val http = LiveOnvoApi.loggedInClient()
        val feed = FeedRepositoryImpl(http)
        val result = feed.createPost(PostContent.Text("text only — accepted by POST /v3/posts"))
        val post =
            when (result) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> fail("text-only post should be accepted by /v3/posts, got ${result.error}")
            }
        assertTrue(post.id.isNotBlank(), "created text post id must be present")
    }

    @Test
    fun `anonymous authored post is unsupported and fails cleanly`() = runBlocking {
        if (!LiveOnvoApi.enabled) return@runBlocking
        val http = LiveOnvoApi.loggedInClient()
        val feed = FeedRepositoryImpl(http)
        // POST /v3/posts has no anonymous flag — anonymous authored posts are unsupported and must
        // fail cleanly (not crash, not silently post under the real identity).
        val result = feed.createPost(PostContent.Text("anon — unsupported"), anonymous = true)
        assertTrue(result is AppResult.Failure, "anonymous authored post must fail cleanly on /v3")
    }
}
