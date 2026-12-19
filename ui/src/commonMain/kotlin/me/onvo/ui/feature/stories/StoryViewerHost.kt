package me.onvo.ui.feature.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.presentation.feature.generic.StoriesContract
import me.onvo.presentation.feature.generic.StoriesViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.theme.PlatformThemeAppearance
import org.koin.compose.viewmodel.koinViewModel

/**
 * Multi-author HorizontalPager over the loaded story groups, opening at the page
 * for [authorId]. RN parity: `modals/Stories.jsx` swipes between authors.
 *
 * Self-story branch (RN's `MyStory` route — `StoriesButtons.jsx:103`): when the
 * routed [authorId] matches `state.currentUserId`, the viewer footer swaps to the
 * `UserStoryFooter` (views count + delete) instead of like + reply composer.
 */
@Composable
fun StoryViewerHost(
    authorId: String,
    startIndex: Int,
    onClose: () -> Unit,
    onReport: (String) -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    viewModel: StoriesViewModel = koinViewModel(),
) {
    PlatformThemeAppearance(dark = true)
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        if (state.feed.followedStories.isEmpty() && state.feed.ownStories.isEmpty()) {
            viewModel.onIntent(StoriesContract.Intent.Refresh)
        }
    }

    // Auto-dismiss the viewer when a self-story delete succeeds (RN's
    // `MenuViews#deleteCallback` calls `closePage()` after the API resolves).
    ObserveAsEvents(viewModel.effect) { effect ->
        if (effect is StoriesContract.Effect.StoryDeleted) onClose()
    }

    // The viewer's OWN story group, synthesized from feed.ownStories (a flat List<Story>). This group
    // is the viewer's self BY CONSTRUCTION — see the [isSelf] note in the pager below.
    val ownGroup =
        remember(state.feed.ownStories) {
            val own = state.feed.ownStories
            own.firstOrNull()?.let { first ->
                me.onvo.domain.feature.stories.StoryGroup(
                    authorId = first.authorId,
                    authorUsername = first.authorUsername,
                    authorFullname = first.authorFullname,
                    authorAvatarUrl = first.authorAvatarUrl,
                    stories = own,
                    hasUnviewed = own.any { !it.viewerHasViewed },
                )
            }
        }
    // Page over the viewer's OWN stories FIRST, then followed authors — so opening your own story
    // resolves correctly and the self footer (views + delete) becomes reachable, instead of falling
    // back to page 0.
    val groups =
        remember(ownGroup, state.feed.followedStories) {
            listOfNotNull(ownGroup) + state.feed.followedStories
        }
    val initialPage =
        remember(authorId, groups) {
            groups.indexOfFirst { it.authorId == authorId }.coerceAtLeast(0)
        }

    when {
        state.isLoading && groups.isEmpty() ->
            Box(
                Modifier.fillMaxSize().background(Color.Black),
                Alignment.Center,
            ) { CircularProgressIndicator(color = Color.White) }

        groups.isEmpty() ->
            Box(
                Modifier.fillMaxSize().background(Color.Black),
                Alignment.Center,
            ) { Text("No stories from this author.", color = Color.White) }

        else -> {
            val pagerState = rememberPagerState(initialPage = initialPage) { groups.size }
            val scope = rememberCoroutineScope()
            // RN parity (in-viewer load-more): swiping toward the last author group fetches more
            // groups so the viewer is paginated like the home strip. Gate on hasMore + !isLoadingMore.
            LaunchedEffect(pagerState, groups.size, state.hasMore, state.isLoadingMore) {
                androidx.compose.runtime.snapshotFlow { pagerState.currentPage }.collect { page ->
                    if (state.hasMore && !state.isLoadingMore && page >= groups.size - 3) {
                        viewModel.onIntent(StoriesContract.Intent.LoadMore)
                    }
                }
            }
            // When the user swipes to a new author page, reset the within-author start index to 0
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val group = groups[page]
                val pageStartIndex = if (page == initialPage) startIndex else 0
                // RN parity (`StoriesButtons.jsx:103` — MyStory vs Stories route split): the
                // synthesized own group is ALWAYS the viewer's self, so it gets the views + delete
                // footer. Do NOT rely solely on authorId == currentUserId: the backend `self` story
                // (and the upload response) can carry an empty user block (authorId "0"/blank), which
                // would otherwise fall through to the other-user like + reply footer on your OWN story.
                val isSelf =
                    (ownGroup != null && group == ownGroup) ||
                        (state.currentUserId != null && group.authorId == state.currentUserId)
                StoryViewerRoot(
                    group = group,
                    startIndex = pageStartIndex,
                    isSelf = isSelf,
                    onClose = onClose,
                    // Auto-advance: when this author's last story finishes, move to the NEXT author's
                    // page; close only at the final author (RN/Instagram-style). currentPage is read
                    // live so it reflects the page that actually finished.
                    onFinished = {
                        val cp = pagerState.currentPage
                        if (cp < groups.size - 1) {
                            scope.launch { pagerState.animateScrollToPage(cp + 1) }
                        } else {
                            onClose()
                        }
                    },
                    // Only the visible page's ticker runs, so off-screen pages can't auto-advance.
                    isActive = page == pagerState.currentPage,
                    onLikeToggle = { storyId, nowLiked ->
                        viewModel.onIntent(StoriesContract.Intent.StoryLiked(storyId, nowLiked))
                    },
                    onViewed = { storyId ->
                        viewModel.onIntent(StoriesContract.Intent.StoryViewed(storyId))
                    },
                    onReport = onReport,
                    onOpenProfile = onOpenProfile,
                    onDelete = { storyId ->
                        viewModel.onIntent(StoriesContract.Intent.StoryDeleted(storyId))
                    },
                )
            }
        }
    }
}
