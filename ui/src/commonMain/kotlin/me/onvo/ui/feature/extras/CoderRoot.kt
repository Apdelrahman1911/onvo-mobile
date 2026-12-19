package me.onvo.ui.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewState
import me.onvo.ui.theme.OnvoTheme

/*
 * Coder modal — mirrors `onvo-react-native/modals/Coder.jsx`:
 *  - WebView pointed at https://onvo.me/axios/ (ONVO's live code-editor page).
 *  - Header with "Code" title + close affordance.
 *  - Bottom horizontal scrollable symbol bar; tap injects the symbol into the
 *    WebView via `addText('<symbol>')` (RN uses `injectJavaScript` with the same
 *    function). On RN the bar is gated behind keyboard visibility; KMP Desktop
 *    has no soft keyboard so the bar is always rendered (Android will eventually
 *    grow keyboard-aware behaviour, tracked separately).
 *
 * Replaces the previous regex-tokenizer prototype which did not match RN at all.
 */

// RN parity (`modals/Coder.jsx:35`): exact 18-symbol bar in this order.
// Audit OD-088/§16.8 #12: previous KMP set had `+ - * %` (wrong) and was
// missing `. , \ |`. Corrected to RN's literal source list.
private val CodingButtons =
    listOf(
        "{",
        "}",
        "[",
        "]",
        "(",
        ")",
        "<",
        ">",
        ";",
        ".",
        ",",
        ":",
        "=",
        "\"",
        "'",
        "/",
        "\\",
        "|",
    )

@Composable
fun CoderRoot(onClose: () -> Unit) {
    val webViewState = rememberWebViewState(url = "https://onvo.me/axios/")
    val navigator = rememberWebViewNavigator()

    // M38: RN's Coder container is #151515 (not pure #000). `surface` is #151517 in dark
    // (imperceptibly close) and stays theme-consistent in light, unlike a hardcoded #151515.
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.surface)) {
        CoderHeader(onClose = onClose)
        WebView(
            state = webViewState,
            navigator = navigator,
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
        SymbolBar(
            onSymbol = { symbol ->
                // RN injects: addText('<symbol>') — single-quote-escape if present.
                val escaped = symbol.replace("'", "\\'")
                navigator.evaluateJavaScript("addText('$escaped');")
            },
        )
    }
}

@Composable
private fun CoderHeader(onClose: () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(OnvoTheme.colors.surface)
                .border(1.dp, OnvoTheme.colors.border)
                .padding(horizontal = OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier =
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "×",
                color = OnvoTheme.colors.onSurface,
                style = OnvoTheme.typography.titleMedium,
            )
        }
        Text(
            text = "Code",
            color = OnvoTheme.colors.onSurface,
            style = OnvoTheme.typography.titleMedium,
        )
        // Trailing spacer balances the close button so the title stays centered.
        Spacer(Modifier.size(32.dp))
    }
}

@Composable
private fun SymbolBar(onSymbol: (String) -> Unit) {
    LazyRow(
        modifier =
            Modifier
                .fillMaxWidth()
                // RN parity: the Coder symbol bar sits on pure black (#000), not surface.
                .background(OnvoTheme.colors.background)
                .padding(vertical = OnvoTheme.spacing.sm),
        contentPadding = PaddingValues(horizontal = OnvoTheme.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xs),
    ) {
        items(CodingButtons) { symbol ->
            SymbolButton(symbol = symbol, onTap = { onSymbol(symbol) })
        }
    }
}

@Composable
private fun SymbolButton(
    symbol: String,
    onTap: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(width = 40.dp, height = 36.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(OnvoTheme.colors.surfaceElevated)
                .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            // RN parity: symbol glyphs are white (mainColor), not brand purple.
            color = OnvoTheme.colors.onSurface,
            fontFamily = FontFamily.Monospace,
            style = OnvoTheme.typography.bodyLarge,
        )
    }
}
