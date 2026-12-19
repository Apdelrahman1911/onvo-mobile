package me.onvo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import me.onvo.core.ui.UiText
import me.onvo.ui.theme.OnvoTheme

/**
 * Inline "Sponsored" slot rendered between posts. RN parity:
 * `home/HomeScreen.jsx` injects an AdMob native ad every N feed items.
 * KMP common implementation shows a styled placeholder; per-platform AdMob
 * NativeAd rendering is wired in :composeApp/androidMain via AdProvider.
 */
@Composable
fun SponsoredRow(modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.sm)
            .clip(RoundedCornerShape(12.dp))
            .background(OnvoTheme.colors.surfaceVariant)
            .border(1.dp, OnvoTheme.colors.border, RoundedCornerShape(12.dp))
            .padding(OnvoTheme.spacing.md),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
        ) {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(OnvoTheme.colors.surface),
            )
            Column {
                Text(
                    "Sponsored",
                    style = OnvoTheme.typography.labelSmall,
                    color = OnvoTheme.colors.onSurfaceVariant,
                )
                Text(
                    "Ad",
                    style = OnvoTheme.typography.titleSmall,
                    color = OnvoTheme.colors.onSurface,
                )
            }
        }
    }
}

fun UiText.resolvse(): String = when (this) {
    is UiText.DynamicString -> value
    is UiText.Resource -> {
        val base = resourceKey.replace('_', ' ')
        if (args.isEmpty()) base else args.joinToString(prefix = "$base (", postfix = ")")
    }
}
