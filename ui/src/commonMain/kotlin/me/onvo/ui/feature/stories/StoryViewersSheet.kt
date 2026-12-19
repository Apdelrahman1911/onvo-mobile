package me.onvo.ui.feature.stories

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.domain.common.PageCursor
import me.onvo.domain.feature.stories.StoryViewer
import me.onvo.domain.repository.StoriesRepository
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

/**
 * Viewers list for the signed-in user's own story — RN parity (`UserStoryFooter` → `MenuViews`):
 * a bottom sheet with a header ("👁 N Views" + delete) and a paginated list of viewers
 * (avatar + fullname + a heart if they liked + relative time). Anonymous viewers are shown but not
 * tappable. Self-contained (injects [StoriesRepository]) like [me.onvo.ui.feature.home.PostInteractionsSheet].
 *
 * @param viewCount the feed's `self.views_count` — shown until the live total loads.
 * @param onCountResolved reports the authoritative live total (`getViews` `count`) back to the caller,
 *   so the story footer can catch up to the same number the sheet shows (no more "0 vs 1" mismatch).
 * @param onDelete fires the story delete (the viewer closes via the StoryDeleted effect).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewersSheet(
    storyId: String,
    viewCount: Int,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onCountResolved: (Int) -> Unit = {},
    storiesRepository: StoriesRepository = koinInject(),
) {
    val sheetState = rememberModalBottomSheetState()
    val icons = LocalStoryIcons.current

    var viewers by remember { mutableStateOf<List<StoryViewer>>(emptyList()) }
    // The header shows the LIVE total (RN MenuViews uses `response.count`, NOT the story's
    // views_count); seed with the passed value so it isn't empty before the first page lands.
    var totalCount by remember { mutableStateOf(viewCount) }
    var cursor by remember { mutableStateOf<PageCursor>(PageCursor.FirstPage) }
    var hasMore by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        loading = true
        loadError = false
        storiesRepository
            .fetchStoryViews(storyId, PageCursor.FirstPage)
            .onSuccess { page ->
                viewers = page.viewers
                totalCount = page.totalCount
                onCountResolved(page.totalCount)
                cursor = page.nextCursor ?: PageCursor.FirstPage
                hasMore = page.hasMore
            }.onFailure { loadError = true }
        loading = false
        loadedOnce = true
    }
    val nearTail by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(nearTail, hasMore, loading) {
        if (nearTail && hasMore && !loading && loadedOnce) {
            loading = true
            storiesRepository.fetchStoryViews(storyId, cursor).onSuccess { page ->
                // Append (do NOT dedupe by id — anonymous viewers share id "0" and must all show).
                val grew = page.viewers.isNotEmpty()
                viewers = viewers + page.viewers
                if (page.totalCount > 0) totalCount = page.totalCount
                cursor = page.nextCursor ?: cursor
                hasMore = page.hasMore && grew
            }
            loading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // RN parity (`contexts/BottomSheet.js`): bottom sheets use colors.background (#000).
        containerColor = OnvoTheme.colors.background,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            // Header — RN `MenuViews` header: "👁 N Views" on the left, delete on the right.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 15.dp)
                    .height(55.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icons != null) {
                    Image(
                        painter = painterResource(icons.views),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(OnvoTheme.colors.onSurface),
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Text("👁", color = OnvoTheme.colors.onSurface, fontSize = 20.sp)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    "$totalCount Views",
                    color = OnvoTheme.colors.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(35.dp)
                        .clickable(onClickLabel = "Delete story", role = Role.Button) { confirmDelete = true },
                    contentAlignment = Alignment.Center,
                ) {
                    if (icons != null) {
                        Image(
                            painter = painterResource(icons.delete),
                            contentDescription = "Delete story",
                            colorFilter = ColorFilter.tint(OnvoTheme.colors.onSurface),
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Text("🗑", color = OnvoTheme.colors.onSurface, fontSize = 20.sp)
                    }
                }
            }
            HorizontalDivider(color = OnvoTheme.colors.border)

            LazyColumn(
                state = listState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 480.dp)
                        .padding(horizontal = 15.dp),
            ) {
                // RN keys by index (anonymous viewers share id "0", so id is not unique).
                itemsIndexed(viewers, key = { index, _ -> index }) { _, viewer ->
                    ViewerRow(
                        viewer = viewer,
                        icons = icons,
                        onClick = { if (!viewer.isAnonymous) onOpenProfile(viewer.id) },
                    )
                }
                if (loading) {
                    item(key = "__viewers_loader__") {
                        Box(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = OnvoTheme.colors.onSurface)
                        }
                    }
                } else if (viewers.isEmpty() && loadedOnce) {
                    item(key = "__viewers_empty__") {
                        Box(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.xxl), contentAlignment = Alignment.Center) {
                            Text(
                                if (loadError) "Couldn't load — try again" else "No viewers yet",
                                color = OnvoTheme.colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        // RN `deleteStory` Alert("Are you sure?", "Your story will be permanently deleted").
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = OnvoTheme.colors.surface,
            title = { Text("Delete story?", color = OnvoTheme.colors.onSurface) },
            text = { Text("Your story will be permanently deleted.", color = OnvoTheme.colors.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete", color = OnvoTheme.colors.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel", color = OnvoTheme.colors.onSurfaceVariant)
                }
            },
        )
    }
}

@Composable
private fun ViewerRow(
    viewer: StoryViewer,
    icons: StoryIcons?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !viewer.isAnonymous, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(OnvoTheme.colors.surfaceVariant),
        ) {
            AsyncImage(
                model = viewer.avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
        }
        Spacer(Modifier.width(15.dp))
        Text(
            viewer.fullname.ifBlank { "User" },
            color = OnvoTheme.colors.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (viewer.isLiked) {
            // RN MenuViews tints the liked heart pink-red (#E0245E ≈ colors.error).
            if (icons != null) {
                Image(
                    painter = painterResource(icons.likeFilled),
                    contentDescription = "Liked",
                    colorFilter = ColorFilter.tint(OnvoTheme.colors.error),
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text("♥", color = OnvoTheme.colors.error, fontSize = 16.sp)
            }
            Spacer(Modifier.width(10.dp))
        }
        viewer.time?.takeIf { it.isNotBlank() }?.let { time ->
            Text(time, color = OnvoTheme.colors.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}
