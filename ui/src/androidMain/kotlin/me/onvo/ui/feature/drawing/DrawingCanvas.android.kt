package me.onvo.ui.feature.drawing

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream
import java.lang.ref.WeakReference
import java.util.WeakHashMap

private class CanvasMessages(document: DrawingDocument, web: WebView) {
    private val document = WeakReference(document)
    private val web = WeakReference(web)
    @JavascriptInterface fun postMessage(value: String) {
        if (value.length > 4 * 1024 * 1024 + 1024) return
        web.get()?.post {
            val target = document.get()
            if (target != null && target.platformHandle === web.get()) target.receive(value)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal actual fun DrawingCanvas(document: DrawingDocument, modifier: Modifier) {
    val context = LocalContext.current
    val view = remember(document, document.platformGeneration) {
        (document.platformHandle as? WebView) ?: WebView(context).also { web ->
            web.setBackgroundColor(Color.rgb(36, 36, 40))
            web.settings.javaScriptEnabled = true
            web.settings.useWideViewPort = true
            web.settings.loadWithOverviewMode = false
            web.settings.setSupportZoom(false)
            web.settings.builtInZoomControls = false
            web.settings.displayZoomControls = false
            web.settings.textZoom = 100
            web.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            fun notifyViewport() {
                web.postOnAnimation {
                    if (document.platformHandle === web) web.evaluateJavascript("void window.onvoDrawingResize?.()", null)
                }
            }
            web.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> notifyViewport() }
            web.settings.domStorageEnabled = false
            web.settings.allowFileAccess = false
            web.settings.allowContentAccess = false
            web.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            web.isHorizontalScrollBarEnabled = false; web.isVerticalScrollBarEnabled = false
            // Shared React dialogs and save controls remain interactive while busy.
            web.setOnTouchListener { _, _ -> !document.ready || document.failed || !document.hostConfiguration.active }
            web.addJavascriptInterface(CanvasMessages(document, web), "OnvoDrawingNative")
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) { notifyViewport() }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                    WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: android.webkit.WebResourceError) {
                    if (request.isForMainFrame && document.platformHandle === view) document.fail()
                }
                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    if (document.platformHandle === view) {
                        document.fail()
                        document.destroyPlatform?.invoke()
                        document.destroyPlatform = null; document.platformHandle = null; document.send = null
                    }
                    return true
                }
            }
            document.send = { payload ->
                val deliver = Runnable {
                    if (document.platformHandle === web) web.evaluateJavascript("void window.onvoDrawing?.command($payload)", null)
                }
                // Deliver inactive/back/results before a window can pause or detach this retained view.
                if (Looper.myLooper() == Looper.getMainLooper()) deliver.run() else web.post(deliver)
            }
            document.platformHandle = web
            document.destroyPlatform = { web.stopLoading(); (web.parent as? ViewGroup)?.removeView(web); web.removeJavascriptInterface("OnvoDrawingNative"); web.destroy() }
            web.loadDataWithBaseURL("https://drawing.onvo.invalid/", DRAWING_HTML, "text/html", "UTF-8", null)
        }
    }
    val mount = remember(view) { Any() }
    DisposableEffect(view, mount) {
        canvasMounts[view] = mount
        onDispose {
            if (canvasMounts[view] === mount) {
                canvasMounts.remove(view)
                if (document.platformHandle === view) view.onPause()
            }
        }
    }
    val active = document.hostConfiguration.active
    SideEffect {
        if (document.platformHandle === view && canvasMounts[view] === mount) {
            if (active) view.onResume() else view.onPause()
            view.setBackgroundColor(if (document.hostConfiguration.theme == "light") Color.WHITE else Color.rgb(18, 18, 18))
        }
    }
    key(view) {
        AndroidView(factory = { (view.parent as? ViewGroup)?.removeView(view); view }, modifier = modifier,
            update = { it.isEnabled = document.ready && !document.failed && active }, onReset = null,
            // Never remove view.parent here: a reopened host may already own the retained studio.
            onRelease = { })
    }
}

private val canvasMounts = WeakHashMap<WebView, Any>()

private fun Context.activity(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activity(); else -> null }
private data class OrientationOwner(val original: Int, val token: Any)
private val orientationOwners = WeakHashMap<Activity, OrientationOwner>()

@Composable
internal actual fun rememberDrawingRotation(onError: () -> Unit): DrawingRotation {
    val activity = LocalContext.current.activity()
    val failure = rememberUpdatedState(onError)
    val token = remember { Any() }
    DisposableEffect(activity) {
        if (activity != null) {
            val original = orientationOwners[activity]?.original ?: activity.requestedOrientation
            orientationOwners[activity] = OrientationOwner(original, token)
        }
        onDispose {
            if (activity != null && orientationOwners[activity]?.token === token) {
                val original = orientationOwners.remove(activity)!!.original
                runCatching { activity.requestedOrientation = original }
            }
        }
    }
    return remember(activity, token) { DrawingRotation(activity != null) { landscape ->
        if (activity != null && orientationOwners[activity]?.token === token) {
            runCatching { activity.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                .onFailure { failure.value() }
        }
    } }
}
