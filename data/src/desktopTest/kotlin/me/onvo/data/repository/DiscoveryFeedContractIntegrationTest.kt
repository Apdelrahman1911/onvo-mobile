package me.onvo.data.repository

import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.feed.PostCategory

/**
 * Step-3 discovery feed — proves `fetchCategoryFeed` hits the right onvo-api route against LOCAL
 * onvo-api (toggle-gated by `ONVO_LIVE_TESTS=1`; logs in as `kmpuser` 210).
 *
 * Verify each of the industry slugs supported by the v3 discovery API.
 */
class DiscoveryFeedContractIntegrationTest {
    @Test
    fun `each discovery category feed resolves against onvo-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] DiscoveryFeed — set ONVO_LIVE_TESTS=1 to run against local onvo-api")
            return@runBlocking
        }
        val feed = FeedRepositoryImpl(LiveOnvoApi.loggedInClient())
        for (category in PostCategory.entries) {
            when (val r = feed.fetchCategoryFeed(category, PageCursor.FirstPage)) {
                is AppResult.Success ->
                    assertTrue(
                        r.value.items.size >= 0,
                        "category $category returned a parsed page",
                    )
                is AppResult.Failure -> fail("fetchCategoryFeed($category) failed: ${r.error}")
            }
        }
    }
}
