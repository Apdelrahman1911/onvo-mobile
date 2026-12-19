package me.onvo.data.repository

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlinx.coroutines.runBlocking
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.data.LiveOnvoApi
import me.onvo.platform.storage.LocalFileReader

/**
 * Contract for push-token registration + inbox-rules read + account-control notify against LOCAL
 * **onvo-new-api** (`/v3`). Toggle-gated (`ONVO_LIVE_TESTS=1`); logs in as the seeded dev account.
 *
 *  - push token: migrated to the **devices** module — `POST /v3/devices { push_token, platform }`
 *    (replaces the legacy `POST /v2/status/update`). Must succeed.
 *  - inbox rules: read from the settings `inbox` preferences blob (`GET /v3/settings`). Must succeed.
 *  - account-control notify: TRUE BACKEND GAP — the legacy `POST /v2/notify` opt-in has NO `/v3`
 *    equivalent, so [UserRepositoryImpl.requestAccountControlNotify] returns a clean
 *    `AppError.Network.ClientError(404)`. This test ASSERTS that documented gap.
 */
class PushNotifyRulesContractIntegrationTest {
    @Test
    fun `push token registers and inbox rules read against onvo-new-api`() = runBlocking {
        if (!LiveOnvoApi.enabled) {
            println("[skip] PushNotifyRulesContractIntegrationTest — set ONVO_LIVE_TESTS=1")
            return@runBlocking
        }
        val http = LiveOnvoApi.loggedInClient()
        val deviceTokens = DeviceTokenRepositoryImpl(http)
        val messages = MessagingRepositoryImpl(http)
        val users = UserRepositoryImpl(http = http, baseUrlProvider = LiveOnvoApi.baseUrlProvider(), fileReader = LocalFileReader())

        // POST /v3/devices — push-token registration (migrated devices module).
        ok("registerPushToken", deviceTokens.registerPushToken("fake-fcm-token-it", "android"))

        // GET /v3/settings → inbox-rules read.
        ok("fetchInboxRules", messages.fetchInboxRules())

        // requestAccountControlNotify is a documented backend gap (no /v3 endpoint) → clean 404.
        ok("fetchCurrentUser", users.fetchCurrentUser())
        val notifyError =
            when (val r = users.requestAccountControlNotify()) {
                is AppResult.Failure -> r.error
                is AppResult.Success -> fail("requestAccountControlNotify should report the documented backend gap, but succeeded")
            }
        val clientError =
            notifyError as? AppError.Network.ClientError
                ?: fail("requestAccountControlNotify should fail with Network.ClientError(404), got: $notifyError")
        assertEquals(404, clientError.statusCode, "account-control notify has no /v3 endpoint — documented 404 gap")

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
