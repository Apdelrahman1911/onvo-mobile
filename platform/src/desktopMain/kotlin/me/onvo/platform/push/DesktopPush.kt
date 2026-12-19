package me.onvo.platform.push

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Desktop: no push SDK. NoOp per DECISIONS.md A.6. */
class DesktopPushTokenProvider : PushTokenProvider {
    override suspend fun currentToken(): String? = null

    override fun tokenStream(): Flow<String?> = MutableStateFlow<String?>(null).asStateFlow()
}

class DesktopPushHandler : PushHandler {
    private val flow = MutableSharedFlow<PushNotification>()

    override fun incomingNotifications(): Flow<PushNotification> = flow
}

actual class PushTokenProviderFactory {
    actual fun create(): PushTokenProvider = DesktopPushTokenProvider()
}

actual class PushHandlerFactory {
    actual fun create(): PushHandler = DesktopPushHandler()
}
