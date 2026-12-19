package me.onvo.platform.push

import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await

class AndroidPushTokenProvider : PushTokenProvider {
    override suspend fun currentToken(): String? = try {
        FirebaseMessaging.getInstance().token.await()
    } catch (t: Throwable) {
        // CrashReporter would log; this layer just returns null
        null
    }

    // M43: emit the current token, then forward every FCM token rotation. A
    // FirebaseMessagingService.onNewToken (the producer — see note on IncomingTokenChannel) pushes
    // into IncomingTokenChannel, so DeviceTokenRepository re-registers the rotated token instead of
    // the stream emitting once and going silent.
    override fun tokenStream(): Flow<String?> = flow {
        emit(currentToken())
        emitAll(IncomingTokenChannel.flow)
    }
}

/**
 * FCM token-rotation bus (M43). `replay = 1` so a rotation delivered before [tokenStream] is being
 * collected (e.g. during cold start) is still seen by the first collector.
 *
 */
internal object IncomingTokenChannel {
    val flow = MutableSharedFlow<String>(replay = 1, extraBufferCapacity = 4)
}

// Only explicit taps enter this queue. A launch can precede session restoration,
// and a consumed tap must not replay on the next sign-in.
private val taps = Channel<PushNotification>(Channel.CONFLATED)

fun handleNotificationTap(intent: android.content.Intent?) {
    if (intent?.action != android.content.Intent.ACTION_MAIN) return
    val keys = listOf("type", "kind", "post_id", "message_id", "target_id", "actor_id", "actor_username", "recipient_id")
    val fields = keys.mapNotNull { key -> intent.getStringExtra(key)?.let { key to it } }.toMap()
    val type = fields["type"] ?: return
    taps.trySend(PushNotification(null, null, type, null, fields["target_id"], fields))
}

class AndroidPushHandler : PushHandler {
    override fun incomingNotifications(): Flow<PushNotification> = taps.receiveAsFlow()
}

actual class PushTokenProviderFactory {
    actual fun create(): PushTokenProvider = AndroidPushTokenProvider()
}

actual class PushHandlerFactory {
    actual fun create(): PushHandler = AndroidPushHandler()
}
