package me.onvo.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import coil3.compose.AsyncImage
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import me.onvo.domain.repository.UserRepository
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.ui.common.onvoText
import me.onvo.platform.system.Clipboard
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.domain.feature.feed.Post
import me.onvo.platform.system.ShareSheet
import me.onvo.presentation.feature.generic.StoriesViewModel
import me.onvo.presentation.feature.generic.StoriesContract
import me.onvo.presentation.feature.home.HomeContract
import me.onvo.presentation.feature.home.HomeViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.PostSkeletonRow
import me.onvo.ui.common.Refreshable
import me.onvo.ui.common.SponsoredRow
import me.onvo.ui.common.resolve
import me.onvo.ui.navigation.LocalHomeTabReselect
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.threadUrl
import me.onvo.ui.theme.contentCard
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeRoot(
    onPostClicked: (String) -> Unit,
    onAuthorClicked: (String) -> Unit,
    onComposeClicked: () -> Unit,
    onAddStoryClicked: () -> Unit,
    onStoryClicked: (String) -> Unit,
    onReportClicked: (String) -> Unit = {},
    onQuotePost: (String) -> Unit = {},
    onPhotoClicked: () -> Unit = onComposeClicked,
    onDrawingClicked: () -> Unit = onComposeClicked,
    onOpenDrawer: () -> Unit,
    onOpenPremium: () -> Unit,
    avatarUrl: String?,
    viewModel: HomeViewModel = koinViewModel(),
    storiesViewModel: StoriesViewModel = koinViewModel(),
    shareSheet: ShareSheet = koinInject(),
    clipboard: Clipboard = koinInject(),
    userRepository: UserRepository = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val me by userRepository.currentUser.collectAsStateWithLifecycle(initialValue = null)
    val storiesState by storiesViewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is HomeContract.Effect.NavigateToPostDetails -> onPostClicked(effect.postId)
            is HomeContract.Effect.NavigateToProfile -> onAuthorClicked(effect.userId)
            HomeContract.Effect.NavigateToCompose -> onComposeClicked()
            is HomeContract.Effect.ShowShareSheet -> {
                // RN's PostFooter share opens the OS share sheet with the post link. We invoke
                // the platform [ShareSheet] (Android Intent / iOS UIActivityViewController /
                // Desktop clipboard) with the canonical post URL.
                scope.launch { shareSheet.shareUrl(threadUrl(effect.postId)) }
            }
            is HomeContract.Effect.ShowError -> {
                val text = effect.message.resolve()
                scope.launch { snackbarHostState.showSnackbar(text) }
            }
        }
    }

    HomeScreen(
        state = state,
        storiesState = storiesState,
        onIntent = viewModel::onIntent,
        onAddStoryClicked = onAddStoryClicked,
        onStoryClicked = onStoryClicked,
        onStoriesLoadMore = { storiesViewModel.onIntent(StoriesContract.Intent.LoadMore) },
        onReportClicked = onReportClicked,
        snackbarHostState = snackbarHostState,
        onOpenDrawer = onOpenDrawer,
        onOpenPremium = onOpenPremium,
        avatarUrl = avatarUrl,
        currentUserId = me?.user?.id,
        onQuotePost = onQuotePost,
        onPhotoClicked = onPhotoClicked,
        onDrawingClicked = onDrawingClicked,
        onCopyLink = { id -> clipboard.copy(threadUrl(state.posts.firstOrNull { it.id == id }?.threadId ?: id)) },
    )
}

