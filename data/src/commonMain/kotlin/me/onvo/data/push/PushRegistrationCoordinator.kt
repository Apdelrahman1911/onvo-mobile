package me.onvo.data.push

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.domain.feature.auth.AuthState
import me.onvo.domain.repository.AuthRepository
import me.onvo.domain.repository.DeviceTokenRepository
import me.onvo.platform.push.PushTokenProvider

/**
 * Registers the device's push token with the backend (`POST /v3/devices`) whenever the user is
 * authenticated, and re-registers on FCM token rotation. This is the CONSUMER side of the push
 * plumbing that was previously missing — [PushTokenProvider] and [DeviceTokenRepository] both
 * existed, but nothing connected them, so a freshly minted FCM token was never sent to the server.
 *
 * While authenticated it collects [PushTokenProvider.tokenStream] (the current token, then every
 * rotation) and forwards each value to [DeviceTokenRepository.registerPushToken]. On logout the
 * inner collection is cancelled via `collectLatest`; it resumes on the next sign-in. Desktop emits a
 * null token — the device row is still upserted (the repository omits a null `push_token`), which
 * keeps the session's `last_seen_at` fresh.
 *
 */
class PushRegistrationCoordinator(
    private val authRepository: AuthRepository,
    private val pushTokenProvider: PushTokenProvider,
    private val deviceTokens: DeviceTokenRepository,
    private val platform: String,
    dispatchers: DispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private var started = false

    /** Idempotent: starts the authenticated-gated token-registration loop on first call. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            authRepository.authState
                .map { (it as? AuthState.Authenticated)?.userId }
                .distinctUntilChanged()
                .collectLatest { userId ->
                    if (userId != null) {
                        pushTokenProvider.tokenStream().collect { token ->
                            deviceTokens.registerPushToken(token, platform)
                        }
                    }
                }
        }
    }

    fun shutdown() {
        scope.cancel()
    }
}
