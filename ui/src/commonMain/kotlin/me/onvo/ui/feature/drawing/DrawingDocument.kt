package me.onvo.ui.feature.drawing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

internal data class DrawingHostConfiguration(
    val locale: String = "en",
    val theme: String = "dark",
    val canRotate: Boolean = false,
    val active: Boolean = false,
)

internal enum class DrawingOutput { Use, Download }
internal class DrawingOutputRequest(val requestId: String, val output: DrawingOutput, val png: ByteArray)
internal data class DrawingHostCallbacks(
    val close: () -> Unit,
    val rotate: () -> Unit,
    val output: (DrawingOutputRequest) -> Unit,
)

/** One composer-owned studio. Hiding the board detaches its host, retaining WebView pixels/history. */
@Stable
class DrawingDocument {
    var ready by mutableStateOf(false); private set
    var hasContent by mutableStateOf(false); private set
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    var background by mutableStateOf("#ffffff"); private set
    var failed by mutableStateOf(false); private set
    private var legacyExporting by mutableStateOf(false)
    private var studioBusy by mutableStateOf(false)
    private var outputRequest by mutableStateOf<DrawingOutputRequest?>(null)
    val exporting: Boolean get() = legacyExporting || studioBusy || outputRequest != null
    val interactive: Boolean get() = ready && !failed && !exporting && hostConfiguration.active
    internal var hostConfiguration by mutableStateOf(DrawingHostConfiguration()); private set
    internal var platformGeneration by mutableStateOf(0); private set
    internal var platformHandle: Any? = null
    internal var destroyPlatform: (() -> Unit)? = null
    internal var send: ((String) -> Unit)? = null
    private var hostToken: Any? = null
    private var hostCallbacks: DrawingHostCallbacks? = null
    private val completedOutputs = linkedMapOf<String, Boolean>()
    private var disposed = false
    private var sequence = 0L
    private var exportId: String? = null
    private var pending: CancellableContinuation<ByteArray>? = null

    internal fun attachHost(callbacks: DrawingHostCallbacks, token: Any = Any()): Any {
        check(!disposed)
        // A previous window can finish disposing after a rotated/reopened host attaches.
        outputRequest?.let { completeOutput(it, false) }
        hostToken = token
        hostCallbacks = callbacks
        return token
    }

    internal fun updateHost(token: Any, configuration: DrawingHostConfiguration) {
        if (hostToken !== token || disposed || hostConfiguration == configuration) return
        require(configuration.locale in setOf("ar", "en") && configuration.theme in setOf("light", "dark"))
        hostConfiguration = configuration
        if (!configuration.active) {
            pending?.cancel()
            outputRequest?.let { completeOutput(it, false) }
            studioBusy = false
        }
        if (ready) sendHost()
    }

    internal fun detachHost(token: Any) {
        if (hostToken !== token) return
        updateHost(token, hostConfiguration.copy(active = false))
        hostCallbacks = null
        hostToken = null
    }

    private fun sendHost() = command("host", buildJsonObject {
        put("locale", hostConfiguration.locale); put("theme", hostConfiguration.theme)
        put("canRotate", hostConfiguration.canRotate); put("active", hostConfiguration.active)
    })

    /** True means shared panels/dialogs own Back, including the in-flight save lock. */
    fun requestBack(): Boolean {
        if (!ready || failed || disposed || !hostConfiguration.active || send == null) return false
        command("back")
        return true
    }

    private fun command(action: String, extra: JsonObject = JsonObject(emptyMap())) {
        if (!disposed) send?.invoke(JsonObject(extra + ("action" to JsonPrimitive(action))).toString())
    }

    fun fail() {
        ready = false; failed = true
        val continuation = pending
        pending = null; legacyExporting = false; exportId = null; studioBusy = false
        continuation?.resumeWithException(IllegalStateException("Drawing studio unavailable"))
        outputRequest?.let { completeOutput(it, false) }
    }

    internal fun retry() {
        if (!failed || disposed) return
        destroyPlatform?.invoke(); destroyPlatform = null; platformHandle = null; send = null
        ready = false; failed = false; hasContent = false; canUndo = false; canRedo = false
        completedOutputs.clear()
        platformGeneration++
    }

    internal fun isCurrentOutput(request: DrawingOutputRequest) = outputRequest === request && hostConfiguration.active && !disposed

    internal fun completeOutput(request: DrawingOutputRequest, ok: Boolean) {
        if (outputRequest !== request) return
        outputRequest = null
        completedOutputs[request.requestId] = ok
        while (completedOutputs.size > 32) completedOutputs.remove(completedOutputs.keys.first())
        hostResult(request.requestId, ok)
    }

    private fun hostResult(requestId: String, ok: Boolean) = command("hostResult", buildJsonObject {
        put("requestId", requestId); put("ok", ok)
    })

