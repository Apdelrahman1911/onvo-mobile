package me.onvo.ui.feature.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import me.onvo.domain.feature.music.MediaTrack

/**
 * Shared row for QueueTab + RelatedTab. RN reference: `SongItem.jsx:12-54`.
 *
 *  - 50-dp r=8 leading poster (RN `SongItem.jsx:75-81` — slightly larger than
 *    the mini player's 45dp).
 *  - Title (16-sp white 500) + artist (14-sp muted) Column.
 *  - Tap-to-play fires [onPlay] — calls `setPlayer(item)` in RN.
 *
 * The RN `+ / −` queue-toggle trailing button is intentionally not ported here
 * because the KMP `MusicRepository.queue` is a Flow owned by the repository,
 * not a mutable ref the UI can splice into. Re-introducing it requires a
 * dedicated `addToQueue` / `removeFromQueue` intent — left as a follow-up;
 * the visible tap-to-play is the primary affordance in both tabs.
 */
@Composable
fun SongItem(
    track: MediaTrack,
    onPlay: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Play", role = Role.Button, onClick = onPlay)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF333333)),
        ) {
            val art = track.artworkUrl
            if (!art.isNullOrBlank()) {
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    modifier = Modifier.size(50.dp).clip(RoundedCornerShape(8.dp)),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                track.artist,
                color = Color(0xFFAAAAAA),
                fontSize = 14.sp,
                maxLines = 1,
            )
        }
    }
}
