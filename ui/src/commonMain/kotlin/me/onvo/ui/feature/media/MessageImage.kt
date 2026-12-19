package me.onvo.ui.feature.media

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.CachePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import me.onvo.ui.common.ApiFeatures
import me.onvo.core.dispatcher.DispatcherProvider
import me.onvo.core.result.AppResult
import me.onvo.domain.repository.AuthRepository
import me.onvo.domain.repository.MediaRepository
import me.onvo.presentation.feature.media.AttachmentImageKey
import me.onvo.presentation.feature.media.AttachmentImageLoader
import me.onvo.presentation.feature.media.AttachmentImagePhase
import me.onvo.presentation.feature.media.AttachmentImageState
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.PlatformThemeAppearance
import org.koin.compose.koinInject

// The current API includes CDN URLs with messages. Keep account tokens off
// the image request and require the dedicated download route for saving.
private fun previewKey(messageId: String?, url: String, session: Long): AttachmentImageKey =
    if (ApiFeatures.authorizedDownloads || messageId == null) AttachmentImageKey(messageId, url, session)
    else AttachmentImageKey(null, url.takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty(), session)

@Composable
fun MessageImage(
    url: String,
    messageId: String? = null,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    description: String? = null,
    mediaRepository: MediaRepository = koinInject(),
    auth: AuthRepository = koinInject(),
    onImageSize: ((IntSize) -> Unit)? = null,
    allowOpen: Boolean = true,
    readyOverlay: @Composable BoxScope.() -> Unit = {},
) {
    val generation by auth.sessionGeneration.collectAsState()
    val attachmentKey = previewKey(messageId, url, generation)
    val loader = rememberAttachmentLoader(attachmentKey, mediaRepository, auth)
    val state by loader.state.collectAsState()
    var open by remember(attachmentKey) { mutableStateOf(false) }
    val label = description ?: onvoText("Open image", "فتح الصورة")
    val ready = state.phase == AttachmentImagePhase.Ready
    Box(modifier.then(if (allowOpen && ready) Modifier.clickable(role = Role.Button, onClickLabel = label) { open = true } else Modifier),
        contentAlignment = Alignment.Center) {
        AttachmentImageSurface(loader, state, label, Modifier.fillMaxSize(), contentScale, onImageSize = onImageSize)
        if (ready) readyOverlay()
    }
    if (open) key(attachmentKey) {
        PostImageViewer(messageId, url, onClose = { open = false }, mediaRepository = mediaRepository, auth = auth)
    }
}

@Composable
private fun rememberAttachmentLoader(
    key: AttachmentImageKey, repository: MediaRepository, auth: AuthRepository,
    dispatchers: DispatcherProvider = koinInject(),
): AttachmentImageLoader {
    val scope = rememberCoroutineScope()
    val loader = remember(key, repository, auth, dispatchers) {
        AttachmentImageLoader(repository, scope, dispatchers, { auth.sessionGeneration.value })
    }
    LaunchedEffect(loader) { loader.select(key) }
    DisposableEffect(loader) { onDispose { loader.close() } }
    return loader
}

@Composable
private fun AttachmentImageSurface(
    loader: AttachmentImageLoader,
    state: AttachmentImageState,
    description: String?,
    modifier: Modifier,
    scale: ContentScale = ContentScale.Fit,
    foreground: Color = OnvoTheme.colors.onSurface,
    retryTint: Color = OnvoTheme.colors.accent,
    onImageSize: ((IntSize) -> Unit)? = null,
) {
    val context = LocalPlatformContext.current
    val requestId = state.request
    val model = state.image?.bytes ?: state.key?.takeIf { it.messageId == null }?.url
    Box(modifier, contentAlignment = Alignment.Center) {
        if (state.phase != AttachmentImagePhase.Failed && model != null) key(requestId) {
            val request = remember(model, context, requestId) {
                ImageRequest.Builder(context).data(model).apply {
                    // Private pixels never enter Coil caches. An explicit retry also bypasses a
                    // failed public preview's cached response without altering the signed URL.
                    if (!ApiFeatures.authorizedDownloads || state.key?.messageId != null || requestId > 1) {
                        memoryCachePolicy(CachePolicy.DISABLED)
                        diskCachePolicy(CachePolicy.DISABLED)
                    }
                }.build()
            }
            AsyncImage(request, description, Modifier.fillMaxSize(), contentScale = scale,
                onSuccess = {
                    if (loader.imageDecoded(requestId)) {
                        val size = IntSize(it.result.image.width, it.result.image.height)
                        if (size.width > 0 && size.height > 0) onImageSize?.invoke(size)
                    }
                },
                onError = { loader.imageFailed(requestId) })
        }
        when (state.phase) {
            AttachmentImagePhase.Loading, AttachmentImagePhase.Decoding ->
                Column(Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = foreground, strokeWidth = 2.dp)
                    Text(onvoText("Loading attachment…", "جارٍ تحميل المرفق…"), color = foreground,
                        style = OnvoTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            AttachmentImagePhase.Failed ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = foreground, modifier = Modifier.size(22.dp))
                    Text(if (state.unavailable) onvoText("This attachment is unavailable.", "هذا المرفق غير متاح.")
                        else onvoText("Couldn’t load this attachment.", "تعذّر تحميل المرفق."),
                        color = foreground, style = OnvoTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    if (state.key?.let { it.messageId != null || it.url.isNotBlank() } == true) {
                        TextButton(onClick = loader::retry, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(onvoText("Try again", "إعادة المحاولة"), color = retryTint)
                        }
                    }
                }
            AttachmentImagePhase.Ready -> Unit
        }
    }
}

