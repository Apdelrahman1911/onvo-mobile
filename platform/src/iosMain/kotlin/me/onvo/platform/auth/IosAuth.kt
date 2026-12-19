@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package me.onvo.platform.auth

import kotlin.coroutines.resume
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLComponents
import platform.Foundation.NSURLQueryItem
import platform.UIKit.UIApplication
import platform.UIKit.UIWindow
import platform.darwin.NSObject

/**
 * Real ASWebAuthenticationSession bridge. The system surface presents the auth page,
 * collects the redirect callback, and resumes the coroutine with the resolved scheme.
 */
class IosWebOAuthLauncher : WebOAuthLauncher {
    override suspend fun launch(
        authorizationUrl: String,
        callbackScheme: String,
    ): OAuthLaunchResult = suspendCancellableCoroutine { cont ->
        val url =
            NSURL.URLWithString(authorizationUrl) ?: run {
                cont.resume(OAuthLaunchResult.Failed("Invalid authorization URL"))
                return@suspendCancellableCoroutine
            }
        val session =
            ASWebAuthenticationSession(
                uRL = url,
                callbackURLScheme = callbackScheme,
                completionHandler = { redirectUrl: NSURL?, error: NSError? ->
                    val result =
                        when {
                            error != null -> {
                                val code = error.code
                                // ASWebAuthenticationSessionErrorCodeCanceledLogin = 1
                                if (code == 1L) {
                                    OAuthLaunchResult.Cancelled
                                } else {
                                    OAuthLaunchResult.Failed(error.localizedDescription)
                                }
                            }
                            redirectUrl != null -> {
                                // Extract code/state/error/cancelled from the redirect's query items
                                // (NSURLComponents percent-decodes), then defer to the shared classifier.
                                val items =
                                    NSURLComponents
                                        .componentsWithURL(redirectUrl, resolvingAgainstBaseURL = false)
                                        ?.queryItems
                                        ?.filterIsInstance<NSURLQueryItem>()

                                fun param(name: String): String? = items?.firstOrNull { it.name == name }?.value
                                oauthLaunchResult(
                                    ott = param("ott"),
                                    nonce = param("nonce"),
                                    error = param("error"),
                                    cancelled = param("cancelled"),
                                )
                            }
                            else -> OAuthLaunchResult.Cancelled
                        }
                    if (cont.isActive) cont.resume(result)
                },
            )
        session.presentationContextProvider = PresentationProvider
        session.prefersEphemeralWebBrowserSession = true
        if (!session.start()) {
            cont.resume(OAuthLaunchResult.Failed("ASWebAuthenticationSession failed to start"))
        }
        cont.invokeOnCancellation { session.cancel() }
    }
}

private object PresentationProvider :
    NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): UIWindow =
        UIApplication.sharedApplication
            .connectedScenes
            .mapNotNull { it as? platform.UIKit.UIWindowScene }
            .flatMap { it.windows }
            .filterIsInstance<UIWindow>()
            .firstOrNull { it.isKeyWindow() }
            ?: UIApplication.sharedApplication.keyWindow
            ?: UIWindow()
}

class IosAppleSignInLauncher : AppleSignInLauncher {
    override suspend fun launch(): AppleSignInResult =
        AppleSignInResult.Failed("ASAuthorizationAppleIDProvider bridge pending dedicated session setup")
}

actual class WebOAuthLauncherFactory {
    actual fun create(): WebOAuthLauncher = IosWebOAuthLauncher()
}

actual class AppleSignInLauncherFactory {
    actual fun create(): AppleSignInLauncher = IosAppleSignInLauncher()
}
