package me.onvo.ui.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.multiplatform.webview.web.LoadingState
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.rememberWebViewState
import me.onvo.ui.theme.OnvoTheme

/**
 * Movies modal — RN reference: `modals/Movies.jsx`.
 *
 * Wraps `https://tv.onvo.me/` in a WebView. RN exposes optional `type`/`id`/`action`
 * params (e.g. `?onvo=true`, `?send=true`) and a `postMessage` handler for `close`/`set`
 * actions; we land the base URL here and leave the message bridge for a follow-up
 * (the `compose-webview-multiplatform` JS bridge is not wired into :domain yet).
 *
 * - 56dp header Row with a back/close button and "Movies" title.
 * - WebView fills the rest of the screen.
 *
 * TODO: parse postMessage — `data.action == 'close'` closes the modal, `data.action == 'set'`
 *       posts the selected movie payload back to the inbox media controller.
 */
@Composable
fun MoviesRoot(onClose: () -> Unit) {
    val state = rememberWebViewState(url = "https://tv.onvo.me/")
    Column(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        // ─── Header (56dp tall) ───────────────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = OnvoTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onClose) {
                Text("×", style = OnvoTheme.typography.displaySmall, color = OnvoTheme.colors.onSurface)
            }
            Text(
                "Movies",
                style = OnvoTheme.typography.titleMedium,
                color = OnvoTheme.colors.onSurface,
            )
            Box(Modifier.size(48.dp)) { /* symmetry spacer */ }
        }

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
