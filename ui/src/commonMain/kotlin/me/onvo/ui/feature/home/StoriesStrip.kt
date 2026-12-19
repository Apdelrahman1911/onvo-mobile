package me.onvo.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import me.onvo.domain.feature.stories.Story
import me.onvo.domain.feature.stories.StoryGroup
import me.onvo.ui.theme.OnvoTheme

/**
 * Horizontal stories carousel that lives at the TOP of the home feed.
 *
 * RN parity: `components/stories/StoriesButtons.jsx`
 *  - outer ring 55dp circle with 2dp border (purple = unviewed, gray = viewed)
 *  - inner avatar 47.5dp circle
 *  - leading "Add story" item: 55dp dashed circle + center plus glyph + label
 *  - per-item label below the circle, 12sp, 1 line ellipsis
 *  - carousel horizontal padding 15dp
 */
@Composable
fun StoriesStrip(
    groups: ImmutableList<StoryGroup>,
    onAddStoryClicked: () -> Unit,
    onStoryClicked: (authorId: String) -> Unit,
    modifier: Modifier = Modifier,
    // RN parity (`StoriesButtons.jsx#AddButton self`): the viewer's own active story, if any. When
    // present it REPLACES the leading "+ Add story" tile with the user's own ring (this app allows
    // one active story per user — the backend `self` is a single object).
    ownStory: Story? = null,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    // RN parity (`StoriesButtons.jsx` onEndReachedThreshold 0.3): trigger near the tail, not exactly
    // at the last ring. The +1 accounts for the leading "Add story" item.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 1 && last >= total - 3
        }
    }
    LaunchedEffect(nearEnd, hasMore, isLoadingMore) {
        if (nearEnd && hasMore && !isLoadingMore) onLoadMore()
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        // RN parity (`StoriesButtons.jsx`): regular story tiles carry NO inter-item margin — the gap
        // comes only from each 68dp tile centring its 55dp ring (→13dp between rings). Hence no
        // Arrangement.spacedBy here; the add tile supplies its own 8dp trailing margin instead.
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp),
    ) {
        item(key = "__add_story__") {
            if (ownStory != null) {
                // RN parity (`StoriesButtons.jsx#AddButton`): once you have an active story the dashed
                // "+ Add story" tile is REPLACED by your own story ring. Tapping it opens your story
                // (RN's `MyStory` route) — [StoryViewerHost] synthesizes the self group from
                // feed.ownStories, so onStoryClicked(authorId) resolves to it; the self viewer's
                // delete clears the story and the add tile returns.
                StoryRingItem(
                    group =
                        StoryGroup(
                            authorId = ownStory.authorId,
                            authorUsername = "Your story",
                            authorAvatarUrl = ownStory.authorAvatarUrl,
                            stories = persistentListOf(ownStory),
                            hasUnviewed = !ownStory.viewerHasViewed,
                        ),
                    onClick = { onStoryClicked(ownStory.authorId) },
                )
            } else {
                AddStoryItem(onClick = onAddStoryClicked)
            }
        }
        items(groups, key = { it.authorId }) { group ->
            StoryRingItem(
                group = group,
                onClick = { onStoryClicked(group.authorId) },
            )
        }
        if (isLoadingMore) {
            item(key = "__stories_append_loader__") {
                Box(Modifier.size(55.dp), contentAlignment = Alignment.Center) {
                    // RN parity: loaders use mainColor (white), not the brand purple.
                    CircularProgressIndicator(color = OnvoTheme.colors.onSurface, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun AddStoryItem(onClick: () -> Unit) {
    // RN parity (`StoriesButtons.jsx`): add-story dashed ring is white @50%; the label is the
    // muted secondary grey (mainSecound) while the "+" glyph stays full white.
    val ringColor = OnvoTheme.colors.onSurface.copy(alpha = 0.5f)
    val onSurface = OnvoTheme.colors.onSurface
    Column(
        modifier =
            Modifier
                // RN parity: the add-story tile is 55dp wide with an 8dp trailing margin
                // (`StoriesButtons.jsx` AddButton `{ width: 55, marginRight: 8 }`), unlike the 68dp
                // story tiles — this reproduces RN's tighter left edge and add→first-story gap.
                .padding(end = 8.dp)
                .width(55.dp)
                .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier =
                Modifier
                    .size(55.dp)
                    .drawBehind {
                        drawCircle(
                            color = ringColor,
                            radius = size.minDimension / 2f,
                            style =
                                Stroke(
                                    width = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 4f)),
                                ),
                        )
                    },
            contentAlignment = Alignment.Center,
        ) {
            // RN parity (`StoriesButtons.jsx` `addIcon`): the plus is a 28dp *image* geometrically
            // centred in the 55dp ring. A centred Text("+") sits visually low because its line box
            // carries ascent/descent + font padding; a vector Icon centres by true geometry.
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = onSurface,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Add story",
            fontSize = 12.sp,
            color = OnvoTheme.colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StoryRingItem(
    group: StoryGroup,
    onClick: () -> Unit,
) {
    // RN parity (`StoriesButtons.jsx`): unseen ring = brand purple `colors.main` (#9C96FF);
    // seen ring = `colors.openedStory` (#555). Use the dedicated tokens, not the generic accent.
    val ringColor = if (group.hasUnviewed) OnvoTheme.colors.storyRing else OnvoTheme.colors.openedStory
    Column(
        modifier =
            Modifier
                .width(68.dp)
                .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(55.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Ring (55dp) drawn via 2dp circular border.
            Box(
                modifier =
                    Modifier
                        .size(55.dp)
                        .drawBehind {
                            drawCircle(
                                color = ringColor,
                                radius = size.minDimension / 2f,
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        },
            )
            // Avatar (47.5dp) clipped to circle inside the ring.
            Box(
                modifier =
                    Modifier
                        .size(47.5.dp)
                        .clip(CircleShape)
                        .background(OnvoTheme.colors.surfaceVariant),
            ) {
                AsyncImage(
                    model = group.authorAvatarUrl,
                    contentDescription = group.authorUsername,
                    modifier = Modifier.size(47.5.dp).clip(CircleShape),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            group.authorUsername,
            fontSize = 12.sp,
            // RN parity (`StoriesButtons.jsx`): story author label is mainSecound (#7E7E8A), not white.
            color = OnvoTheme.colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        )
    }
}
