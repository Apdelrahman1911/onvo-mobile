package me.onvo.design.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import me.onvo.platform.media.VideoPlayer

@Composable
internal actual fun PlatformVideoSurface(
    player: VideoPlayer,
    modifier: Modifier,
) {
    // Video surface placeholder until IosVideoPlayer exposes its AVPlayer layer.
    Box(modifier.background(Color.Black))
}