    private fun receiveOutput(message: JsonObject, output: DrawingOutput) {
        val id = (message["requestId"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf { it.length in 1..128 && it.all { c -> c.isLetterOrDigit() || c in "._:-" } } ?: return
        if (outputRequest?.requestId == id) return
        completedOutputs[id]?.let { hostResult(id, it); return }
        val callback = hostCallbacks?.output
        if (!ready || failed || !hostConfiguration.active || callback == null || legacyExporting || outputRequest != null) {
            hostResult(id, false)
            return
        }
        val encoded = (message["data"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val png = runCatching { decodeDrawingPng(encoded) }.getOrElse { hostResult(id, false); return }
        val request = DrawingOutputRequest(id, output, png)
        outputRequest = request
        try { callback(request) } catch (_: Exception) { completeOutput(request, false) }
    }

    internal fun receive(payload: String) {
        if (disposed || payload.length > 4 * 1024 * 1024 + 1024) return
        val message = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
        fun value(key: String) = message[key] as? JsonPrimitive
        when (value("kind")?.contentOrNull) {
            "ready", "state" -> {
                val undo = value("canUndo")?.booleanOrNull ?: return
                val redo = value("canRedo")?.booleanOrNull ?: return
                val content = value("hasContent")?.booleanOrNull ?: return
                canUndo = undo; canRedo = redo; hasContent = content
                value("background")?.contentOrNull?.takeIf(::validColor)?.let { background = it }
                if (value("kind")?.content == "ready") {
                    ready = true; failed = false
                    sendHost()
                }
            }
            "busy" -> if (ready && hostConfiguration.active) value("value")?.booleanOrNull?.let { studioBusy = it }
            "close" -> if (hostConfiguration.active && !exporting) hostCallbacks?.close?.invoke()
            "rotate" -> if (hostConfiguration.active && hostConfiguration.canRotate && !exporting) hostCallbacks?.rotate?.invoke()
            "use" -> receiveOutput(message, DrawingOutput.Use)
            "download" -> receiveOutput(message, DrawingOutput.Download)
            "export" -> if (value("requestId")?.content == exportId) {
                val continuation = pending ?: return
                val bytes = runCatching { decodeDrawingPng(value("data")?.contentOrNull.orEmpty()) }
                pending = null; legacyExporting = false; exportId = null
                bytes.fold({ continuation.resume(it) }, { continuation.resumeWithException(it) })
            }
            "error" -> if (value("requestId")?.contentOrNull == exportId && pending != null) {
                val continuation = pending
                pending = null; legacyExporting = false; exportId = null
                continuation?.resumeWithException(IllegalStateException("Could not export drawing"))
            }
        }
    }

    suspend fun exportPng(): ByteArray {
        check(interactive && hasContent && !disposed) { "Drawing studio is not ready" }
        return withTimeout(15_000) {
            suspendCancellableCoroutine { continuation ->
                val id = "export-${++sequence}"; exportId = id; legacyExporting = true; pending = continuation
                continuation.invokeOnCancellation {
                    if (exportId == id) { command("cancelExport", buildJsonObject { put("requestId", id) }); pending = null; exportId = null; legacyExporting = false }
                }
                command("export", buildJsonObject { put("requestId", id) })
            }
        }
    }

    fun dispose() {
        if (disposed) return
        hostToken?.let(::detachHost)
        pending?.cancel(); pending = null; exportId = null; legacyExporting = false; studioBusy = false
        destroyPlatform?.invoke(); destroyPlatform = null; platformHandle = null; send = null; ready = false
        disposed = true
    }
}

internal fun validColor(value: String) = Regex("^#[a-fA-F0-9]{6}$").matches(value)

@OptIn(ExperimentalEncodingApi::class)
internal fun decodeDrawingPng(encoded: String): ByteArray {
    require(encoded.length <= 4 * 1024 * 1024 && encoded.isNotEmpty())
    val bytes = Base64.Default.decode(encoded)
    val signature = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
    require(bytes.size in 45..3 * 1024 * 1024 && signature.indices.all { bytes[it] == signature[it] })
    fun uint(offset: Int): Long = (0..3).fold(0L) { value, index -> (value shl 8) or (bytes[offset + index].toLong() and 255) }
    var offset = 8
    var chunks = 0
    var pixels = false
    var ended = false
    while (offset <= bytes.size - 12 && chunks++ < 4096) {
        val length = uint(offset)
        require(length <= bytes.size - offset - 12)
        val type = bytes.copyOfRange(offset + 4, offset + 8).decodeToString()
        if (offset == 8) {
            require(type == "IHDR" && length == 13L)
            val width = uint(offset + 8); val height = uint(offset + 12)
            require(width in 1L..8192L && height in 1L..8192L && width * height <= 16L * 1024 * 1024)
        } else require(type != "IHDR")
        if (type == "IDAT" && length > 0) pixels = true
        offset += length.toInt() + 12
        if (type == "IEND") { require(length == 0L); ended = true; break }
    }
    require(pixels && ended && offset == bytes.size)
    return bytes
}

@Composable
fun rememberDrawingDocument(): DrawingDocument {
    val document = remember { DrawingDocument() }
    DisposableEffect(document) { onDispose { document.dispose() } }
    return document
}
