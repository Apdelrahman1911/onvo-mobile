package me.onvo.platform.push

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** APNs/Firebase bridging from Swift wires into IosIncomingPushChannel.flow in Phase 10. */
object IosIncomingPushChannel {
    val flow = MutableSharedFlow<PushNotification>(extraBufferCapacity = 16)
}

class IosPushTokenProvider : PushTokenProvider {
    override suspend fun currentToken(): String? = null

    override fun tokenStream(): Flow<String?> = MutableStateFlow<String?>(null).asStateFlow()
}

class IosPushHandler : PushHandler {
    override fun incomingNotifications(): Flow<PushNotification> = IosIncomingPushChannel.flow
}

actual class PushTokenProviderFactory {
    actual fun create(): PushTokenProvider = IosPushTokenProvider()
}

actual class PushHandlerFactory {
    actual fun create(): PushHandler = IosPushHandler()
}
