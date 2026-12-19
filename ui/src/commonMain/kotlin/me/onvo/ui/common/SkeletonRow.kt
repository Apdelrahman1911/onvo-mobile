package me.onvo.ui.common

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import me.onvo.ui.theme.OnvoTheme

/**
 * Shared shimmer alpha for a skeleton region. When a container (PostSkeletonRow /
 * UserSkeletonRow) provides this, every nested [SkeletonBlock] reads one animated
 * value driven by a single `InfiniteTransition` instead of each block starting its
 * own (M17 — a 5-block PostSkeletonRow shown 6× was ~30 concurrent tickers). The
 * provided value is a stable [State] instance, so the container itself does not
 * recompose every frame — only the leaf blocks that read `.value` do.
 *
 * `null` => no shared driver; a standalone [SkeletonBlock] animates itself.
 */
private val LocalSkeletonShimmer = compositionLocalOf<State<Float>?> { null }

/** One pulsing 0.4→1→0.4 alpha [State], 900 ms per half-cycle. */
@Composable
private fun rememberShimmerAlpha(): State<Float> {
    val transition = rememberInfiniteTransition(label = "skeleton-pulse")
    return transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 900),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "skeleton-alpha",
    )
}

/** Animated shimmer placeholder. Mirrors RN `loaders/LoaderContent.jsx`. */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier) {
    // Use the container's shared shimmer when present (one ticker per row); otherwise
    // a standalone block animates itself.
    val alpha = (LocalSkeletonShimmer.current ?: rememberShimmerAlpha()).value
    Box(
        // RN parity (`loaders/LoaderContent.jsx`): shimmer base is the light translucent
        // fill (rgba(255,255,255,0.1)), not the #151517 surface.
        modifier.background(OnvoTheme.colors.threadBorder.copy(alpha = alpha)),
    )
}

/** Single post-shaped skeleton row used in Home/Discovery feed loading. */
@Composable
fun PostSkeletonRow(modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalSkeletonShimmer provides rememberShimmerAlpha()) {
        Column(
            modifier
                .fillMaxWidth()
                .padding(OnvoTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
        ) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
            ) {
                SkeletonBlock(Modifier.size(40.dp).clip(CircleShape))
                Column(Modifier.fillMaxWidth()) {
                    SkeletonBlock(
                        Modifier
                            .width(120.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                    Spacer(Modifier.height(6.dp))
                    SkeletonBlock(
                        Modifier
                            .width(80.dp)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp)),
                    )
                }
            }
            SkeletonBlock(
                Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
            SkeletonBlock(
                Modifier
                    .fillMaxWidth(0.7f)
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
        }
    }
}

/** Single user-row skeleton used in Search/Followers/Suggested. */
@Composable
fun UserSkeletonRow(modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalSkeletonShimmer provides rememberShimmerAlpha()) {
        Row(
            modifier
                .fillMaxWidth()
                .padding(OnvoTheme.spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            SkeletonBlock(Modifier.size(44.dp).clip(CircleShape))
            Column(Modifier.fillMaxWidth()) {
                SkeletonBlock(
                    Modifier
                        .width(140.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
                Spacer(Modifier.height(6.dp))
                SkeletonBlock(
                    Modifier
                        .width(100.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(4.dp)),
                )
            }
        }
    }
}
