package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlin.test.*
import kotlinx.coroutines.test.runTest
import me.onvo.core.result.AppResult
import me.onvo.data.config.BackendConfig
import me.onvo.data.config.BaseUrlProvider
import me.onvo.data.config.resolveBackendConfig
import me.onvo.platform.storage.LocalFileReader

class NotificationTargetsTest {
    @Test fun exactInboxLookupRetainsArchiveAndAnonymousModerationWithoutLeakingActor() = runTest {
        val client = HttpClient(MockEngine { request ->
            assertEquals("/posts/inbox", request.url.encodedPath)
            assertEquals("42", request.url.parameters["message_id"])
            assertNull(request.url.parameters["archived"])
            respond("""{"data":{"items":[{"id":"42","body":"Private question","is_anonymous":true,"is_archived":true,"flagged":true,"flagged_reason":"harassment","sender_hint":{"state":"revealed","id":"abc","country":"SA"},"author":{"id":"hidden","username":"hidden-name","display_name":"Hidden Name"}}]}}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) { defaultRequest { url("https://test.local/") } }
        val question = (MessagingRepositoryImpl(client).fetchInboxMessage("42") as AppResult.Success).value!!
        assertEquals("42", question.id)
        assertTrue(question.isArchived)
        assertTrue(question.flagged)
        assertTrue(question.isAnonymous)
        assertEquals("", question.otherUserId)
        assertEquals("", question.otherUsername)
        assertNotNull(question.senderHint)
    }

    @Test fun ignoredInboxFilterCannotOpenAnotherQuestion() = runTest {
        val repo = MessagingRepositoryImpl(client("""{"data":{"items":[{"id":"99","body":"Other question"}]}}"""))
        assertNull((repo.fetchInboxMessage("42") as AppResult.Success).value)
    }

    @Test fun exactStoryLookupDoesNotLoadFeedAndValidatesExpiryAndIdentity() = runTest {
        val client = HttpClient(MockEngine { request ->
            assertEquals("/stories/17", request.url.encodedPath)
            respond("""{"data":{"id":"17","user_id":"9","username":"you","image_url":"https://test.local/image.png","expires_at":"2099-01-01T00:00:00Z"}}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }) { defaultRequest { url("https://test.local/") } }
        val repo = StoriesRepositoryImpl(client, DummyBaseUrl, LocalFileReader())
        assertEquals("17", (repo.fetchStory("17") as AppResult.Success).value?.id)
        val expired = StoriesRepositoryImpl(client("""{"data":{"id":"17","expires_at":"2000-01-01T00:00:00Z"}}"""), DummyBaseUrl, LocalFileReader())
        assertNull((expired.fetchStory("17") as AppResult.Success).value)
        val other = StoriesRepositoryImpl(client("""{"data":{"id":"18","expires_at":"2099-01-01T00:00:00Z"}}"""), DummyBaseUrl, LocalFileReader())
        assertNull((other.fetchStory("17") as AppResult.Success).value)
    }

    private fun client(body: String) = HttpClient(MockEngine {
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
    }) { defaultRequest { url("https://test.local/") } }
    private object DummyBaseUrl : BaseUrlProvider {
        override fun get(): BackendConfig = resolveBackendConfig("https://test.local/", null, null)
    }
}
