package me.onvo.ui.feature.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.onvo.domain.feature.music.Lyrics

/**
 * Lyrics tab — RN reference `components/player/expanded/LyricsTab.jsx:1-71`.
 *
 *  - Empty state: centered "No lyrics available" muted text when [lyrics] is null
 *    or its `lines` list is empty (RN `LyricsTab.jsx:26-29`).
 *  - Populated state: vertically scrolling list of centered 18-sp white lines
 *    with 16-dp vertical spacing (RN styles `lyricsLine` + `lyricsText`).
 *
 * Synced timestamps are accepted but not highlighted yet — RN doesn't ship a
 * karaoke highlighter either; both render every line at the same weight. The
 * `lyrics.isSynced` flag is reserved for a future highlight pass driven by
 * `MusicPlayerContract.State.positionMs`.
 */
@Composable
fun LyricsTab(lyrics: Lyrics?) {
    val lines = lyrics?.lines ?: emptyList()
    if (lines.isEmpty()) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 40.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "No lyrics available",
                color = Color(0xFF666666),
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // M8: key by index+timeMs. Lyrics lines have no id and frequently repeat
        // (choruses share `text`; unsynced lyrics share `timeMs == 0`), so only the
        // index guarantees a unique, stable key for the LazyColumn.
        itemsIndexed(lines, key = { index, line -> "$index:${line.timeMs}" }) { _, line ->
            Text(
                line.text,
                color = Color.White,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}
