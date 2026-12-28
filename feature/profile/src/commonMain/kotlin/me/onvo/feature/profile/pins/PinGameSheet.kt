package me.onvo.feature.profile.pins

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import me.onvo.core.error.text
import me.onvo.core.result.AppResult
import me.onvo.core.text.Strings
import me.onvo.design.components.OnvoTextField
import me.onvo.design.controls.ButtonKind
import me.onvo.design.controls.ButtonSize
import me.onvo.design.controls.LocalToasts
import me.onvo.design.controls.OnvoButton
import me.onvo.design.controls.OnvoSheet
import me.onvo.design.controls.SheetHeader
import me.onvo.design.icons.OnvoIcon
import me.onvo.design.text.tr
import me.onvo.design.theme.OnvoShape
import me.onvo.design.theme.OnvoSpacing
import me.onvo.design.theme.OnvoTheme
import me.onvo.domain.games.Game
import me.onvo.domain.games.GamePin
import me.onvo.domain.games.GamesRepository
import me.onvo.shared.cards.game.GameLine
import org.koin.compose.koinInject

/**
 * Pins a game to the own profile with a short optional note (up to 40 chars), or edits/removes
 * an existing pin. Creators may pin up to [GamePin.LIMIT] games.
 */
@Composable
fun PinGameSheetRoot(
    gameId: String,
    onDismiss: () -> Unit,
    gamesRepo: GamesRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val toasts = LocalToasts.current
    var game by remember(gameId) { mutableStateOf(gamesRepo.peek(gameId)) }
    var text by remember(gameId) { mutableStateOf(game?.pinNote.orEmpty()) }
    var isBusy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(gameId) {
        if (game == null) {
            val loaded = (gamesRepo.load(gameId) as? AppResult.Success)?.value
            if (loaded != null) {
                game = loaded
                text = loaded.pinNote.orEmpty()
            }
        }
    }

    val normalized = text.trim().replace(Regex("\\s+"), " ")
    val isPinned = game?.pinned == true

    fun submit(pin: Boolean) {
        if (isBusy) return
        if (pin && normalized.length > GamePin.NOTE_LIMIT) return
        isBusy = true
        problem = null
        scope.launch {
            try {
                when (val res = gamesRepo.setPinned(gameId, pin, if (pin) normalized else null)) {
                    is AppResult.Success -> {
                        val toastKey =
                            when {
                                !pin -> "profile.games.unpinnedToast"
                                isPinned -> "postMenu.edited"
                                else -> "profile.games.pinnedToast"
                            }
                        toasts.success(Strings.text(toastKey))
                        onDismiss()
                    }
                    is AppResult.Failure -> problem = res.error.text()
                }
            } finally {
                isBusy = false
            }
        }
    }

    OnvoSheet(onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            SheetHeader(tr("profile.games.pin"), onClose = onDismiss)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OnvoSpacing.page)
                    .padding(top = OnvoSpacing.sm, bottom = OnvoSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(OnvoSpacing.lg),
            ) {
                game?.let { current ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(OnvoTheme.colors.cardRaised, OnvoShape.card)
                            .padding(OnvoSpacing.md),
                    ) {
                        GameLine(game = current, note = normalized.ifEmpty { null })
                    }
                }
                OnvoTextField(
                    label = tr("profile.pin.note"),
                    text = text,
                    onTextChange = { text = it },
                    prompt = tr("profile.pin.example"),
                    error = problem,
                    limit = GamePin.NOTE_LIMIT,
                )
                Column(verticalArrangement = Arrangement.spacedBy(OnvoSpacing.sm)) {
                    OnvoButton(
                        title = tr(if (isPinned) "editProfile.saveShort" else "profile.games.pin"),
                        onClick = { submit(true) },
                        icon = if (isPinned) null else OnvoIcon.Pin,
                        size = ButtonSize.Large,
                        fullWidth = true,
                        isLoading = isBusy,
                        enabled = normalized.length <= GamePin.NOTE_LIMIT,
                    )
                    if (isPinned) {
                        OnvoButton(
                            title = tr("profile.games.unpin"),
                            onClick = { submit(false) },
                            kind = ButtonKind.Plain,
                            fullWidth = true,
                            enabled = !isBusy,
                        )
                    }
                }
            }
        }
    }
}
