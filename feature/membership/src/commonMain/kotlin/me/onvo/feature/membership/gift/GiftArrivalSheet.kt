package me.onvo.feature.membership.gift

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlin.time.Clock
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.error.isNotFound
import me.onvo.core.format.OnvoFormat
import me.onvo.core.result.AppResult
import me.onvo.design.badges.BadgeArtwork
import me.onvo.design.components.EmptyState
import me.onvo.design.components.ErrorState
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoSheet
import me.onvo.design.controls.SheetHeader
import me.onvo.design.controls.SheetStyle
import me.onvo.design.controls.Spinner
import me.onvo.design.haptics.rememberHaptics
import me.onvo.design.icons.Icon
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.LocalLanguage
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.membership.GiftsRepository
import me.onvo.domain.membership.MembershipRepository
import me.onvo.domain.membership.ReceivedGift
import me.onvo.feature.membership.plan.PlanHero
import me.onvo.navigation.LocalNavigator
import me.onvo.navigation.Route
import me.onvo.navigation.Sheet
import org.koin.compose.koinInject

/** Celebration sheet shown when a user receives an ONVO Plus gift. */
@Composable
fun GiftArrivalSheetRoot(
    order: String,
    onDismiss: () -> Unit,
    gifts: GiftsRepository = koinInject(),
    membership: MembershipRepository = koinInject(),
) {
    val navigator = LocalNavigator.current
    val haptics = rememberHaptics()
    val language = LocalLanguage.current
    val scope = rememberCoroutineScope()

    var gift by remember(order) { mutableStateOf<ReceivedGift?>(null) }
    var isLoading by remember(order) { mutableStateOf(true) }
    var error by remember(order) { mutableStateOf<AppError?>(null) }
    var hasLanded by remember(order) { mutableStateOf(false) }

    suspend fun load() {
        isLoading = true
        error = null
        when (val res = gifts.gift(order)) {
            is AppResult.Success -> {
                gift = res.value
                isLoading = false
                hasLanded = true
                haptics.success()
                scope.launch { gifts.seen(order) }
                scope.launch { membership.refresh() }
            }
            is AppResult.Failure -> {
                error = res.error
                isLoading = false
            }
        }
    }

    LaunchedEffect(order) { load() }

    val loaded = gift
    val isOver = loaded?.isOver(Clock.System.now()) == true
    val title =
        loaded?.sender?.let { tr("gift.from", "name" to it.name) }
            ?: tr("membership.plan.plus")
    val subtitle =
        when {
            loaded == null -> ""
            isOver -> tr("gift.ended", "date" to (loaded.endsAt?.let { OnvoFormat.date(it, language) }.orEmpty()))
            else -> "${tr("membership.plan.plus")} · ${giftLengthText(loaded.months)}"
        }
    val note =
        loaded?.endsAt?.takeIf { !isOver }?.let { tr("gift.ends", "date" to OnvoFormat.date(it, language)) }

    OnvoSheet(onDismiss, style = SheetStyle.Tall) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SheetHeader("", onClose = onDismiss)
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = OnvoSpacing.page)
                    .padding(bottom = OnvoSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(OnvoSpacing.section),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlanHero(
                    art = BadgeArtwork.Plus,
                    title = title,
                    text = subtitle,
                    note = note,
                    isSealed = hasLanded,
                )
                when {
                    isLoading -> Box(Modifier.padding(OnvoSpacing.xl)) { Spinner() }
                    error?.isNotFound == true -> EmptyState(tr("gift.missing"), icon = OnvoIcon.Gift)
                    error != null -> ErrorState(error, onRetry = { scope.launch { load() } })
                    loaded != null -> {
                        if (!isOver) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(OnvoShape.card)
                                    .background(OnvoTheme.colors.cardRaised)
                                    .padding(OnvoSpacing.lg + 4.dp),
                                verticalArrangement = Arrangement.spacedBy(OnvoSpacing.xl),
                            ) {
                                GiftBenefitRow(OnvoIcon.Waveform, tr("membership.welcome.voice"))
                                GiftBenefitRow(OnvoIcon.CheckDouble, tr("membership.welcome.receipts"))
                                GiftBenefitRow(OnvoIcon.Link, tr("membership.welcome.link"))
                            }
                        }
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                            loaded.sender?.let { sender ->
                                OnvoButton(
                                    title = tr("gift.thank", "name" to sender.name),
                                    onClick = {
                                        onDismiss()
                                        navigator.open(Route.Direct(sender.username))
                                    },
                                    icon = OnvoIcon.Chat,
                                    size = ButtonSize.Large,
                                    fullWidth = true,
                                )
                            }
                            if (!isOver) {
                                OnvoButton(
                                    title = tr("rooms.create"),
                                    onClick = {
                                        onDismiss()
                                        navigator.present(Sheet.CreateRoom(null))
                                    },
                                    icon = OnvoIcon.Door,
                                    kind = ButtonKind.Secondary,
                                    size = ButtonSize.Large,
                                    fullWidth = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GiftBenefitRow(
    icon: OnvoIcon,
    text: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, size = 22.dp, tint = OnvoTheme.colors.accent)
        Text(text, style = OnvoTheme.type.callout, color = OnvoTheme.colors.text)
    }
}
