package me.onvo.data.repository

import io.ktor.client.request.get
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.platform.storage.LocalFileReader

/**
 * User feature contract — proves the migrated [UserRepositoryImpl] against the LOCAL **onvo-new-api**
 * (`/v3`) profile + follow critical path. Toggle-gated (`ONVO_LIVE_TESTS=1`); logs in as the seeded
 * dev account (`you` / `password123`) via [LiveOnvoApi]. Non-destructive — the follow is undone.
 *
 * Guards the v3 contract:
 *  - `GET /v3/auth/status` → own [me.onvo.domain.feature.profile.CurrentUser] (`fetchCurrentUser`).
 *  - `GET /v3/users/:id` → domain [me.onvo.domain.feature.profile.User] with abbreviated counts +
 *    viewer flags (`fetchUser`).
 *  - `POST`/`DELETE /v3/follows { target }` → `{ data:{ following } }`: follow then unfollow against a
 *    suggested user, asserting the target profile's `viewer.is_following` flips true → false.
 */
class UserContractIntegrationTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    @Test
    fun `own profile loads and follow-unfollow flips the following flag against onvo-new-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] UserContractIntegrationTest — set ONVO_LIVE_TESTS=1 to run against local onvo-new-api")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        // LocalFileReader is only used by the (backend-gap) upload path, never exercised here.
        val repo = UserRepositoryImpl(http, LiveOnvoApi.baseUrlProvider(), LocalFileReader())

        // 1) Own profile via GET /v3/auth/status.
        val me =
            when (val r = repo.fetchCurrentUser()) {
                is AppResult.Success -> r.value
                is AppResult.Failure -> fail("fetchCurrentUser(/auth/status) failed: ${r.error}")
            }
        assertTrue(me.user.id.isNotBlank(), "own user id must hydrate from /auth/status")
        assertTrue(me.user.username.isNotBlank(), "own username must hydrate from /auth/status")

        // 2) Pick a follow target from GET /v3/users/suggested (active accounts the caller doesn't
        // already follow, excluding self). Skip cleanly if the seed has no suggestion.
        val targetId = firstSuggestedUserId(http)
        if (targetId == null) {
            println("[skip] no suggested user available to follow — seed has none")
            http.close()
            return@runBlocking
        }

        // 3) fetchUser(target) must hydrate into a domain User (counts abbreviated, viewer flags present).
        val before =
            when (val r = repo.fetchUser(id = targetId)) {
                is AppResult.Success -> r.value
                is AppResult.Failure -> fail("fetchUser($targetId) failed: ${r.error}")
            }
        assertTrue(before.id.isNotBlank(), "fetched profile id must be present")

        // 4) follow → the target profile reads back is_following = true.
        assertTrue(repo.follow(targetId) is AppResult.Success, "follow($targetId) should succeed")
        run {
            val afterFollow = (repo.fetchUser(id = targetId) as AppResult.Success).value
            assertTrue(afterFollow.isFollowing, "viewer.is_following must be true after follow()")
        }

        // 5) unfollow → the target profile reads back is_following = false (the {following} flip).
        assertTrue(repo.unfollow(targetId) is AppResult.Success, "unfollow($targetId) should succeed")
        run {
            val afterUnfollow = (repo.fetchUser(id = targetId) as AppResult.Success).value
            assertTrue(!afterUnfollow.isFollowing, "viewer.is_following must be false after unfollow()")
        }

        http.close()
    }

    /** Hit `GET /v3/users/suggested` directly and return the first user id (or null). */
    private suspend fun firstSuggestedUserId(http: io.ktor.client.HttpClient): String? {
        val res = http.get { url("users/suggested") }
        val raw = res.bodyAsText()
        if (res.status.value !in 200..299) return null
        val data = runCatching { json.parseToJsonElement(raw).jsonObject["data"]?.jsonArray }.getOrNull() ?: return null
        return data
            .firstOrNull()
            ?.let { runCatching { it.jsonObject["id"]?.jsonPrimitive?.content }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
    }
}
