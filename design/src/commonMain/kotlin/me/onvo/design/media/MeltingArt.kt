package me.onvo.design.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale

/**
 * Full-bleed cover art whose lower half melts smoothly into a darkened color wash so white title
 * and metadata text stay legible on every game card.
 *
 * Draws the cover directly (avoiding nested aspectRatio/clip/border wrappers) and caches the melt
 * gradient brush in the draw phase for smooth scrolling on mid-range GPUs.
 */
@Composable
fun MeltingArt(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    start: Float = 0.44f,
    targetSizePx: Int? = null,
) {
    val tone = CoverTone.of(title).color
    Box(modifier.fillMaxSize()) {
        RemoteImage(
            url = url,
            label = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            targetSizePx = targetSizePx,
            placeholder = { absence -> PlaceholderArt(ImagePlaceholder.Tone(title), absence, url) },
        )
        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val brush =
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            start.coerceIn(0.1f, 0.8f) to Color.Transparent,
                            (start + 0.28f).coerceAtMost(0.95f) to tone.copy(alpha = 0.62f),
                            1f to Color.Black.copy(alpha = 0.72f),
                        )
                    onDrawBehind { drawRect(brush) }
                },
        )
    }
}
