package me.onvo.data.repository

import io.ktor.client.HttpClient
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
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.domain.common.PageCursor
import me.onvo.domain.repository.ReportTarget
import me.onvo.platform.storage.LocalFileReader

/**
 * Mutation contract — proves the migrated write paths against LOCAL **onvo-new-api** (`/v3`).
 * Toggle-gated (`ONVO_LIVE_TESTS=1`); logs in as the seeded dev account via [LiveOnvoApi]. Reversible:
 * follow→unfollow round-trip (cleaned up) and a report row (harmless local insert).
 *
 * Guards the v3 contract:
 *  - follow:  `POST /v3/follows { target }`; unfollow uses the DELETE verb (idempotent).
 *  - report:  `POST /v3/reports { target_type, target_id, reason? }`.
 *
 * The follow target id is resolved DYNAMICALLY at runtime from `GET /v3/users/suggested` (≠ the logged-
 * in user) exactly like `UserContractIntegrationTest` — no hardcoded seed ids — so it survives a
 * reseed. The "is it in my following list?" check uses the caller's OWN id from `GET /v3/auth/status`.
 */
class MutationContractIntegrationTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    @Test
    fun `follow-unfollow round trip and report against onvo-new-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] MutationContractIntegrationTest — set ONVO_LIVE_TESTS=1")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val users = UserRepositoryImpl(http = http, baseUrlProvider = LiveOnvoApi.baseUrlProvider(), fileReader = LocalFileReader())
        val reporting = ReportingRepositoryImpl(http)

        // The caller's own id (to read back its following list).
        val me =
            when (val r = users.fetchCurrentUser()) {
                is AppResult.Success -> r.value.user.id
                is AppResult.Failure -> fail("fetchCurrentUser failed: ${r.error}")
            }

        // A real follow target ≠ self, resolved at runtime (no hardcoded seed id).
        val target = firstSuggestedUserId(http, excludeId = me)
        if (target == null) {
            println("[skip] no suggested user available to follow — seed has none")
            http.close()
            return@runBlocking
        }

        // Clean state, then follow and confirm membership in the caller's following list.
        users.unfollow(target)
        ok("follow($target)", users.follow(target))
        assertTrue(followingIds(users, me).contains(target), "after follow(), following must contain $target")

        // Unfollow must REMOVE — confirm it's gone.
        ok("unfollow($target)", users.unfollow(target))
        assertTrue(!followingIds(users, me).contains(target), "after unfollow(), following must NOT contain $target")

        // Report the target USER account; harmless local row (POST /v3/reports { target_type:"user" }).
        ok("report($target)", reporting.report(ReportTarget.User, target, "automated parity contract test"))

        http.close()
    }

    private suspend fun followingIds(
        users: UserRepositoryImpl,
        ownId: String,
    ): List<String> = when (val r = users.fetchFollowing(ownId, PageCursor.FirstPage)) {
        is AppResult.Success -> r.value.items.map { it.id }
        is AppResult.Failure -> fail("fetchFollowing($ownId) failed: ${r.error}")
    }

    /** First suggested user id ≠ [excludeId], or null if the seed offers none. */
    private suspend fun firstSuggestedUserId(
        http: HttpClient,
        excludeId: String,
    ): String? {
        val res = http.get { url("users/suggested") }
        val raw = res.bodyAsText()
        if (res.status.value !in 200..299) return null
        val data = runCatching { json.parseToJsonElement(raw).jsonObject["data"]?.jsonArray }.getOrNull() ?: return null
        return data
            .mapNotNull { runCatching { it.jsonObject["id"]?.jsonPrimitive?.content }.getOrNull() }
            .firstOrNull { it.isNotBlank() && it != excludeId }
    }

    private fun <T> ok(
        name: String,
        r: AppResult<T, AppError>,
    ): T = when (r) {
        is AppResult.Success -> r.value
        is AppResult.Failure -> fail("$name failed against onvo-new-api: ${r.error}")
    }
}