@Composable
private fun HomeScreen(
    state: HomeContract.State,
    storiesState: StoriesContract.State,
    onIntent: (HomeContract.Intent) -> Unit,
    onAddStoryClicked: () -> Unit,
    onStoryClicked: (String) -> Unit,
    onStoriesLoadMore: () -> Unit,
    onReportClicked: (String) -> Unit,
    snackbarHostState: SnackbarHostState,
    onOpenDrawer: () -> Unit,
    onOpenPremium: () -> Unit,
    avatarUrl: String?,
    currentUserId: String?,
    onQuotePost: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onPhotoClicked: () -> Unit,
    onDrawingClicked: () -> Unit,
) {
    // Repost-tap menu + "View interactions" sheet state (RN `RepostMenu.jsx` / `PostsInteraction.jsx`).
    var repostMenuPost by remember { mutableStateOf<Post?>(null) }
    var interactionsPost by remember { mutableStateOf<Post?>(null) }
    var interactionsStartReposts by remember { mutableStateOf(false) }
    val lazyListState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val postsById = remember(state.posts) { state.posts.associateBy { it.id } }
    val currentPostsById by rememberUpdatedState(postsById)
    val currentViewerId by rememberUpdatedState(currentUserId)
    val currentOnIntent by rememberUpdatedState(onIntent)
    val currentMenuOpen by rememberUpdatedState(repostMenuPost != null || interactionsPost != null)
    // Observe current eligibility without restarting the 1s qualification / 15s polling
    // lifecycle when a post's counts change. Account changes still reset qualification.
    // Scroll work is proportional to visible rows.
    LaunchedEffect(lifecycle, lazyListState, currentUserId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                snapshotFlow {
                    val info = lazyListState.layoutInfo
                    if (currentMenuOpen) emptySet<String>()
                    else info.visibleItemsInfo.mapNotNull { item ->
                        val id = item.key as? String ?: return@mapNotNull null
                        val post = currentPostsById[id]
                        val visible = (minOf(item.offset + item.size, info.viewportEndOffset) - maxOf(item.offset, info.viewportStartOffset)).coerceAtLeast(0)
                        if (post != null && post.authorId != currentViewerId && post.isRoot && post.visibility == PostVisibility.Public && visible >= minOf(item.size, info.viewportEndOffset - info.viewportStartOffset) / 2) id else null
                    }.toSet()
                }.collect { currentOnIntent(HomeContract.Intent.VisiblePosts(it)) }
            } finally { currentOnIntent(HomeContract.Intent.VisiblePosts(emptySet())) }
        }
    }


    // RN parity (`components/global/menuBar.jsx:85-93`): re-tapping the
    // already-selected Home tab scrolls the feed FlatList to the top via
    // `sharedRefs.homeFlatListRef?.current?.scrollToOffset({ offset: 0,
    // animated: true })`. The KMP equivalent: SignedInShell publishes a
    // tick counter through `LocalHomeTabReselect`; every emission triggers
    // an animated scroll to item 0. The flow is nullable so previews and
    // standalone usage (without the nav shell) work unchanged.
    val reselectFlow = LocalHomeTabReselect.current
    if (reselectFlow != null) {
        LaunchedEffect(reselectFlow) {
            reselectFlow.collect {
                lazyListState.animateScrollToItem(0)
            }
        }
    }

    val headerHeight = homeHeaderHeight()
    var headerVisible by remember { mutableStateOf(true) }
    LaunchedEffect(lazyListState) {
        val tracker = HomeHeaderScrollTracker()
        snapshotFlow {
            lazyListState.firstVisibleItemIndex to lazyListState.firstVisibleItemScrollOffset
        }.collect { (idx, off) ->
            tracker.update(idx, off)?.let { headerVisible = it }
        }
    }
    val headerTranslateDp by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (headerVisible) 0.dp else -headerHeight,
        animationSpec =
            androidx.compose.animation.core
                .tween(durationMillis = 200),
        label = "headerTranslate",
    )

    // Infinite-scroll trigger: when the last visible item is within 3 of the tail, request more.
    val nearTail by remember {
        derivedStateOf {
            val info = lazyListState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 3
        }
    }
    // Include isLoadingMore in the keys + guard (matches Discovery/Messages and the VM's own
    // latch): re-evaluates when a page finishes so pagination continues if one page didn't fill
    // the viewport, while the VM's isLoadingMore guard still drops any duplicate LoadMore.
    LaunchedEffect(nearTail, state.hasMore, state.isLoading, state.isRefreshing, state.isLoadingMore) {
        if (nearTail && state.hasMore && !state.isLoading && !state.isRefreshing && !state.isLoadingMore && state.error == null) {
            onIntent(HomeContract.Intent.LoadMore)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(OnvoTheme.colors.background),
    ) {
        Refreshable(
            isRefreshing = state.isRefreshing,
            onRefresh = { onIntent(HomeContract.Intent.Refresh) },
            state = pullState,
            // Reveal the logo beneath the fixed header; Stories and posts move together.
            indicatorTopPadding = headerHeight,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading && state.posts.isEmpty() -> {
                    // Top padding clears the floating header (one source: [headerHeight]).
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = headerHeight),
                    ) {
                        items(6, contentType = { "post_skeleton" }) { PostSkeletonRow() }
                    }
                }
                // Distinct error state with retry (compose-ui-ux): only when there's nothing to
                // show. If a refresh fails while posts already exist, the list stays visible
                // (handled by the else branch) — we never wipe content on a failed request.
                state.error != null && state.posts.isEmpty() -> {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = headerHeight)) {
                        item(key = "__feed_error__") {
                            Box(Modifier.fillParentMaxSize()) {
                                FeedError(onRetry = { onIntent(HomeContract.Intent.Refresh) })
                            }
                        }
                    }
                }
                else -> {
                    // Top padding = the floating header height ([headerHeight]), so the stories
                    // strip + first post sit just BELOW the header instead of behind it, with no empty
                    // band (RN parity: the feed's top inset ≈ the header chrome height).
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = headerHeight),
                    ) {
                        // Always reserve the stories-strip slot. StoriesStrip always renders at least
                        // the "Add story" tile, so its height is stable even before followed stories
                        // load; gating it on `!isLoading` made the strip pop in once stories resolved
                        // (they load on a separate flow from the posts), shoving the feed down and
                        // briefly re-introducing an empty band under the header.
                        item(key = "__stories_strip__", contentType = "stories") {
                            StoriesStrip(
                                groups = storiesState.feed.followedStories,
                                ownStory = storiesState.feed.ownStories.firstOrNull(),
                                onAddStoryClicked = onAddStoryClicked,
                                onStoryClicked = onStoryClicked,
                                hasMore = storiesState.hasMore,
                                isLoadingMore = storiesState.isLoadingMore,
                                onLoadMore = onStoriesLoadMore,
                            )
                        }
                        item(key = "__composer__", contentType = "composer") {
                            Row(Modifier.fillMaxWidth().contentCard().clickable { onIntent(HomeContract.Intent.ComposeClicked) }.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(avatarUrl, contentDescription = null, modifier = Modifier.size(PostAvatarSize).clip(CircleShape).background(OnvoTheme.colors.surfaceVariant))
                                Spacer(Modifier.width(12.dp))
                                Text(onvoText("Share something with onvo…", "شارك شيئًا مع onvo…"), modifier = Modifier.weight(1f), style = OnvoTheme.typography.bodyMedium, color = OnvoTheme.colors.onSurfaceVariant)
                                IconButton(onClick = onPhotoClicked) { Icon(Icons.Filled.AddPhotoAlternate, onvoText("Add photo", "إضافة صورة"), tint = OnvoTheme.colors.onSurfaceVariant) }
                                IconButton(onClick = onDrawingClicked) { Icon(Icons.Filled.Brush, onvoText("Draw", "رسم"), tint = OnvoTheme.colors.onSurfaceVariant) }
                            }
                        }
                        if (state.isTrending) item(key = "__suggested__", contentType = "feed_context") {
                            Text(onvoText("Trending on onvo", "الرائج على onvo"), style = OnvoTheme.typography.labelLarge, color = OnvoTheme.colors.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                        }
                        if (state.posts.isEmpty()) item(key = "__empty__", contentType = "empty") { EmptyFeed() }
                        state.posts.forEachIndexed { idx, post ->
                            item(key = post.id, contentType = "post") {
                                // Renders the post AND its inline replies (RN ThreadItem) with the
                                // thread connector — text/image/music/movie/drawing all handled.
                                PostThreadColumn(
                                    post = post,
                                    onPostClick = { onIntent(HomeContract.Intent.PostClicked(it)) },
                                    onAuthorClick = { onIntent(HomeContract.Intent.AuthorClicked(it)) },
                                    onLike = { onIntent(HomeContract.Intent.LikeToggled(it)) },
                                    onBookmark = { onIntent(HomeContract.Intent.BookmarkToggled(it)) },
                                    onReply = { onIntent(HomeContract.Intent.PostClicked(it)) },
                                    onShare = { onIntent(HomeContract.Intent.ShareClicked(it)) },
                                    onRepostClick = { repostMenuPost = it },
                                    onReposterClick = { onIntent(HomeContract.Intent.AuthorClicked(it)) },
                                    onReport = onReportClicked,
                                    onCopyLink = onCopyLink,
                                    onQuotePost = onQuotePost,
                                )
                                // RN `ThreadItem` 1px threadBorder between consecutive posts.
                            }
                            // Inject a sponsored slot every 5 posts — RN home/HomeScreen.jsx pattern.
                            if ((idx + 1) % 5 == 0 && idx != state.posts.lastIndex) {
                                item(key = "ad-after-${post.id}", contentType = "sponsored") { SponsoredRow() }
                            }
                        }
                        if (state.error != null) item(key = "__retry__", contentType = "retry") { TextButton(onClick = { onIntent(HomeContract.Intent.LoadMore) }) { Text(onvoText("Retry", "إعادة المحاولة")) } }
                        if (state.isLoadingMore) {
                            item(key = "__append_loader__", contentType = "post_skeleton") { PostSkeletonRow() }
                        }
                    }
                }
            }
        }

        // RN parity (`screens/tabs/HomeScreen.jsx:80`): home screen has no FAB.

        // RN parity (`screens/tabs/HomeScreen.jsx:31-58` + `Header.jsx:28-46`):
        // top header chrome (avatar + LogoWord + premium-king button) is
        // [headerHeight] tall and translates `-[headerHeight]..0` on scroll.
        HomeHeader(
            avatarUrl = avatarUrl,
            onAvatarClick = onOpenDrawer,
            onPremiumClick = onOpenPremium,
            modifier =
                Modifier
                    .graphicsLayer { translationY = with(density) { headerTranslateDp.toPx() } },
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Repost-tap menu (RN `RepostMenu.jsx`).
        repostMenuPost?.let { p ->
            RepostMenuSheet(
                isReposted = p.viewerActions.reposted,
                onRepostToggle = { onIntent(HomeContract.Intent.RepostToggled(p.id)) },
                onViewInteractions = {
                    interactionsStartReposts = true
                    interactionsPost = p
                },
                onReport = { onReportClicked(p.id) },
                onDismiss = { repostMenuPost = null },
                onQuote = if (p.visibility == PostVisibility.Public) ({ onQuotePost(p.id) }) else null,
                canRepost = p.visibility == PostVisibility.Public,
            )
        }
        // "View interactions" Likes/Reposts sheet (RN `PostsInteraction.jsx`).
        interactionsPost?.let { p ->
            PostInteractionsSheet(
                postId = p.id,
                startOnReposts = interactionsStartReposts,
                onUserClick = { onIntent(HomeContract.Intent.AuthorClicked(it)) },
                onDismiss = { interactionsPost = null },
            )
        }
    }
}

