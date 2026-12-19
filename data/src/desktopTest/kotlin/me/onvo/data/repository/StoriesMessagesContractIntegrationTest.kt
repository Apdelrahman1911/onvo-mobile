package me.onvo.data.repository

import kotlin.test.Test
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.messaging.InboxTab
import me.onvo.platform.storage.LocalFileReader

/**
 * Live contract for the migrated (onvo-new-api `/v3`) Stories + Messaging repos (toggle-gated, seeded
 * dev `you` / `password123`).
 *
 * Exercises the read paths that must parse against the real server:
 *  - `StoriesRepository.fetchStoriesFeed` → `GET /v3/stories` (flat array, grouped client-side);
 *  - all three inbox tabs → `GET /v3/posts/inbox` (Inbox/Archive reuse the inbox feed) + `/posts/sent`
 *    (Sent). The seeded `you` account's buckets may be empty but must be valid, parseable responses.
 */
class StoriesMessagesContractIntegrationTest {
    @Test
    fun `stories feed and inbox tabs parse against onvo-new-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] StoriesMessagesContractIntegrationTest — set ONVO_LIVE_TESTS=1")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val stories = StoriesRepositoryImpl(http = http, baseUrlProvider = LiveOnvoApi.baseUrlProvider(), fileReader = LocalFileReader())
        val messages = MessagingRepositoryImpl(http)

        // The stories tray (flat /v3/stories, grouped + own-story split client-side) parses.
        ok("stories.fetchStoriesFeed", stories.fetchStoriesFeed(PageCursor.FirstPage))

        // All three inbox buckets must parse against v3 (Inbox/Archive → /posts/inbox, Sent → /posts/sent).
        ok("inbox(Inbox)", messages.fetchInbox(InboxTab.Inbox, PageCursor.FirstPage))
        ok("inbox(Sent)", messages.fetchInbox(InboxTab.Sent, PageCursor.FirstPage))
        ok("inbox(Archive)", messages.fetchInbox(InboxTab.Archive, PageCursor.FirstPage))

        http.close()
    }

    private fun <T> ok(
        name: String,
        r: AppResult<T, AppError>,
    ): T = when (r) {
        is AppResult.Success -> r.value
        is AppResult.Failure -> fail("$name failed against onvo-new-api: ${r.error}")
    }
}
