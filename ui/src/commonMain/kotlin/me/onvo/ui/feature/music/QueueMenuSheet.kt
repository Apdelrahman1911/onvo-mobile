package me.onvo.ui.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.onvo.domain.feature.music.MediaTrack
import me.onvo.presentation.feature.misc.MusicPlayerContract

/**
 * QueueMenu — RN reference `components/player/expanded/QueueMenu.jsx` opened
 * from `ExpandedMusicPlayer.jsx:70-83`.
 *
 * Rendered inline at the bottom of [MusicPlayerRoot] when [visible] is true.
 * RN sizes the sheet as `height - 200` (i.e., 200-dp gap at the top of the
 * screen); KMP mirrors that with a `weight(1f)` content area inside a Column
 * that itself anchors to the bottom of the player Scaffold and reserves a
 * 200-dp top inset (the player album-art area peeks through).
 *
 * Visual contract per RN's `QueueMenu.jsx:94-158`:
 *  - Container rounded on top corners (radius 20), backdrop tinted
 *    `rgba(18,20,22,0.8)` — Compose Multiplatform Desktop has no native blur
 *    so the solid translucent fill is the closest match.
 *  - 30-dp × 4-dp handle bar centered at the top.
 *  - Row of three pill tabs UP NEXT / RELATED / LYRICS — RN order, not alphabetical.
 *    Active pill uses a filled background; inactive pills are transparent.
 *
 * Body switches between [QueueTab] / [RelatedTab] / [LyricsTab] driven by
 * [state.activeTab]. The contract enum is `Queue, Related, Lyrics` in that
 * order which matches the visual RN tab order — see `MusicPlayerContract.Tab`.
 */
@Composable
fun QueueMenuSheet(
    state: MusicPlayerContract.State,
    onTabPicked: (MusicPlayerContract.Tab) -> Unit,
    onTrackPicked: (MediaTrack) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Scrim background: tap outside the sheet to dismiss.
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.4f))
            .clickable(onClick = onDismiss),
    ) {
        // The sheet itself — RN sizes it `height - 200`, so we leave a
        // 200-dp top spacer (Column) and let the rest of the inner Box expand.
        // The inner Box catches taps to prevent them propagating to the scrim.
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(200.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    // RN parity (`QueueMenu.jsx:79-85`): rgba(18,20,22) — translucent + blur on iOS,
                    // opaque on Android. KMP has no blur layer here, so use the opaque Android value
                    // rather than 0.8/0.95 (which without blur would let sharp content bleed through).
                    .background(Color(0xFF121416))
                    // Consume taps on the sheet body so they don't fall through to the scrim and
                    // dismiss it. `enabled = false` does NOT consume pointer input; a no-indication
                    // clickable does (without a ripple flashing across the whole sheet).
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                // ─── Handle bar (30×4 dp). ─────────────────────────────────
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .height(4.dp)
                            .width(30.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(Color.White.copy(alpha = 0.2f)),
                    )
                }
                // ─── Pill tabs. ────────────────────────────────────────────
                PillTabRow(state.activeTab, onTabPicked)
                // ─── Tab content (fills the remainder). ────────────────────
                Box(Modifier.fillMaxWidth().weight(1f).padding(top = 4.dp)) {
                    when (state.activeTab) {
                        MusicPlayerContract.Tab.Queue ->
                            QueueTab(queue = state.queue, onTrackPicked = onTrackPicked)
                        MusicPlayerContract.Tab.Related ->
                            RelatedTab(related = state.related, onTrackPicked = onTrackPicked)
                        MusicPlayerContract.Tab.Lyrics ->
                            LyricsTab(lyrics = state.lyrics)
                    }
                }
            }
        }
    }
}

/**
 * The 3-pill tab strip. Active pill = filled accent + white text;
 * inactive = transparent + accent text. Per RN `QueueMenu.jsx:117-135`
 * the pill paddings are 16-h × 12-v with a 20-dp corner radius; KMP uses
 * the same dimensions but renders only the active pill background (the
 * inactive RN pills also have no background — `activeTabButton` is the
 * only style with `backgroundColor: '#333'`).
 */
@Composable
private fun PillTabRow(
    active: MusicPlayerContract.Tab,
    onPick: (MusicPlayerContract.Tab) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PillTab(label = "UP NEXT", selected = active == MusicPlayerContract.Tab.Queue, onClick = {
            onPick(MusicPlayerContract.Tab.Queue)
        }, modifier = Modifier.weight(1f))
        PillTab(label = "RELATED", selected = active == MusicPlayerContract.Tab.Related, onClick = {
            onPick(MusicPlayerContract.Tab.Related)
        }, modifier = Modifier.weight(1f))
        PillTab(label = "LYRICS", selected = active == MusicPlayerContract.Tab.Lyrics, onClick = {
            onPick(MusicPlayerContract.Tab.Lyrics)
        }, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PillTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Color(0xFF333333) else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Color.White else Color(0xFF666666),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
