package me.onvo.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.onvo.platform.providePlatformInfo
import me.onvo.ui.theme.OnvoTheme

/**
 * True on Compose Desktop. Desktop has no touch and scrolls via the mouse WHEEL (not a drag), so the
 * Material3 pull-to-refresh "drag past the top" gesture is unreachable with a mouse — refresh would
 * be impossible. Screens use this to add an explicit refresh affordance on Desktop only; mobile keeps
 * the existing native pull gesture.
 */
@Composable
internal fun rememberIsDesktop(): Boolean = remember { providePlatformInfo().name == "Desktop" }

/**
 * Native Material pull gesture reveals the wordmark behind one moving content layer.
 * Desktop keeps an explicit refresh button because wheel scrolling cannot pull
 * past the top. Both expose the same accessible refresh action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Refreshable(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    state: PullToRefreshState = rememberPullToRefreshState(),
    indicatorTopPadding: Dp = 0.dp,
    desktopControlModifier: BoxScope.() -> Modifier = { Modifier.align(Alignment.TopCenter).padding(top = 8.dp) },
    content: @Composable BoxScope.() -> Unit,
) {
    val refreshLabel = onvoText("Refresh", "تحديث")
    val refreshModifier = modifier.refreshAccessibility(refreshLabel, isRefreshing, onRefresh)
    if (rememberIsDesktop()) {
        Box(refreshModifier) {
            content()
            if (isRefreshing) {
                DesktopRefreshSpinner(desktopControlModifier())
            } else {
                DesktopRefreshButton(
                    onRefresh = onRefresh,
                    modifier = desktopControlModifier(),
                )
            }
        }
    } else {
        val density = LocalDensity.current
        val thresholdPx = with(density) { PullToRefreshDefaults.PositionalThreshold.toPx() }
        val insetPx = with(density) { indicatorTopPadding.toPx() }
        val background = OnvoTheme.colors.background
        Box(
            refreshModifier.clipToBounds().pullToRefresh(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = state,
            ),
        ) {
            // Draw first: the list uncovers the mark instead of an indicator floating over posts.
            OnvoRefreshIndicator(state, isRefreshing,
                Modifier.align(Alignment.TopCenter).padding(top = indicatorTopPadding))
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer { translationY = state.distanceFraction.coerceAtLeast(0f) * thresholdPx }
                    .drawWithContent {
                        // Home's list already reserves its floating header. During a pull, start
                        // the opaque sheet at Stories, not at that transparent header reserve.
                        // At rest keep the original viewport so the header can still scroll away.
                        val top = if (state.distanceFraction > 0f) insetPx.coerceAtMost(size.height) else 0f
                        clipRect(top = top) {
                            drawRect(background, topLeft = Offset(0f, top), size = Size(size.width, size.height - top))
                            this@drawWithContent.drawContent()
                        }
                    },
                content = content,
            )
        }
    }
}

internal fun Modifier.refreshAccessibility(label: String, isRefreshing: Boolean, onRefresh: () -> Unit): Modifier =
    semantics {
        customActions = listOf(CustomAccessibilityAction(label) {
            if (isRefreshing) false else { onRefresh(); true }
        })
    }

/**
 * Explicit refresh affordance for Desktop: a small circular button carrying a refresh glyph. Callers
 * hide it while a refresh is in flight and show [DesktopRefreshSpinner] in its place, so there is a
 * single clear indicator. Exposed (internal) so screens that drive their own
 * [androidx.compose.material3.pulltorefresh] state (e.g. the profile's collapsing header) can place
 * the same button.
 */
@Composable
internal fun DesktopRefreshButton(
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onRefresh,
        shape = CircleShape,
        color = OnvoTheme.colors.surface,
        modifier = modifier.size(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Filled.Refresh,
                contentDescription = "Refresh",
                tint = OnvoTheme.colors.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Desktop "refresh in flight" indicator: the same 36dp circular surface as [DesktopRefreshButton] but
 * with a spinner instead of the glyph. Shown in the button's place while a refresh runs so Desktop —
 * which no longer has a pull spinner — still gets one clear "refreshing now" cue.
 */
@Composable
internal fun DesktopRefreshSpinner(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = OnvoTheme.colors.surface,
        modifier = modifier.size(36.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = OnvoTheme.colors.onSurface,
            )
        }
    }
}
