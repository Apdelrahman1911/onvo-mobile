package me.onvo.ui.feature.misc

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.repository.CatalogKind
import me.onvo.domain.repository.MediaCatalog
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogSheet(onClose: () -> Unit, selected: (PostContent) -> Unit) {
    val catalog = koinInject<MediaCatalog>()
    var kind by remember { mutableStateOf(CatalogKind.Movie) }
    var query by remember { mutableStateOf("") }
    var retry by remember { mutableIntStateOf(0) }
    var rows by remember(kind, query) { mutableStateOf<List<PostContent>>(emptyList()) }
    var failed by remember(kind, query) { mutableStateOf(false) }
    var loading by remember(kind, query) { mutableStateOf(query.trim().length >= 2) }
    LaunchedEffect(query, kind, retry) {
        if (query.trim().length < 2) return@LaunchedEffect
        failed = false
        loading = true
        delay(350)
        when (val result = catalog.search(kind, query)) {
            is AppResult.Success -> rows = result.value
            is AppResult.Failure -> failed = true
        }
        loading = false
    }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = OnvoTheme.colors.background) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CatalogKind.entries.forEach { option ->
                    FilterChip(selected = kind == option, onClick = { kind = option }, label = {
                        Text(when (option) {
                            CatalogKind.Movie -> onvoText("Movies", "أفلام")
                            CatalogKind.Television -> onvoText("TV shows", "مسلسلات")
                            CatalogKind.Song -> onvoText("Songs", "أغانٍ")
                        })
                    })
                }
            }
            OutlinedTextField(query, { query = it.take(100) }, singleLine = true,
                label = { Text(onvoText("Search by title", "ابحث بالعنوان")) }, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 360.dp)) {
                when {
                    loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    failed -> item { TextButton({ retry++ }) { Text(onvoText("Search failed. Retry", "تعذّر البحث. حاول مجددًا")) } }
                    query.trim().length >= 2 && rows.isEmpty() -> item { Text(onvoText("No matches", "لا توجد نتائج")) }
                    else -> items(rows) { row ->
                        CatalogLabel(row, Modifier.fillMaxWidth().clickable { selected(row) })
                    }
                }
            }
        }
    }
}

@Composable
internal fun CatalogLabel(content: PostContent, modifier: Modifier) {
    val (title, subtitle, image) = when (content) {
        is PostContent.Music -> Triple(content.track.title, content.track.artist, content.track.artworkUrl)
        is PostContent.Movie -> Triple(content.movie.title, content.movie.overview, content.movie.posterUrl)
        else -> return
    }
    Row(modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (image != null) AsyncImage(image, null, Modifier.size(48.dp).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(title, style = OnvoTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = OnvoTheme.typography.bodySmall, maxLines = 2,
                color = OnvoTheme.colors.onSurfaceVariant, overflow = TextOverflow.Ellipsis)
        }
    }
}
