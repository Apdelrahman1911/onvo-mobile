package me.onvo.platform.push

import kotlinx.coroutines.flow.Flow

/**
 * Push-notification token + delivery handler. Per DECISIONS.md A.6 / table:
 * - Android: FCM
 * - iOS: APNs + Firebase
 * - Desktop: no-op (returns null token; backend gets `platform: "desktop"`)
 */
interface PushTokenProvider {
    suspend fun currentToken(): String?

    fun tokenStream(): Flow<String?>
}

interface PushHandler {
    /** Per-platform: foreground / background / cold-start handling routed to a common Flow. */
    fun incomingNotifications(): Flow<PushNotification>
}

/**
 * Tolerant payload — parses what's there, ignores what isn't. See ARCHITECTURE.md §5.3.
 */
data class PushNotification(
    val title: String?,
    val body: String?,
    val type: String?, // "post" | "message" | "story" | "follow" | "reply" | other
    val route: String?, // screen identifier
    val entityId: String?, // id of relevant entity
    val raw: Map<String, String>,
)

expect class PushTokenProviderFactory() {
    fun create(): PushTokenProvider
}

expect class PushHandlerFactory() {
    fun create(): PushHandler
}
