package me.onvo.ui.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.onvo.platform.system.GallerySaverFactory
import me.onvo.ui.common.onvoText
import me.onvo.ui.feature.drawing.*
import me.onvo.ui.navigation.PlatformBackHandler
import me.onvo.ui.theme.OnvoTheme

/** Native window services only. Tools, palette, dialogs and gestures are the shared web studio. */
@Composable
fun DrawingBoardRoot(
    onClose: () -> Unit,
    document: DrawingDocument = rememberDrawingDocument(),
    onUseDrawing: ((ByteArray) -> Unit)? = null,
) {
    val colors = OnvoTheme.colors
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val close by rememberUpdatedState(onClose)
    val useDrawing by rememberUpdatedState(onUseDrawing)
    val exportError = onvoText("Couldn't save this drawing. Please try again.", "تعذّر حفظ الرسم. حاول مرة أخرى.")
    val rotationError = onvoText("Rotation is unavailable in this window.", "تدوير الشاشة غير متاح في هذه النافذة.")
    val savedText = onvoText("Drawing saved", "تم حفظ الرسم")
    val rotation = rememberDrawingRotation { scope.launch { snackbar.showSnackbar(rotationError) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    // A permission dialog pauses the activity but must not cancel its own gallery save.
    val active = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val locale = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "ar" else "en"
    val theme = if (colors.background.luminance() > .5f) "light" else "dark"
    val hostToken = remember(document) { Any() }

    PlatformBackHandler(enabled = true) { if (!document.requestBack()) close() }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding().imePadding()) {
        val landscape = maxWidth > maxHeight
        val callbacks by rememberUpdatedState(DrawingHostCallbacks(
            close = { close() },
            rotate = { rotation.rotate(!landscape) },
            output = { request ->
                var gallerySaved = false
                launchDrawingOutput(scope, document, request,
                    operation = {
                        val attach = useDrawing
                        if (request.output == DrawingOutput.Use && attach != null) attach(request.png)
                        else {
                            check(GallerySaverFactory().create().savePng(request.png, "ONVO-drawing.png") != null)
                            gallerySaved = true
                        }
                    },
                    onSuccess = { if (gallerySaved) scope.launch { snackbar.showSnackbar(savedText) } },
                    onError = { scope.launch { snackbar.showSnackbar(exportError) } },
                )
            },
        ))
        DisposableEffect(document, hostToken) {
            document.attachHost(DrawingHostCallbacks(
                close = { callbacks.close() },
                rotate = { callbacks.rotate() },
                output = { callbacks.output(it) },
            ), hostToken)
            onDispose { document.detachHost(hostToken) }
        }
        SideEffect {
            document.updateHost(hostToken, DrawingHostConfiguration(locale, theme, rotation.supported, active))
        }
        DrawingCanvas(document, Modifier.fillMaxSize())
        if (!document.ready || document.failed) {
            // Only startup/recovery is native. The working editor has one UI implementation.
            Column(
                Modifier.fillMaxSize().background(colors.background).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (document.failed) {
                    Text(onvoText("The drawing studio couldn't load.", "تعذّر تحميل لوحة الرسم."), color = colors.onSurface)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = document::retry) { Text(onvoText("Try again", "حاول مرة أخرى")) }
                } else {
                    CircularProgressIndicator(color = colors.accent)
                    Spacer(Modifier.height(16.dp))
                    Text(onvoText("Opening drawing studio…", "جارٍ فتح لوحة الرسم…"), color = colors.onSurfaceVariant)
                }
                TextButton(onClick = { close() }) { Text(onvoText("Close", "إغلاق")) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    LaunchedEffect(document, document.platformGeneration, document.ready, document.failed, active) {
        if (active && !document.ready && !document.failed) {
            delay(20_000)
            if (!document.ready) document.fail()
        }
    }
}