@Composable
private fun PostImageViewer(messageId: String?, publicUrl: String, onClose: () -> Unit, mediaRepository: MediaRepository, auth: AuthRepository) {
    val generation by auth.sessionGeneration.collectAsState()
    val openedGeneration = remember { generation }
    val loader = rememberAttachmentLoader(previewKey(messageId, publicUrl, generation), mediaRepository, auth)
    val state by loader.state.collectAsState()
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(generation) { if (generation != openedGeneration) { loader.close(); onClose() } }
    var zoom by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    fun reset() { zoom = 1f; offset = Offset.Zero }
    fun save() {
        if (saving || messageId == null || state.phase != AttachmentImagePhase.Ready) return
        saving = true; saveFailed = false; saved = false
        scope.launch {
            try {
                // A displayed preview is not authority to download after a privacy change.
                val fresh = mediaRepository.downloadImage(messageId)
                if (auth.sessionGeneration.value != openedGeneration) return@launch
                val value = (fresh as? AppResult.Success)?.value ?: error("Image is unavailable")
                saved = saveMessageImage(value.bytes, value.mimeType, value.filename) { auth.sessionGeneration.value == openedGeneration }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { saveFailed = true }
            finally { saving = false }
        }
    }
    Dialog(onDismissRequest = onClose, properties = imageViewerDialogProperties()) {
        PlatformThemeAppearance(dark = true)
        Column(Modifier.fillMaxSize().background(Color(0xff101014)).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose, Modifier.size(48.dp)) { Icon(Icons.Default.Close, onvoText("Close image", "إغلاق الصورة"), tint = Color.White) }
                Spacer(Modifier.weight(1f))
                if (zoom != 1f) IconButton({ reset() }, Modifier.size(48.dp)) { Icon(Icons.Default.FitScreen, onvoText("Fit image", "ملاءمة الصورة"), tint = Color.White) }
                val canSave = messageId != null && state.phase == AttachmentImagePhase.Ready
                if (ApiFeatures.authorizedDownloads) IconButton({ save() }, Modifier.size(48.dp), enabled = !saving && canSave) {
                    if (saving) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    else Icon(Icons.Default.Download, onvoText("Save image", "حفظ الصورة"), tint = if (canSave) Color.White else Color.Gray)
                }
            }
            if (saveFailed) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(onvoText("Couldn't save the image.", "تعذّر حفظ الصورة."), Modifier.weight(1f), color = Color.White)
                TextButton({ save() }, enabled = !saving) { Text(onvoText("Retry", "إعادة المحاولة"), color = Color.White) }
            }
            if (saved) Text(onvoText("Image saved", "تم حفظ الصورة"), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = Color.White)
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { viewport = it; reset() }, contentAlignment = Alignment.Center) {
                val imageModifier = Modifier.fillMaxSize().then(if (state.phase == AttachmentImagePhase.Ready) Modifier.pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, scale, _ ->
                        val previous = zoom
                        zoom = (zoom * scale).coerceIn(1f, 6f)
                        val center = Offset(viewport.width / 2f, viewport.height / 2f)
                        val next = (offset + center - centroid) * (zoom / previous) + centroid - center + pan
                        val maxX = viewport.width * (zoom - 1) / 2f
                        val maxY = viewport.height * (zoom - 1) / 2f
                        offset = Offset(next.x.coerceIn(-maxX, maxX), next.y.coerceIn(-maxY, maxY))
                    }
                }.graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y } else Modifier)
                if (generation == openedGeneration) AttachmentImageSurface(loader, state, onvoText("Image", "صورة"), imageModifier, foreground = Color.White, retryTint = Color.White)
            }
        }
    }
}
