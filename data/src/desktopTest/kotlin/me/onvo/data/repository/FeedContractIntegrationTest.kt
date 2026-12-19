package me.onvo.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.domain.common.PageCursor

/**
 * Feed feature contract — proves the migrated [FeedRepositoryImpl] send/receive/parse against the
 * LOCAL **onvo-new-api** (`/v3`) home-feed critical path: `/feed/home` → MessageDto mapping →
 * like toggle. Toggle-gated (`ONVO_LIVE_TESTS=1`); logs in as the seeded dev account
 * (`you` / `password123`) via [LiveOnvoApi]. Non-destructive — the like is toggled back off.
 *
 * Guards the v3 contract:
 *  - `GET /v3/feed/home` returns `{ data:{ items: MessageDto[], next_cursor, has_more } }`.
 *  - MessageDto hydrates into a domain [me.onvo.domain.feature.feed.Post] with author + counts +
 *    viewer flags.
 *  - `Post.id` is the MESSAGE id — `POST/DELETE /v3/likes { message_id }` round-trips against it and
 *    the read-back `viewer.liked` flips.
 */
class FeedContractIntegrationTest {
    @Test
    fun `home feed parses into domain posts and like toggle round-trips against onvo-new-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] FeedContractIntegrationTest — set ONVO_LIVE_TESTS=1 to run against local onvo-new-api")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val feed = FeedRepositoryImpl(http)

        // 1) Home feed returns hydrated MessageDto items as domain posts.
        val page =
            when (val r = feed.fetchTimeline(PageCursor.FirstPage)) {
                is AppResult.Success -> r.value
                is AppResult.Failure -> fail("fetchTimeline(/feed/home) failed: ${r.error}")
            }
        assertTrue(page.items.isNotEmpty(), "home feed should not be empty (seeded stack has posts)")
        val post = page.items.first()
        assertTrue(post.id.isNotBlank(), "Post.id (message id) must be present")
        assertTrue(post.authorUsername.isNotBlank(), "MessageDto.author must hydrate (username present)")
        // counts + viewer flags are non-null (seeded onto the post from the MessageDto envelope).
        assertTrue(post.engagement.likeCount >= 0, "counts.likes must hydrate")
        val initiallyLiked = post.viewerActions.liked

        // 2) Like toggle round-trip via POST/DELETE /v3/likes { message_id }. Normalize to a known
        // state first so the assertion is deterministic, then assert the read-back viewer flag flips.
        // fetchThread is keyed by the MESSAGE id (post.id) — the real UI navigation contract — and the
        // returned root must be that exact message (so viewer flags are authoritative).
        if (initiallyLiked) feed.unlike(post.id)
        assertTrue(feed.like(post.id) is AppResult.Success, "like should succeed")
        run {
            val liked = (feed.fetchThread(post.id, post.threadId) as AppResult.Success).value.root
            assertEquals(post.id, liked.id, "fetchThread(messageId) root must be the navigated message")
            assertTrue(liked.viewerActions.liked, "post should read back as liked after like()")
        }

        assertTrue(feed.unlike(post.id) is AppResult.Success, "unlike should succeed")
        run {
            val unliked = (feed.fetchThread(post.id, post.threadId) as AppResult.Success).value.root
            assertEquals(false, unliked.viewerActions.liked, "post should read back as NOT liked after unlike()")
        }

        http.close()
    }
}
