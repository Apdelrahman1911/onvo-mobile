package me.onvo.feature.studio.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import me.onvo.core.format.RelativeTime
import me.onvo.design.controls.pressable
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.media.CoverAspect
import me.onvo.design.media.CoverImage
import me.onvo.design.text.autoDirection
import me.onvo.design.theme.LocalLanguage
import me.onvo.design.theme.OnvoRadius
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.build.BuildSession
import me.onvo.domain.build.Project

/**
 * One build chat row with game cover art + agent mark badge, title, live state line, and
 * working spinner or relative timestamp — matching `BuildSessionRow.swift`.
 */
@Composable
internal fun BuildSessionRow(
    session: BuildSession,
    state: BuildSession.State,
    project: Project?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = OnvoTheme.colors
    val language = LocalLanguage.current
    val subtitleColor =
        when (state) {
            BuildSession.State.Waiting, BuildSession.State.Ready -> colors.accent
            BuildSession.State.Failed -> colors.danger
            BuildSession.State.Working, BuildSession.State.Idle -> colors.textSecondary
        }
    val timeLabel = session.updatedAt?.let { RelativeTime.short(it, Clock.System.now(), language) }.orEmpty()

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .pressable(onClick)
                .padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.sm)
                .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SessionPicture(session = session, project = project)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = session.title,
                style = OnvoTheme.type.callout.copy(fontWeight = FontWeight.SemiBold).autoDirection(),
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = BuildSteps.stateLine(session, state, project),
                style = OnvoTheme.type.meta,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state == BuildSession.State.Working) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.textSecondary,
            )
        } else if (timeLabel.isNotEmpty()) {
            Text(
                text = timeLabel,
                style = OnvoTheme.type.caption,
                color = colors.textTertiary,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun SessionPicture(
    session: BuildSession,
    project: Project?,
) {
    val coverUrl = project?.images?.firstOrNull() ?: session.image
    if (coverUrl != null || project != null) {
        Box(Modifier.size(48.dp)) {
            CoverImage(
                url = coverUrl,
                title = project?.title ?: session.title,
                modifier = Modifier.size(48.dp),
                aspect = CoverAspect.Square,
                radius = OnvoRadius.lg,
            )
            session.agent?.let { agent ->
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(OnvoTheme.colors.canvas)
                        .padding(2.dp),
                ) {
                    BuilderAgentBadge(agent = agent, size = 20.dp)
                }
            }
        }
    } else {
        BuilderAgentBadge(agent = session.agent, size = 48.dp)
    }
}

/** Clean monogram/icon mark for Codex, Claude Code, or generic builder AI. */
@Composable
internal fun BuilderAgentBadge(
    agent: String?,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val lower = agent.orEmpty().lowercase()
    val (bg, fg, icon) =
        when {
            "claude" in lower -> Triple(Color(0xFFD97757), Color.White, OnvoIcon.Sparkles)
            "codex" in lower || "openai" in lower -> Triple(Color(0xFF10A37F), Color.White, OnvoIcon.Terminal)
            else -> Triple(OnvoTheme.colors.fill, OnvoTheme.colors.textSecondary, OnvoIcon.Bot)
        }
    val corner = (size * 0.28f).coerceAtLeast(6.dp)
    Box(
        modifier = modifier.size(size).clip(RoundedCornerShape(corner)).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label = null, size = size * 0.52f, tint = fg)
    }
}