@Composable
private fun EmptyFeed() {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(OnvoTheme.spacing.xxl),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(onvoText("Nothing new yet", "لا توجد منشورات جديدة الآن"), style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
        Spacer(Modifier.height(OnvoTheme.spacing.sm))
        Text(
            onvoText("New posts and answers will appear here.", "ستظهر هنا المنشورات والإجابات الجديدة."),
            style = OnvoTheme.typography.bodyMedium,
            color = OnvoTheme.colors.onSurfaceVariant,
        )
    }
}

/**
 * Distinct from [EmptyFeed]: shown when the feed failed to load and there's no cached content.
 * Reuses the frozen token styles so it reads like the empty state, plus a Retry that re-dispatches
 * the refresh intent. compose-ui-ux: error states must be distinguishable from empty + recoverable.
 */
@Composable
private fun FeedError(onRetry: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(OnvoTheme.spacing.xxl),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(onvoText("Couldn't load your feed", "تعذّر تحميل التايم لاين"), style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
        Spacer(Modifier.height(OnvoTheme.spacing.sm))
        Text(
            onvoText("Check your connection and try again.", "راجع الاتصال بالإنترنت وحاول تاني."),
            style = OnvoTheme.typography.bodyMedium,
            color = OnvoTheme.colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(OnvoTheme.spacing.md))
        TextButton(onClick = onRetry) {
            Text(onvoText("Retry", "إعادة المحاولة"), color = OnvoTheme.colors.accent, style = OnvoTheme.typography.button)
        }
    }
}

// The single-post + inline-replies feed row now lives in the shared [PostThreadColumn]
// (ui/feature/home/PostThreadColumn.kt), used by Home, Discovery, and Profile.
