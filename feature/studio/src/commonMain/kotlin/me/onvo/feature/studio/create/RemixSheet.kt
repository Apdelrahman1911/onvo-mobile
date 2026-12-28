package me.onvo.feature.studio.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.onvo.core.result.AppResult
import me.onvo.design.components.Chip
import me.onvo.design.components.ChipRow
import me.onvo.design.components.OnvoTextField
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.SheetHeader
import me.onvo.design.haptics.rememberHaptics
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.media.CoverImage
import me.onvo.design.text.tr
import me.onvo.design.theme.LocalLanguage
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.games.Game
import me.onvo.domain.games.GamesRepository
import me.onvo.domain.session.SessionStore
import me.onvo.domain.session.member
import me.onvo.navigation.AppLink
import me.onvo.navigation.LocalNavigator
import me.onvo.navigation.MembershipTopic
import me.onvo.navigation.Sheet
import org.koin.compose.koinInject

/** Streamlined Remix sheet opened from Build or Game detail (`Sheet.Remix`). */
@Composable
internal fun RemixSheetRoot(
    gameId: String,
    games: GamesRepository = koinInject(),
    session: SessionStore = koinInject(),
) {
    val navigator = LocalNavigator.current
    val haptics = rememberHaptics()
    val language = LocalLanguage.current
    val sessionState by session.state.collectAsStateWithLifecycle()
    val isCreator = sessionState.member?.author?.membershipBadge == "creator"

    var game by remember(gameId) { mutableStateOf(games.peek(gameId)) }
    var idea by remember(gameId) { mutableStateOf("") }

    LaunchedEffect(gameId) {
        if (game == null) {
            val res = games.load(gameId)
            if (res is AppResult.Success) game = res.value
        }
    }

    val title = game?.text(language)?.title ?: game?.title.orEmpty()
    val presets = remember { listOf("harder", "friends", "look", "sound") }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SheetHeader(tr("games.remix"), onClose = navigator::dismiss)
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OnvoSpacing.page)
                .padding(top = OnvoSpacing.xl, bottom = OnvoSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xl),
        ) {
            CoverImage(
                url = game?.cover,
                title = title,
                modifier =
                    Modifier
                        .size(148.dp)
                        .shadow(18.dp, OnvoShape.xxl),
                radius = 34.dp,
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (title.isNotEmpty()) {
                    Text(
                        title,
                        style = OnvoTheme.type.title,
                        color = OnvoTheme.colors.text,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    tr("studio.create.remix.note"),
                    style = OnvoTheme.type.callout,
                    color = OnvoTheme.colors.textSecondary,
                    textAlign = TextAlign.Center,
                )
            }
            if (isCreator) {
                ChipRow {
                    for (key in presets) {
                        val label = tr("build.next.$key")
                        Chip(
                            title = label,
                            onClick = {
                                haptics.select()
                                idea = label
                            },
                            isOn = idea == label,
                        )
                    }
                }
                OnvoTextField(
                    label = tr("games.remix"),
                    text = idea,
                    onTextChange = { idea = it },
                    prompt = tr("studio.create.remix.note"),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = OnvoSpacing.page, vertical = OnvoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
        ) {
            if (isCreator) {
                OnvoButton(
                    title = tr("games.remix"),
                    onClick = {
                        navigator.dismiss()
                        navigator.open(AppLink.Remix(gameId))
                    },
                    icon = OnvoIcon.Shuffle,
                    size = ButtonSize.Large,
                    fullWidth = true,
                )
            } else {
                OnvoButton(
                    title = tr("membership.action.exploreCreator"),
                    onClick = {
                        navigator.dismiss()
                        navigator.present(Sheet.Membership(plan = AppLink.Plan.Creator, topic = MembershipTopic.Remix))
                    },
                    icon = OnvoIcon.Sparkles,
                    size = ButtonSize.Large,
                    fullWidth = true,
                )
                OnvoButton(
                    title = tr("common.close"),
                    onClick = navigator::dismiss,
                    kind = ButtonKind.Secondary,
                    size = ButtonSize.Large,
                    fullWidth = true,
                )
            }
            Spacer(Modifier.height(OnvoSpacing.xs))
        }
    }
}
