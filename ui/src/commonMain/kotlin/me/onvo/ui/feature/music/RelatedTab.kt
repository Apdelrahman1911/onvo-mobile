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
 * "RELATED" tab — RN reference `RelatedTab.jsx:1-23`. Identical FlatList of
 * [SongItem] rows as [QueueTab]. Empty state copy differs ("No related songs
 * found") and matches RN's `RelatedTab.jsx:17`.
 */
@Composable
fun RelatedTab(
    related: ImmutableList<MediaTrack>,
    onTrackPicked: (MediaTrack) -> Unit,
) {
    if (related.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "No related songs found",
                color = Color(0xFF666666),
                fontSize = 16.sp,
            )
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
    ) {
        items(related, key = { it.id }) { track ->
            SongItem(track = track, onPlay = { onTrackPicked(track) })
        }
    }
}
