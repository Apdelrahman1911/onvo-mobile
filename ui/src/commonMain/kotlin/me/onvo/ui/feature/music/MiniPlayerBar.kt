package me.onvo.ui.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import me.onvo.presentation.feature.misc.MusicPlayerContract
import me.onvo.presentation.feature.misc.MusicPlayerViewModel
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * Mini player surface — mounted above the bottom tab bar in [me.onvo.ui.navigation.OnvoNavHost].
 *
 * RN reference: `components/player/PlayerUI.jsx:74-145` + `PlayerBottom.jsx`.
 *
 * Auto-hides when `state.nowPlaying == null` (RN `PlayerBottom.jsx:10-17` early-returns null
 * when `player` is null). Tapping anywhere except the play/close buttons expands to the
 * full-screen player ([onExpand]).
 *
 * Visual contract:
 *  - 1-dp progress strip painted at the top edge (RN `playerIndecator` style absolutely
 *    positioned with `marginTop: -4` on Android / -18 on iOS, then `height:10` with a
 *    transparent thumb — effectively a 1-dp visual strip). Track filled to current %
 *    in `colors.accent`, remainder in `colors.border` (RN `mainColor` / `lightBorderMixed`).
 *  - 45-dp r=10 poster on the left.
 *  - Title (bold) + artist (white @ 0.5 alpha) Column.
 *  - 35×35 play/pause button, then 35×35 close (×).
 *  - 50-dp minHeight with paddingTop 12 + paddingBottom 10 (RN `PlayerUI.jsx:148-154`).
 *
 * The VM is shared with [MusicPlayerRoot] — both call `koinViewModel<MusicPlayerViewModel>()`
 * and Koin's default `viewModel` scope ties the instance to the nearest ViewModelStoreOwner
 * (the route Box in `OnvoNavHost`'s SignedInShell). This guarantees a single VM observes
 * `MusicRepository.nowPlaying` for the lifetime of the signed-in shell.
 */
@Composable
fun MiniPlayerBar(
    onExpand: () -> Unit,
    viewModel: MusicPlayerViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Derive the slow-changing fields so the bar does NOT recompose on every ~4Hz positionMs tick —
    // only the progress strip (which reads positionMs in its own child scope) updates at that rate.
    val track = remember { derivedStateOf { state.nowPlaying } }.value ?: return
    val isPlaying by remember { derivedStateOf { state.isPlaying } }

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .background(OnvoTheme.colors.background.copy(alpha = 0.92f))
            .clickable(onClick = onExpand),
    ) {
        // ─── 1-px top progress strip — positionMs read deferred into the child. ───
        MiniPlayerProgress(
            progress = {
                val dur = track.durationMs.coerceAtLeast(1L).toFloat()
                (state.positionMs.toFloat() / dur).coerceIn(0f, 1f)
            },
        )

        // ─── Player row. ───────────────────────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp, start = 10.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 45×45 r=10 poster.
            Box(
                Modifier
                    .size(45.dp)
                    .clip(RoundedCornerShape(10.dp))
                    // RN parity: album-art placeholder is the light translucent fill (rgba(255,255,255,0.1)).
                    .background(OnvoTheme.colors.threadBorder),
            ) {
                val art = track.artworkUrl
                if (!art.isNullOrBlank()) {
                    AsyncImage(
                        model = art,
                        contentDescription = null,
                        modifier = Modifier.size(45.dp).clip(RoundedCornerShape(10.dp)),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            // Title + artist column.
            Column(
                Modifier.weight(1f),
            ) {
                Text(
                    track.title,
                    color = OnvoTheme.colors.onSurface,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    track.artist,
                    color = OnvoTheme.colors.onSurface.copy(alpha = 0.5f),
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            // Play/Pause — 35×35 hit target, 24-dp glyph.
            MiniPlayerControl(
                glyph = if (isPlaying) "⏸" else "▶",
                label = if (isPlaying) "Pause" else "Play",
                onClick = { viewModel.onIntent(MusicPlayerContract.Intent.PlayPauseToggled) },
            )
            Spacer(Modifier.width(2.dp))
            // Close (×) — RN `removePlayer`.
            MiniPlayerControl(
                glyph = "×",
                label = "Close player",
                onClick = { viewModel.onIntent(MusicPlayerContract.Intent.DismissPlayer) },
            )
        }
    }
}

/**
 * 1-dp top progress strip. [progress] is a deferred provider so the positionMs read happens in THIS
 * composable's scope — only the strip recomposes at the ~4Hz playback tick, not the whole bar.
 */
@Composable
private fun MiniPlayerProgress(progress: () -> Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(OnvoTheme.colors.border),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress())
                .fillMaxHeight()
                // RN parity: the player progress fill is mainColor (white), not brand purple.
                .background(OnvoTheme.colors.onSurface),
        )
    }
}

/**
 * 35×35 mini-player control button. Tappable hit area with a text glyph
 * fallback (Compose Multiplatform doesn't ship the RN PNGs on every target,
 * and Tasks #124-126 don't migrate them yet — text glyphs match the existing
 * fallback pattern in MiscRoots.kt's QrHubIcons consumer). The `Modifier`
 * propagates [stopPropagation] semantics implicitly: clickable children
 * consume the press before the row's outer clickable fires, matching RN's
 * `TouchableButton` nesting in `PlayerUI.jsx:107-141`.
 */
@Composable
private fun MiniPlayerControl(
    glyph: String,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(35.dp)
            .minimumInteractiveComponentSize()
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            glyph,
            color = OnvoTheme.colors.onSurface,
            fontSize = 20.sp,
        )
    }
}
