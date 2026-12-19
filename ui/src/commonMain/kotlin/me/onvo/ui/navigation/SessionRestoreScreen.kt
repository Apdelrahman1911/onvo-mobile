package me.onvo.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.onvo.ui.common.onvoText
import me.onvo.ui.feature.home.LocalHomeHeaderIcons
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource

/** A saved session is being checked; sign-in controls belong only to Anonymous. */
@Composable
internal fun SessionRestoreScreen(failed: Boolean, onRetry: () -> Unit) {
    val colors = OnvoTheme.colors
    val status = if (failed) onvoText("Couldn't connect", "تعذّر الاتصال")
        else onvoText("Opening ONVO", "جارٍ فتح ONVO")
    Column(
        modifier = Modifier.fillMaxSize().background(colors.background).padding(32.dp)
            .semantics { stateDescription = status; liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val logo = LocalHomeHeaderIcons.current?.logoWord
        if (logo != null) {
            Image(painterResource(logo), contentDescription = "ONVO",
                colorFilter = ColorFilter.tint(colors.onSurface),
                modifier = Modifier.size(width = 128.dp, height = 68.dp))
        } else {
            Text("ONVO", style = OnvoTheme.typography.titleLarge, color = colors.onSurface)
        }
        if (failed) {
            Text(onvoText("Check your connection and try again.", "راجع الاتصال بالإنترنت وحاول تاني."),
                style = OnvoTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 320.dp))
            TextButton(onClick = onRetry) {
                Text(onvoText("Try again", "إعادة المحاولة"), color = colors.accent)
            }
        } else {
            LinearProgressIndicator(modifier = Modifier.size(width = 112.dp, height = 2.dp),
                color = colors.accent, trackColor = colors.accent.copy(alpha = 0.15f))
        }
    }
}
