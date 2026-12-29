package me.onvo.shared.cards.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.onvo.design.media.MeltingArt
import me.onvo.design.media.artEdge
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme

/**
 * A game as nothing but its art. The picture melts into its own colors, and the name and one quiet
 * line stand on the darkened lower edge. Every grid and featured card in the Store uses this.
 */
@Composable
fun GameArtCard(
    art: String?,
    title: String,
    modifier: Modifier = Modifier,
    aspect: Float = 0.8f,
    isLarge: Boolean = false,
    line: @Composable () -> Unit = {},
    top: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(OnvoShape.xxl)
            .artEdge(OnvoShape.xxl),
    ) {
        MeltingArt(
            url = art,
            title = title,
            modifier = Modifier.fillMaxSize(),
            start = if (isLarge) 0.42f else 0.48f,
            targetSizePx = if (isLarge) 900 else 540,
        )
        Row(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(OnvoSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            content = top,
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(if (isLarge) OnvoSpacing.lg else OnvoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = (if (isLarge) OnvoTheme.type.title2 else OnvoTheme.type.callout).copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = if (isLarge) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            line()
        }
    }
}
