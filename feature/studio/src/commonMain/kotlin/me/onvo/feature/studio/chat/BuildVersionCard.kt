package me.onvo.feature.studio.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.OnvoButton
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.media.CoverImage
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.MindwireToolCall
import me.onvo.domain.build.StagedVersion

/**
 * Inline finished-version card rendered for `games_stage` and `games_reuse_build` tool calls,
 * matching `BuildVersionCard.swift`.
 */
@Composable
internal fun BuildVersionCard(
    call: MindwireToolCall,
    onPlay: (game: String, version: Int) -> Unit,
    onShare: (game: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val staged = BuildSteps.stagedVersion(call.output)
    if (staged != null) {
        StagedCard(staged, onPlay, onShare, modifier)
    } else {
        val failed = call.isError || call.status == MindwireToolCall.Status.Failed
        val tint = if (failed) OnvoTheme.colors.danger else OnvoTheme.colors.textSecondary
        Row(
            modifier = modifier.heightIn(min = 32.dp).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (failed) OnvoIcon.Alert else OnvoIcon.Rocket, label = null, size = 18.dp, tint = tint)
            Text(
                text = tr(if (failed) "build.version.failed" else "build.step.stage"),
                style = OnvoTheme.type.meta,
                color = tint,
            )
        }
    }
}

@Composable
private fun StagedCard(
    staged: StagedVersion,
    onPlay: (game: String, version: Int) -> Unit,
    onShare: (game: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OnvoTheme.colors
    Column(
        modifier =
            modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .padding(vertical = OnvoSpacing.xs)
                .clip(OnvoShape.card)
                .background(colors.card),
    ) {
        CoverImage(
            url = staged.images.firstOrNull(),
            title = staged.title,
            modifier = Modifier.fillMaxWidth(),
            radius = 0.dp,
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(OnvoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = staged.title,
                    style = OnvoTheme.type.title2,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tr("build.version.ready", "version" to staged.version),
                    style = OnvoTheme.type.meta,
                    color = colors.textSecondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
            ) {
                OnvoButton(
                    title = tr("build.version.play"),
                    onClick = { onPlay(staged.game, staged.version) },
                    modifier = Modifier.weight(1f),
                    icon = OnvoIcon.Play,
                    kind = ButtonKind.Inverse,
                    fullWidth = true,
                )
                OnvoButton(
                    title = tr("build.version.share"),
                    onClick = { onShare(staged.game) },
                    modifier = Modifier.weight(1f),
                    kind = ButtonKind.Secondary,
                    fullWidth = true,
                )
            }
        }
    }
}
