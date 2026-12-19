package me.onvo.platform.auth

import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.withTimeoutOrNull
import me.onvo.platform.AppContextHolder

class AndroidWebOAuthLauncher : WebOAuthLauncher {
    /**
     * Real callback bridge: launches Custom Tabs and suspends on a [OnvoOAuthBus]
     * deferred resolved by [onOAuthRedirectIntent] when the host Activity receives
     * the `onvo://oauth` intent. A 5-minute timeout caps stuck flows.
     */
    override suspend fun launch(
        authorizationUrl: String,
        callbackScheme: String,
    ): OAuthLaunchResult {
        val context =
            AppContextHolder.peek() ?: return OAuthLaunchResult.Failed(
                "Application context not available",
            )
        val deferred = OnvoOAuthBus.awaitNext()
        return try {
            val intent = CustomTabsIntent.Builder().build()
            intent.intent.flags = intent.intent.flags or android.content.Intent.FLAG_ACTIVITY_NEW_TASK
            intent.launchUrl(context, Uri.parse(authorizationUrl))
            withTimeoutOrNull(5.minutes) { deferred.await() }
                ?: OAuthLaunchResult.Cancelled
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            OAuthLaunchResult.Failed("Could not open browser")
        } finally {
            OnvoOAuthBus.cancel(deferred)
        }
    }
}

actual class WebOAuthLauncherFactory {
    actual fun create(): WebOAuthLauncher = AndroidWebOAuthLauncher()
}
