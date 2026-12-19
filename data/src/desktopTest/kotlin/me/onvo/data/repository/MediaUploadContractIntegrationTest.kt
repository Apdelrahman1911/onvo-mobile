package me.onvo.data.repository

import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.platform.storage.LocalFileReader

/**
 * Media-upload feature against LOCAL **onvo-new-api** (`/v3`). Toggle-gated (`ONVO_LIVE_TESTS=1`); logs
 * in as the seeded dev account via [LiveOnvoApi].
 *
 * TRUE BACKEND GAP (documented): onvo-new-api has NO media-upload endpoint — binary media is CDN-hosted
 * out-of-band (`MAX_BODY_BYTES` caps API JSON at 256 KiB). Both the story-create-from-local-bytes path
 * ([StoriesRepositoryImpl.createStory] with a local file path) and the avatar upload
 * ([UserRepositoryImpl.uploadProfilePhoto]) therefore return a clean `AppError.Network.ClientError(501)`
 * rather than hitting any (production) CDN. These tests ASSERT that documented gap, so they pass and
 * pin the contract: when an upload endpoint lands, they will start failing and prompt a re-migration.
 */
class MediaUploadContractIntegrationTest {
    // 1x1 transparent PNG (kept so the local-file read path is still exercised before the 501 returns).
    private val pngBytes: ByteArray =
        Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
        )

    @Test
    fun `story create from local bytes reports the documented media-upload gap`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] MediaUpload (story) — set ONVO_LIVE_TESTS=1 to run against local onvo-new-api")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val tmp = File.createTempFile("kmp-story", ".png").apply { writeBytes(pngBytes) }
        try {
            val repo = StoriesRepositoryImpl(http, LiveOnvoApi.baseUrlProvider(), LocalFileReader())
            assertGap("createStory(localPath)", repo.createStory(tmp.absolutePath, "KMP IT story"))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `avatar upload reports the documented media-upload gap`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] MediaUpload (avatar) — set ONVO_LIVE_TESTS=1 to run against local onvo-new-api")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val tmp = File.createTempFile("kmp-avatar", ".png").apply { writeBytes(pngBytes) }
        try {
            val repo = UserRepositoryImpl(http, LiveOnvoApi.baseUrlProvider(), LocalFileReader())
            assertGap("uploadProfilePhoto(localPath)", repo.uploadProfilePhoto(tmp.absolutePath))
        } finally {
            tmp.delete()
        }
    }

    /** A media-upload call must fail cleanly with a 501 [AppError.Network.ClientError] (the gap marker). */
    private fun <T> assertGap(
        name: String,
        result: AppResult<T, AppError>,
    ) {
        val error =
            when (result) {
                is AppResult.Failure -> result.error
                is AppResult.Success -> fail("$name should report the media-upload gap, but succeeded with: ${result.value}")
            }
        val clientError =
            error as? AppError.Network.ClientError
                ?: fail("$name should fail with a Network.ClientError(501), got: $error")
        assertEquals(501, clientError.statusCode, "$name should surface the documented 501 media-upload gap")
    }
}
