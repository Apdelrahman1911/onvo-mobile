package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpRequestPipeline
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.url
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.data.config.LocalBackend
import me.onvo.data.config.StaticBaseUrlProvider
import me.onvo.domain.feature.media.DownloadedMedia
import me.onvo.domain.session.SessionGeneration
import me.onvo.platform.storage.LocalFileReader

@OptIn(ExperimentalCoroutinesApi::class)
class MediaDownloadTest {
    private val image = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    private val pngHeaders = headersOf(HttpHeaders.ContentType, "image/png")

    private fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        HttpClient(MockEngine(handler)) { defaultRequest { url("https://api.test/v3/") } }

    private fun repository(http: HttpClient, dispatcher: CoroutineDispatcher) = MediaRepositoryImpl(
        http = http,
        baseUrlProvider = StaticBaseUrlProvider(LocalBackend.forHost("localhost")),
        fileReader = LocalFileReader(),
        dispatchers = object : DispatcherProvider {
            override val main = dispatcher
            override val io = dispatcher
            override val default = dispatcher
            override val unconfined = dispatcher
        },
    )

    private fun bytes(result: AppResult<DownloadedMedia, AppError>) =
        assertIs<AppResult.Success<DownloadedMedia>>(result).value.bytes

    @Test
    fun overlapping_callers_share_one_transfer_but_next_open_authorizes_again() = runTest {
        var requests = 0
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val http = client { request ->
            assertEquals("/v3/messages/20/media/download", request.url.encodedPath)
            requests++
            started.complete(Unit)
            finish.await()
            respond(image, headers = pngHeaders)
        }
        try {
            val repo = repository(http, StandardTestDispatcher(testScheduler))
            val first = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            val second = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            started.await()
            assertEquals(1, requests)
            finish.complete(Unit)

            val firstBytes = bytes(first.await())
            assertSame(firstBytes, bytes(second.await()), "overlapping rows should share the aggregate")
            assertContentEquals(image, firstBytes)
            assertContentEquals(image, bytes(repo.downloadImage("20")))
            assertEquals(2, requests, "a later viewer/save must run current authorization again")
        } finally { http.close() }
    }

    @Test
    fun unrelated_images_transfer_concurrently() = runTest {
        val started20 = CompletableDeferred<Unit>()
        val started21 = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val http = client { request ->
            when (request.url.encodedPath) {
                "/v3/messages/20/media/download" -> started20.complete(Unit)
                "/v3/messages/21/media/download" -> started21.complete(Unit)
                else -> error("Unexpected image")
            }
            finish.await()
            respond(image, headers = pngHeaders)
        }
        try {
            val repo = repository(http, StandardTestDispatcher(testScheduler))
            val first = async { repo.downloadImage("20") }
            val second = async { repo.downloadImage("21") }
            started20.await()
            started21.await() // Both must enter before either response is released.
            finish.complete(Unit)
            assertContentEquals(image, bytes(first.await()))
            assertContentEquals(image, bytes(second.await()))
        } finally { http.close() }
    }

    @Test
    fun cancelling_original_waiter_keeps_other_waiter_and_transport_alive() = runTest {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var cancelled = false
        var requests = 0
        val http = client {
            requests++
            started.complete(Unit)
            try {
                finish.await()
                respond(image, headers = pngHeaders)
            } catch (t: CancellationException) {
                cancelled = true
                throw t
            }
        }
        try {
            val repo = repository(http, StandardTestDispatcher(testScheduler))
            val first = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            val second = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            started.await()
            first.cancelAndJoin()
            assertFalse(cancelled)
            assertFalse(second.isCompleted)
            finish.complete(Unit)
            assertContentEquals(image, bytes(second.await()))
            assertEquals(1, requests)
        } finally { http.close() }
    }

    @Test
    fun cancelling_last_waiter_cancels_transport_and_allows_fresh_retry() = runTest {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        var requests = 0
        val http = client {
            requests++
            if (requests == 1) {
                started.complete(Unit)
                try { awaitCancellation() } finally { cancelled.complete(Unit) }
            }
            respond(image, headers = pngHeaders)
        }
        try {
            val repo = repository(http, StandardTestDispatcher(testScheduler))
            val first = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            val second = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            started.await()
            first.cancelAndJoin()
            assertFalse(cancelled.isCompleted)
            second.cancelAndJoin()
            cancelled.await()

            assertContentEquals(image, bytes(repo.downloadImage("20")))
            assertEquals(2, requests)
        } finally { http.close() }
    }

    @Test
    fun account_change_cancels_old_transfer_and_never_shares_it_with_new_account() = runTest {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        var requests = 0
        val http = client {
            requests++
            if (requests == 1) {
                started.complete(Unit)
                try { awaitCancellation() } finally { cancelled.complete(Unit) }
            }
            respond(image, headers = pngHeaders)
        }
        try {
            val repo = repository(http, StandardTestDispatcher(testScheduler))
            val oldFirst = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            val oldSecond = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            started.await()
            SessionGeneration.advance()
            val fresh = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }

            cancelled.await()
            assertFailsWith<CancellationException> { oldFirst.await() }
            assertFailsWith<CancellationException> { oldSecond.await() }
            assertContentEquals(image, bytes(fresh.await()))
            assertEquals(2, requests)
        } finally { http.close() }
    }

    @Test
    fun shared_failure_is_not_cached_and_retry_reauthorizes() = runTest {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var requests = 0
        val http = client {
            requests++
            if (requests == 1) {
                started.complete(Unit)
                finish.await()
                respond("""{"error":{"code":"not_found"}}""", HttpStatusCode.NotFound)
            } else respond(image, headers = pngHeaders)
        }
        try {
            val repo = repository(http, StandardTestDispatcher(testScheduler))
            val first = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            val second = async(start = CoroutineStart.UNDISPATCHED) { repo.downloadImage("20") }
            started.await()
            finish.complete(Unit)
            assertIs<AppResult.Failure<*>>(first.await())
            assertIs<AppResult.Failure<*>>(second.await())
            assertEquals(1, requests)

            assertContentEquals(image, bytes(repo.downloadImage("20")))
            assertEquals(2, requests)
        } finally { http.close() }
    }

    @Test
    fun transfer_runs_on_injected_io_dispatcher_and_invalid_ids_never_start_it() = runTest {
        val io = StandardTestDispatcher(testScheduler, name = "media-io")
        var requestedOnIo = false
        var requests = 0
        val http = client { requests++; respond(image, headers = pngHeaders) }
        http.requestPipeline.intercept(HttpRequestPipeline.Before) {
            assertSame(io, currentCoroutineContext()[ContinuationInterceptor])
            requestedOnIo = true
        }
        try {
            val repo = repository(http, io)
            listOf("0", "-1", "not-an-id").forEach {
                assertIs<AppResult.Failure<*>>(repo.downloadImage(it))
            }
            assertEquals(0, requests)
            assertContentEquals(image, bytes(repo.downloadImage("20")))
            assertTrue(requestedOnIo)
            assertEquals(1, requests)
        } finally { http.close() }
    }
}
