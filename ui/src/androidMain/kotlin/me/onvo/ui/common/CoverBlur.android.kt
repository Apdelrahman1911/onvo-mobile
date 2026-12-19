package me.onvo.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.compose.LocalPlatformContext

// Android: blur the cover at decode time via RenderScript (works on every API level, incl. < 31).
@Composable
actual fun rememberCoverBlur(): CoverBlur {
    val context = LocalPlatformContext.current // coil3.PlatformContext == android.content.Context here
    return remember(context) {
        CoverBlur(
            transformations = listOf(BlurTransformation(context, radius = 25f, sampling = 5f)),
            useModifierBlur = false,
        )
    }
}
