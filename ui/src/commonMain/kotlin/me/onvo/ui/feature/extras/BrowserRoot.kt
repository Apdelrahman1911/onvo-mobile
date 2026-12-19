package me.onvo.ui.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiplatform.webview.web.LoadingState
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberWebViewState
import me.onvo.ui.theme.OnvoTheme

/**
 * Browser modal — mirrors `onvo-react-native/screens/shared/Browser.jsx`:
 *  - `PagesHeader`-style top bar (back arrow + centered title + trailing slot).
 *  - WebView body loading the provided URL.
 *
 * RN's `PagesHeader` renders a leading back chevron, a centered title, and an
 * optional trailing context-menu icon. Browser.jsx passes `contextMenu={false}`,
 * so the trailing slot is just a balancing spacer to keep the title centered.
 */
@Composable
fun BrowserRoot(
    url: String,
    onClose: () -> Unit,
) {
    val state = rememberWebViewState(url = url)
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        BrowserHeader(title = state.pageTitle ?: url, onClose = onClose)
        val loading = state.loadingState
        if (loading is LoadingState.Loading) {
            LinearProgressIndicator(
                progress = { loading.progress },
                modifier = Modifier.fillMaxWidth(),
                color = OnvoTheme.colors.accent,
            )
        }
        WebView(state = state, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun BrowserHeader(
    title: String,
    onClose: () -> Unit,
) {
    // Hoisted for the drawBehind bottom-hairline (M31) — OnvoTheme can't be read in draw scope.
    val borderColor = OnvoTheme.colors.border
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                // RN parity: the in-app browser header sits on pure black (#000), matching PagesHeader.
                .background(OnvoTheme.colors.background)
                // M31: RN's header has a bottom hairline only (like PagesHeader), not a full box border.
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    drawLine(
                        color = borderColor,
                        start = Offset(0f, size.height - stroke / 2f),
                        end = Offset(size.width, size.height - stroke / 2f),
                        strokeWidth = stroke,
                    )
                }.padding(horizontal = OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 24.dp, height = 32.dp)
                    .minimumInteractiveComponentSize()
                    .clickable(onClickLabel = "Back", role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "‹",
                color = OnvoTheme.colors.onSurface,
                style = OnvoTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.width(OnvoTheme.spacing.sm))
        Text(
            text = title,
            color = OnvoTheme.colors.onSurface,
            style = OnvoTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(OnvoTheme.spacing.sm))
        // Trailing balance spacer to match the leading back-button width
        // (RN PagesHeader leaves room for an optional context-menu icon).
        Spacer(Modifier.size(24.dp))
    }
}
