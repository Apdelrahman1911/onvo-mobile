package me.onvo.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import me.onvo.ui.feature.home.LocalHomeHeaderIcons
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource

/** Stationary lettering under the pulled content; only its small alpha mask animates. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnvoRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    // Cross thresholds in composition; sample continuous pull/shine only while drawing.
    val visible by remember(state) { derivedStateOf { state.distanceFraction > 0f } }
    val ready by remember(state) { derivedStateOf { state.distanceFraction >= 1f } }
    if (!visible) return
    val colors = OnvoTheme.colors
    val logo = LocalHomeHeaderIcons.current?.logoWord
    val status = when {
        isRefreshing -> onvoText("Refreshing…", "جارٍ التحديث…")
        ready -> onvoText("Release to refresh", "ارفع إصبعك للتحديث")
        else -> onvoText("Pull to refresh", "اسحب للتحديث")
    }
    val motionScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val shimmerEnabled = isRefreshing && LocalWindowInfo.current.isWindowFocused &&
        (motionScale?.scaleFactor ?: 1f) > 0f
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = 112.dp, height = PullToRefreshDefaults.PositionalThreshold)
            .graphicsLayer { alpha = (state.distanceFraction * 1.6f).coerceIn(0f, 1f) }
            .clearAndSetSemantics {
                contentDescription = "ONVO"
                stateDescription = status
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        val shine = if (shimmerEnabled) {
            val transition = rememberInfiniteTransition(label = "refreshWordmark")
            transition.animateFloat(
                initialValue = -0.6f, targetValue = 1.6f,
                animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing)),
                label = "refreshShine",
            )
        } else null
        val shimmerColors = remember(colors) {
            listOf(Color.Transparent, colors.accent.copy(alpha = .7f), colors.onSurface,
                colors.accent.copy(alpha = .7f), Color.Transparent)
        }
        val logoModifier = Modifier.size(width = 96.dp, height = 48.dp)
            // SrcAtop is isolated to these lettering pixels, never a full-screen render target.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                shine?.let {
                    val center = it.value * size.width
                    val halfWidth = size.width * .32f
                    drawRect(
                        brush = Brush.linearGradient(shimmerColors,
                            start = Offset(center - halfWidth, 0f),
                            end = Offset(center + halfWidth, size.height * .35f)),
                        blendMode = BlendMode.SrcAtop,
                    )
                }
            }
        if (logo != null) {
            Image(painterResource(logo), contentDescription = null, modifier = logoModifier,
                colorFilter = ColorFilter.tint(if (isRefreshing) colors.onSurfaceVariant else colors.onSurface))
        } else {
            Box(logoModifier, contentAlignment = Alignment.Center) {
                Text("ONVO", color = colors.onSurfaceVariant, style = OnvoTheme.typography.titleMedium)
            }
        }
    }
}
