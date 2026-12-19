package me.onvo.ui.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.layout.ContentScale
import me.onvo.ui.common.onvoText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource

/** The feed reservation and hide-on-scroll motion share the measured status inset. */
@Composable
internal fun homeHeaderHeight() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 56.dp

@Composable
fun HomeHeader(
    avatarUrl: String?,
    onAvatarClick: () -> Unit,
    onPremiumClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons = LocalHomeHeaderIcons.current

    Box(
        modifier.fillMaxWidth().height(homeHeaderHeight())
            .background(OnvoTheme.colors.background).statusBarsPadding().padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onAvatarClick, modifier = Modifier.align(Alignment.CenterStart)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(OnvoTheme.colors.surface), contentAlignment = Alignment.Center) {
                val label = onvoText("Open menu", "فتح القائمة")
                if (!avatarUrl.isNullOrBlank()) {
                    AsyncImage(avatarUrl, label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Filled.Person, label, tint = OnvoTheme.colors.onSurfaceVariant)
                }
            }
        }
        if (icons != null) {
            Image(painterResource(icons.logoWord), "ONVO", modifier = Modifier.size(70.dp, 48.dp),
                colorFilter = ColorFilter.tint(OnvoTheme.colors.onSurface))
            IconButton(onClick = onPremiumClick, modifier = Modifier.align(Alignment.CenterEnd)) {
                Box(Modifier.size(38.dp).background(OnvoTheme.colors.surface, CircleShape), contentAlignment = Alignment.Center) {
                    Image(painterResource(icons.premiumKing), onvoText("Premium", "بلس"), modifier = Modifier.size(21.dp),
                        colorFilter = ColorFilter.tint(OnvoTheme.colors.accent))
                }
            }
        } else {
            Text("ONVO", style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
        }
    }
}
