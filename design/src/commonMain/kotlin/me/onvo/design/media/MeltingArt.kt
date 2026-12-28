package me.onvo.design.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Full-bleed cover art whose lower half melts smoothly into a darkened color wash so white title
 * and metadata text stay legible on every game card.
 */
@Composable
fun MeltingArt(
    url: String?,
    title: String,
    modifier: Modifier = Modifier,
    start: Float = 0.44f,
) {
    val tone = CoverTone.of(title).color
    Box(modifier.fillMaxSize()) {
        CoverImage(url = url, title = title, modifier = Modifier.fillMaxSize(), radius = 0.dp)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        start.coerceIn(0.1f, 0.8f) to Color.Transparent,
                        (start + 0.28f).coerceAtMost(0.95f) to tone.copy(alpha = 0.62f),
                        1f to Color.Black.copy(alpha = 0.72f),
                    ),
                ),
        )
    }
}
