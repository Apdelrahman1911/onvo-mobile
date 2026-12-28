@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package me.onvo.feature.player.host

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.UIKitView
import kotlin.time.TimeSource
import kotlinx.cinterop.readValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.onvo.play.session.GameSession
import me.onvo.play.session.PageConnection
import me.onvo.play.session.PagePort
import me.onvo.play.session.connect
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.WebKit.WKContentRuleListStore
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKUserScript
import platform.WebKit.WKUserScriptInjectionTime
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

/** Isolated HTML document ready to run inside [IosWebGameHost]. */
internal class IosGameDocument(
    val html: String,
    val title: String,
) : GameDocument {
    override fun close() = Unit
}

/**
 * Sandboxed iOS `WKWebView` game host matching ONVO 4.0 security rules (`apps/ios/README.md`):
 * - Non-persistent data store (zero ONVO auth tokens or shared cookies).
 * - Blocks all external network loads via `WKContentRuleList` AND `WKNavigationDelegate`;
 *   without the compiled content rule list, no game starts.
 * - Relays ONVO game messages between the isolated page and [GameSession], and tracks
 *   trusted input timestamps for PlayActivity idle cutoffs.
 */
internal class IosWebGameHost(
    private val session: GameSession,
) : GameHost {
    override var onStop: (() -> Unit)? = null
    override var presence: GameHost.Presence = GameHost.Presence.Covered
        set(value) {
            if (field == value) return
            field = value
            updateSuspension()
        }
    override var isAsleep: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            updateSuspension()
        }

    private var document: IosGameDocument? = null
    private var connection: PageConnection? = null
    private var isSuspended = false
    private var lastInputMark: TimeSource.Monotonic.ValueTimeMark? = null
    private var pendingAck: CompletableDeferred<Unit>? = null
    override val hasPage: Boolean get() = document != null
    override val idleMs: Long? get() = lastInputMark?.elapsedNow()?.inWholeMilliseconds

    private val port =
        object : PagePort {
            override var onMessage: ((message: String, gesture: Boolean) -> Unit)? = null

            override suspend fun send(messages: List<String>) {
                val batch = messages.joinToString(prefix = "[", postfix = "]", separator = ",")
                val encoded = Json.encodeToString(batch)
                val ack = CompletableDeferred<Unit>()
                withContext(Dispatchers.Main) {
                    pendingAck = ack
                    webView.evaluateJavaScript("window.__onvoPush && window.__onvoPush($encoded);") { _, error ->
                        if (error != null) {
                            ack.completeExceptionally(IllegalStateException(error.localizedDescription))
                        }
                    }
                }
                ack.await()
            }
        }

    private val bridgeHandler =
        object : NSObject(), WKScriptMessageHandlerProtocol {
            override fun userContentController(
                userContentController: WKUserContentController,
                didReceiveScriptMessage: WKScriptMessage,
            ) {
                val raw = didReceiveScriptMessage.body as? String ?: return
                when {
                    raw == "i" -> lastInputMark = TimeSource.Monotonic.markNow()
                    raw == "c" -> {
                        connection?.close()
                        connection = session.connect(port)
                    }
                    raw == "a" -> {
                        pendingAck?.complete(Unit)
                        pendingAck = null
                    }
                    raw.startsWith("m1") -> {
                        lastInputMark = TimeSource.Monotonic.markNow()
                        port.onMessage?.invoke(raw.substring(2), presence == GameHost.Presence.Interactive)
                    }
                    raw.startsWith("m0") -> {
                        port.onMessage?.invoke(raw.substring(2), false)
                    }
                }
            }
        }

    val webView: WKWebView =
        WKWebView(
            frame = CGRectZero.readValue(),
            configuration =
                WKWebViewConfiguration().apply {
                    websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore()
                    allowsInlineMediaPlayback = true
                    userContentController.addUserScript(
                        WKUserScript(
                            source = RELAY_AND_ACTIVITY_SCRIPT,
                            injectionTime = WKUserScriptInjectionTime.WKUserScriptInjectionTimeAtDocumentStart,
                            forMainFrameOnly = true,
                        ),
                    )
                    userContentController.addScriptMessageHandler(bridgeHandler, name = BRIDGE_HANDLER)
                },
        ).apply {
            opaque = true
            scrollView.scrollEnabled = false
        }

    private val navGuard =
        object : NSObject(), WKNavigationDelegateProtocol {
            override fun webView(
                webView: WKWebView,
                decidePolicyForNavigationAction: WKNavigationAction,
                decisionHandler: (WKNavigationActionPolicy) -> Unit,
            ) {
                val url = decidePolicyForNavigationAction.request.URL?.absoluteString.orEmpty()
                val allowed = url == "about:blank" || url.startsWith("data:") || url.startsWith("onvo-game:")
                decisionHandler(
                    if (allowed) {
                        WKNavigationActionPolicy.WKNavigationActionPolicyAllow
                    } else {
                        WKNavigationActionPolicy.WKNavigationActionPolicyCancel
                    },
                )
            }

            override fun webViewWebContentProcessDidTerminate(webView: WKWebView) {
                connection?.close()
                connection = null
                onStop?.invoke()
            }
        }

    init {
        webView.navigationDelegate = navGuard
    }

    private fun updateSuspension() {
        val sleeps = presence == GameHost.Presence.Paused || isAsleep
        if (sleeps != isSuspended) {
            isSuspended = sleeps
            session.setPageSuspended(sleeps)
        }
    }

    override fun load(document: GameDocument) {
        val doc = document as? IosGameDocument ?: return
        connection?.close()
        connection = null
        pendingAck?.cancel()
        pendingAck = null
        this.document = doc
        // Compile strict block-all-network WKContentRuleList BEFORE loading any game HTML.
        WKContentRuleListStore.defaultStore()?.compileContentRuleListForIdentifier(
            identifier = "me.onvo.play.block-network",
            encodedContentRuleList = BLOCK_ALL_NETWORK_RULES,
        ) { ruleList, _ ->
            if (ruleList == null) {
                onStop?.invoke()
                return@compileContentRuleListForIdentifier
            }
            webView.configuration.userContentController.removeAllContentRuleLists()
            webView.configuration.userContentController.addContentRuleList(ruleList)
            webView.loadHTMLString(doc.html, baseURL = NSURL.URLWithString("onvo-game://sandbox/"))
        }
    }

    override fun unload() {
        connection?.close()
        connection = null
        pendingAck?.cancel()
        pendingAck = null
        document?.close()
        document = null
        webView.stopLoading()
        webView.loadHTMLString("", baseURL = null)
    }

    override fun tearDown() {
        onStop = null
        unload()
        webView.configuration.userContentController.removeScriptMessageHandlerForName(BRIDGE_HANDLER)
        webView.navigationDelegate = null
    }

    private companion object {
        const val BRIDGE_HANDLER = "onvo"
        const val RELAY_AND_ACTIVITY_SCRIPT =
            """(() => {
              const handler = webkit.messageHandlers.onvo;
              if (!handler) return;
              const native = handler.postMessage.bind(handler);
              const { stringify, parse } = JSON;
              const now = performance.now.bind(performance);
              let post, touched = -Infinity, lastInput = -Infinity;
              for (const type of ['pointerup', 'touchend', 'keydown']) {
                addEventListener(type, (e) => { if (e.isTrusted) touched = now(); }, { capture: true, passive: true });
              }
              for (const type of ['pointerdown', 'pointermove', 'keydown']) {
                addEventListener(type, (e) => {
                  if (!e.isTrusted || now() - lastInput < 1000) return;
                  lastInput = now();
                  native('i');
                }, { capture: true, passive: true });
              }
              addEventListener('click', (e) => e.composedPath()[0]?.type === 'file' && e.preventDefault(), true);
              function receive({ data }) {
                let text;
                try { text = stringify(data); } catch { return; }
                if (typeof text !== 'string' || text.length > 262144) return;
                native((now() - touched < 2000 ? 'm1' : 'm0') + text);
                const t = data && data.type;
                if (t === 'room' || t === 'chat' || t === 'profile') touched = -Infinity;
              }
              window.__onvoPush = (batch) => {
                try { for (const msg of parse(batch)) if (post) post(msg); } finally { native('a'); }
              };
              addEventListener('load', function connect(e) {
                if (!e.isTrusted) return;
                removeEventListener('load', connect);
                const channel = new MessageChannel();
                post = channel.port1.postMessage.bind(channel.port1);
                channel.port1.onmessage = receive;
                postMessage('onvo:init', '*', [channel.port2]);
                native('c');
              });
            })();"""
        const val BLOCK_ALL_NETWORK_RULES =
            """[{"trigger":{"url-filter":".*","resource-type":["document","image","style-sheet","script","font","raw","svg-document","media","popup","ping","fetch","websocket"]},"action":{"type":"block"}}]"""
    }
}

@Composable
actual fun GameHostView(
    host: GameHost,
    modifier: Modifier,
) {
    val iosHost = host as? IosWebGameHost
    if (iosHost != null) {
        UIKitView(
            factory = { iosHost.webView },
            modifier = modifier.fillMaxSize(),
        )
    } else {
        Box(modifier.fillMaxSize().background(Color.Black))
    }
}
