package me.onvo.platform.auth

import com.sun.net.httpserver.HttpServer
import java.awt.Desktop as AwtDesktop
import java.net.InetSocketAddress
import java.net.URI
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Desktop OAuth uses the system browser. Two flows are supported:
 *
 *   1. If the backend supports a loopback redirect URI (e.g.
 *      `http://127.0.0.1:<port>/redirect`), the [authorizationUrl] should encode it.
 *      We spin up an embedded HttpServer on a random free port and wait for the
 *      provider's redirect.
 *
 *   2. If the backend hard-codes the mobile `onvo://redirect` scheme, the system
 *      browser cannot dispatch to a Kotlin process; the user must manually return
 *      to the app once the provider screen closes. We surface this as Completed
 *      after the browser launches and let the AuthRepository poll
 *      `/v2/auth/status`. The user message describes the manual step.
 *
 * The scheme being passed in is [callbackScheme] = "onvo". Backend-side coordination
 * is needed for the loopback path. See OPEN_DECISIONS.md OD-029.
 */
class DesktopWebOAuthLauncher : WebOAuthLauncher {
    override suspend fun launch(
        authorizationUrl: String,
        callbackScheme: String,
    ): OAuthLaunchResult = withContext(Dispatchers.IO) {
        try {
            if (!(
                    AwtDesktop.isDesktopSupported() &&
                        AwtDesktop.getDesktop().isSupported(AwtDesktop.Action.BROWSE)
                )
            ) {
                return@withContext OAuthLaunchResult.Failed("Desktop.browse not supported on this OS")
            }

            // Detect a loopback callback in the URL. If present, spin up a local HTTP server
            // that completes once the provider redirects.
            val loopbackPort = extractLoopbackPort(authorizationUrl)
            if (loopbackPort != null) {
                runLoopbackFlow(authorizationUrl, loopbackPort)
            } else {
                // No loopback redirect in the URL → the system browser can't hand the redirect
                // (and its `code`) back to this process, so the `/v3` exchange can't be driven.
                // Open the browser anyway, but report failure rather than a code-less "completed".
                AwtDesktop.getDesktop().browse(URI(authorizationUrl))
                OAuthLaunchResult.Failed("Desktop OAuth needs a loopback redirect URI to capture the code")
            }
        } catch (t: Throwable) {
            OAuthLaunchResult.Failed(t.message.orEmpty())
        }
    }

    private suspend fun runLoopbackFlow(
        authorizationUrl: String,
        port: Int,
    ): OAuthLaunchResult {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", port), 0)
        val deferred = kotlinx.coroutines.CompletableDeferred<OAuthLaunchResult>()
        server.createContext("/redirect") { exchange ->
            try {
                val response = "<html><body>You can close this window.</body></html>".toByteArray()
                exchange.sendResponseHeaders(200, response.size.toLong())
                exchange.responseBody.use { it.write(response) }
                val params = parseQueryParams(exchange.requestURI.rawQuery)
                val result =
                    oauthLaunchResult(
                        ott = params["ott"],
                        nonce = params["nonce"],
                        error = params["error"],
                        cancelled = params["cancelled"],
                    )
                deferred.complete(result)
            } catch (t: Throwable) {
                deferred.complete(OAuthLaunchResult.Failed(t.message.orEmpty()))
            } finally {
                exchange.close()
            }
        }
        server.executor = null
        server.start()
        return try {
            AwtDesktop.getDesktop().browse(URI(authorizationUrl))
            withTimeoutOrNull(5.minutes) { deferred.await() } ?: OAuthLaunchResult.Cancelled
        } finally {
            server.stop(0)
        }
    }

    /** Split a redirect's raw query (`a=1&b=2`) into a percent-decoded key→value map. */
    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()

        fun decode(s: String) = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
        return rawQuery
            .split('&')
            .mapNotNull { pair ->
                if (pair.isBlank()) return@mapNotNull null
                val idx = pair.indexOf('=')
                if (idx < 0) decode(pair) to "" else decode(pair.substring(0, idx)) to decode(pair.substring(idx + 1))
            }.toMap()
    }

    private fun extractLoopbackPort(url: String): Int? {
        // N7: the loopback redirect_uri is percent-encoded inside the authorization URL
        // (`127.0.0.1%3A<port>`), so the literal "127.0.0.1:" never appears in the raw string —
        // this returned null and the flow fell through to a premature `Completed`. Search the
        // DECODED URL so a configured loopback redirect is actually detected.
        val decoded = runCatching { java.net.URLDecoder.decode(url, "UTF-8") }.getOrDefault(url)
        val needle = "127.0.0.1:"
        val idx = decoded.indexOf(needle)
        if (idx < 0) return null
        val portStart = idx + needle.length
        val portEnd = decoded.substring(portStart).indexOfFirst { !it.isDigit() }
        val raw =
            if (portEnd < 0) {
                decoded.substring(portStart)
            } else {
                decoded.substring(portStart, portStart + portEnd)
            }
        return raw.toIntOrNull()
    }
}

class DesktopAppleSignInLauncher : AppleSignInLauncher {
    override suspend fun launch(): AppleSignInResult = AppleSignInResult.NotSupportedOnPlatform
}

actual class WebOAuthLauncherFactory {
    actual fun create(): WebOAuthLauncher = DesktopWebOAuthLauncher()
}

actual class AppleSignInLauncherFactory {
    actual fun create(): AppleSignInLauncher = DesktopAppleSignInLauncher()
}
