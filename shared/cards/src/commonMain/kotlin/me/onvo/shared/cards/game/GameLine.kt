package me.onvo.shared.cards.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.onvo.design.components.isLargeText
import me.onvo.design.media.CoverAspect
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoRadius
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.games.Game

/**
 * A game in any list, picker or ranking: its wide art, its name, and one quiet line.
 */
@Composable
fun GameLine(
    game: Game,
    modifier: Modifier = Modifier,
    note: String? = null,
    place: String? = null,
) {
    val isLarge = isLargeText()
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameCover(
            game = game,
            modifier = Modifier.width(112.dp),
            aspect = CoverAspect.Wide,
            radius = OnvoRadius.lg,
            place = place,
            showsPlayers = false,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xs)) {
            Text(
                text = GameWords.title(game),
                style = OnvoTheme.type.headline,
                color = OnvoTheme.colors.text,
                maxLines = if (isLarge) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = note ?: GameWords.line(tr(game.category.titleKey), GameWords.players(game)),
                style = OnvoTheme.type.meta,
                color = OnvoTheme.colors.textSecondary,
                maxLines = if (isLarge) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
