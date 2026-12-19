package me.onvo.data.repository

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.url
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.onvo.core.result.AppResult
import me.onvo.data.config.BackendConfig
import me.onvo.data.config.BaseUrlProvider
import me.onvo.data.config.resolveBackendConfig
import me.onvo.domain.common.PageCursor
import me.onvo.platform.storage.LocalFileReader

/**
 * Locks the onvo-new-api (`/v3`) stories contract: `GET /v3/stories` returns a `{ data: StoryDto[] }`
 * FLAT array of ALL active stories (no pagination/cursor), each joined with its author. The legacy
 * `{ self, content[] }` grouping is now a CLIENT concern — [StoriesRepositoryImpl.fetchStoriesFeed]
 * groups by `user_id` into rings and splits the caller's own story (resolved from `/v3/auth/status`).
 * This guards that grouping + the single-page (`hasMore=false`) adaptation.
 */
class StoriesParseTest {
    private fun storiesClient(viewerId: String): HttpClient {
        // `/v3/stories`: 3 stories across 2 authors (34439 ×2, 200 ×1). `/v3/auth/status`: the viewer.
        val stories =
            """
            {"data":[
              {"id":"49184","user_id":"34439","username":"vdsb789bmz","display_name":"Saeed Abozeed",
               "avatar_url":"https://cdn.onvo.me/p/saeed.jpg","image_url":"https://st.onvo.me/media/stories/a.jpg",
               "image_id":null,"caption":"","likes_count":0,"viewers_count":0,"liked":false,"seen":false,
               "expires_at":"2026-06-19T10:00:00Z","created_at":"2026-06-18T10:00:00Z"},
              {"id":"49185","user_id":"34439","username":"vdsb789bmz","display_name":"Saeed Abozeed",
               "avatar_url":"https://cdn.onvo.me/p/saeed.jpg","image_url":"https://st.onvo.me/media/stories/b.jpg",
               "image_id":null,"caption":"hi","likes_count":3,"viewers_count":5,"liked":true,"seen":true,
               "expires_at":"2026-06-19T11:00:00Z","created_at":"2026-06-18T11:00:00Z"},
              {"id":"49186","user_id":"200","username":"alice","display_name":"Alice",
               "avatar_url":"https://i.pravatar.cc/300?u=alice","image_url":"https://st.onvo.me/media/stories/c.jpg",
               "image_id":null,"caption":"","likes_count":1,"viewers_count":2,"liked":false,"seen":false,
               "expires_at":"2026-06-19T12:00:00Z","created_at":"2026-06-18T12:00:00Z"}
            ]}
            """.trimIndent()
        val status = """{"data":{"user":{"id":"$viewerId"}}}"""
        val engine =
            MockEngine { request ->
                val body = if (request.url.encodedPath.endsWith("auth/status")) status else stories
                respond(content = body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }
        return HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            defaultRequest {
                url("http://test.local/")
                contentType(ContentType.Application.Json)
            }
        }
    }

    @Test
    fun parsesAndGroupsFlatStoriesArray() = runTest {
        // Viewer 999 owns none of the stories → both authors become followed rings.
        val repo = StoriesRepositoryImpl(storiesClient("999"), DummyBaseUrl, LocalFileReader())
        val feed = (repo.fetchStoriesFeed(PageCursor.FirstPage) as AppResult.Success).value

        // 3 stories, 2 distinct authors -> 2 grouped rings; one flat page so hasMore=false.
        assertEquals(2, feed.followedStories.size)
        assertTrue(feed.ownStories.isEmpty(), "viewer owns none of these stories")
        assertEquals(false, feed.hasMore, "/v3/stories is a single flat page")

        val saeed = feed.followedStories.first { it.authorUsername == "vdsb789bmz" }
        assertEquals("34439", saeed.authorId)
        assertEquals("https://cdn.onvo.me/p/saeed.jpg", saeed.authorAvatarUrl)
        assertEquals(2, saeed.stories.size)
        assertEquals("https://st.onvo.me/media/stories/a.jpg", saeed.stories.first().mediaUrl)
        assertTrue(saeed.hasUnviewed, "an unseen story => highlighted ring")

        val alice = feed.followedStories.first { it.authorUsername == "alice" }
        assertEquals("200", alice.authorId)
        assertEquals(1, alice.stories.size)
    }

    @Test
    fun splitsTheViewersOwnStoryIntoOwnStories() = runTest {
        // Viewer 34439 owns the two Saeed stories → they go to ownStories, leaving Alice followed.
        val repo = StoriesRepositoryImpl(storiesClient("34439"), DummyBaseUrl, LocalFileReader())
        val feed = (repo.fetchStoriesFeed(PageCursor.FirstPage) as AppResult.Success).value

        assertEquals(2, feed.ownStories.size, "the viewer's own stories are split out")
        assertEquals(1, feed.followedStories.size, "only the other author's ring remains")
        assertEquals("alice", feed.followedStories.first().authorUsername)
    }

    private object DummyBaseUrl : BaseUrlProvider {
        override fun get(): BackendConfig = resolveBackendConfig("http://test.local/", null, null)
    }
}
