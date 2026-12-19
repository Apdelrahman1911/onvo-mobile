package me.onvo.ui.feature.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import me.onvo.domain.feature.feed.TrackPreview
import me.onvo.domain.feature.music.MediaTrack
import me.onvo.domain.feature.music.MusicMetadataProvider
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

/**
 * Music browser modal — RN reference: `modals/Music.jsx`.
 *
 * - 100dp tall top header with logo (text fallback), title "Send Music", and a close (×) button.
 * - 50dp full-width rounded search field (radius 50) with leading magnifier icon.
 * - 200ms debounce on the search text before issuing the `MusicMetadataProvider.search` call.
 * - When query is empty: shows the Explore placeholder (matches RN's `MusicExplore`).
 * - When query is non-empty + provider returns results: renders 56dp artwork + title/artist rows.
 *
 * The provider is `koinInject`ed. The current Phase 5 binding is
 * `StubMusicMetadataProvider` (returns an empty list — see `data/.../StubMusicMetadataProvider.kt`
 * and DECISIONS.md A.2), so until the real YouTube-API equivalent lands, this surface will show
 * "No metadata provider configured" under non-empty queries.
 */
@Composable
fun MusicSearchRoot(
    onClose: () -> Unit,
    onTrackPicked: (TrackPreview) -> Unit,
    provider: MusicMetadataProvider = koinInject(),
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<ImmutableList<MediaTrack>>(persistentListOf()) }
    var isSearching by remember { mutableStateOf(false) }
    var lastQueriedFor by remember { mutableStateOf<String?>(null) }

    // 200ms debounce — matches RN's `setTimeout(..., 200)` in modals/Music.jsx.
    LaunchedEffect(query) {
        if (query.isBlank()) {
            results = persistentListOf()
            lastQueriedFor = null
            return@LaunchedEffect
        }
        delay(200)
        isSearching = true
        results =
            runCatching { provider.search(query) }
                .getOrDefault(persistentListOf<MediaTrack>().toImmutableList())
                // Dedupe by id: the results LazyColumn keys by track id; a provider returning the same
                // track twice would crash the list ("Key … was already used"). Keeps the first.
                .distinctBy { it.id }
                .toImmutableList()
        lastQueriedFor = query
        isSearching = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        // ─── Header (100dp tall) ──────────────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .height(100.dp)
                .padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // RN renders `Logo` + "Send Music" title in a row — we use a text-only stand-in
            // (the airwave logo SVG isn't bridged into :ui yet).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(35.dp)
                        .clip(CircleShape)
                        .background(OnvoTheme.colors.surfaceVariant),
                )
                Spacer(Modifier.size(15.dp))
                Text(
                    "Send Music",
                    style = OnvoTheme.typography.titleLarge,
                    color = OnvoTheme.colors.onSurface,
                )
            }
            IconButton(onClick = onClose) {
                Text("×", style = OnvoTheme.typography.displaySmall, color = OnvoTheme.colors.onSurface)
            }
        }

        // ─── Search box (50dp, radius 50) ─────────────────────────────────
        // M32: RN `Music.jsx` searchInput is a borderless pure-#000 pill (radius 50, placeholder
        // #666, white text) — not an outlined field. Colours are hardcoded (not theme-derived) so
        // the always-dark music search field reads correctly regardless of app theme.
        TextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Search for song or track", color = Color(0xFF666666)) },
            shape = RoundedCornerShape(50.dp),
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Black,
                    unfocusedContainerColor = Color.Black,
                    disabledContainerColor = Color.Black,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OnvoTheme.spacing.lg)
                    .height(50.dp),
            leadingIcon = {
                Text("🔍", color = Color(0xFF666666))
            },
        )

        Spacer(Modifier.size(OnvoTheme.spacing.md))

        // ─── Results / Explore placeholder ────────────────────────────────
        when {
            query.isBlank() -> ExplorePlaceholder()
            isSearching ->
                Box(
                    Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Searching…", color = OnvoTheme.colors.onSurfaceVariant)
                }
            results.isEmpty() ->
                Box(
                    Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No metadata provider configured",
                        color = OnvoTheme.colors.onSurfaceVariant,
                        style = OnvoTheme.typography.bodyMedium,
                    )
                }
            else ->
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = OnvoTheme.spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
                ) {
                    items(results, key = { it.id }) { track ->
                        SearchResultRow(
                            track = track,
                            onClick = {
                                onTrackPicked(
                                    TrackPreview(
                                        trackId = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        artworkUrl = track.artworkUrl,
                                        durationMs = track.durationMs,
                                    ),
                                )
                            },
                        )
                    }
                }
        }
    }
}

@Composable
private fun SearchResultRow(
    track: MediaTrack,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = OnvoTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(OnvoTheme.colors.surfaceVariant),
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = OnvoTheme.typography.bodyLarge,
                color = OnvoTheme.colors.onSurface,
            )
            Text(
                track.artist,
                style = OnvoTheme.typography.bodySmall,
                color = OnvoTheme.colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExplorePlaceholder() {
    Column(
        Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Explore",
            style = OnvoTheme.typography.titleMedium,
            color = OnvoTheme.colors.onSurface,
        )
        Spacer(Modifier.size(OnvoTheme.spacing.sm))
        Text(
            "Type above to search for songs or tracks.",
            style = OnvoTheme.typography.bodyMedium,
            color = OnvoTheme.colors.onSurfaceVariant,
        )
    }
}
