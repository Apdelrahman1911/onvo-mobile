package me.onvo.platform.auth

import android.net.Uri
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred

/** At most one browser sign-in may complete. An older timeout cannot cancel a new attempt. */
internal object OnvoOAuthBus {
    private val pending = AtomicReference<CompletableDeferred<OAuthLaunchResult>?>(null)

    fun awaitNext(): CompletableDeferred<OAuthLaunchResult> {
        val deferred = CompletableDeferred<OAuthLaunchResult>()
        pending.getAndSet(deferred)?.complete(OAuthLaunchResult.Cancelled)
        return deferred
    }

    fun deliver(result: OAuthLaunchResult) {
        pending.getAndSet(null)?.complete(result)
    }

    fun cancel(deferred: CompletableDeferred<OAuthLaunchResult>) {
        if (pending.compareAndSet(deferred, null)) deferred.cancel()
    }
}

fun onOAuthRedirectIntent(uriString: String?) {
    val uri = uriString?.let(Uri::parse) ?: return
    if (uri.scheme != "onvo" || uri.host != "oauth" ||
        uri.path !in listOf("/google/callback", "/twitter/callback")) return
    OnvoOAuthBus.deliver(oauthLaunchResult(
        ott = uri.getQueryParameter("ott"),
        nonce = uri.getQueryParameter("nonce"),
        error = uri.getQueryParameter("error"),
        cancelled = uri.getQueryParameter("cancelled"),
    ))
}
