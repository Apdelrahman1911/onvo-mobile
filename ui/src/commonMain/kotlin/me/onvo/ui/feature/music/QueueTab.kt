package me.onvo.ui.feature.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import me.onvo.domain.feature.music.MediaTrack

/**
 * "UP NEXT" tab — RN reference `QueueTab.jsx:1-28`. Renders the player's
 * queue as a vertical list of [SongItem] rows; empty state matches RN's
 * "No songs in queue" copy.
 */
@Composable
fun QueueTab(
    queue: ImmutableList<MediaTrack>,
    onTrackPicked: (MediaTrack) -> Unit,
) {
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No songs in queue",
                color = Color(0xFF666666),
                fontSize = 16.sp,
            )
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
    ) {
        items(queue, key = { it.id }) { track ->
            SongItem(track = track, onPlay = { onTrackPicked(track) })
        }
    }
}
