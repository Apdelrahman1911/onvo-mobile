package me.onvo.ui.feature.drawing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.multiplatform.webview.jsbridge.IJsMessageHandler
import com.multiplatform.webview.jsbridge.JsMessage
import com.multiplatform.webview.jsbridge.rememberWebViewJsBridge
import com.multiplatform.webview.web.LoadingState
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.WebViewNavigator
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewStateWithHTMLData
import kotlinx.coroutines.delay

/** KMP preview/iOS host uses the already installed WebView library; Android
 * uses its stricter retained native host and never needs this adapter. */
@Composable
internal fun PortableDrawingCanvas(document: DrawingDocument, modifier: Modifier) {
    key(document.platformGeneration) { PortableStudio(document, modifier) }
}

@Composable
private fun PortableStudio(document: DrawingDocument, modifier: Modifier) {
    val state = rememberWebViewStateWithHTMLData(DRAWING_HTML)
    val navigator = rememberWebViewNavigator()
    val bridge = rememberWebViewJsBridge(navigator)
    val channel: (String) -> Unit = remember(document, navigator) { { payload: String -> navigator.evaluateJavaScript("void window.onvoDrawing?.command($payload)") } }
    val handler = remember(document, channel) { object : IJsMessageHandler {
        override fun methodName() = "onvoDrawingMessage"
        override fun handle(message: JsMessage, navigator: WebViewNavigator?, callback: (String) -> Unit) { if (document.send === channel) document.receive(message.params); callback("{}") }
    } }
    DisposableEffect(document, bridge, navigator) {
        bridge.register(handler)
        document.send = channel
        onDispose { bridge.unregister(handler); if (document.send === channel) document.send = null }
    }
    LaunchedEffect(state.loadingState) {
        if (state.loadingState is LoadingState.Finished) {
            // The library injects its bridge at load completion. Drain startup
            // messages after that injection; no continuing polling is needed.
            repeat(5) { delay(100); navigator.evaluateJavaScript("window.onvoDrawingFlush?.();void 0;") }
        }
    }
    WebView(state = state, navigator = navigator, webViewJsBridge = bridge, captureBackPresses = false, modifier = modifier)
}
