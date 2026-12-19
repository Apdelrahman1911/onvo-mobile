package me.onvo.ui.feature.misc

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import me.onvo.ui.common.ApiFeatures
import me.onvo.domain.feature.feed.Post
import me.onvo.ui.feature.home.PostReplyExpansion
import me.onvo.domain.repository.BlockingRepository
import me.onvo.domain.repository.FeedRepository
import me.onvo.domain.repository.UserRepository
import me.onvo.platform.system.Clipboard
import me.onvo.platform.system.ImagePicker
import me.onvo.platform.system.ShareSheet
import me.onvo.presentation.feature.misc.BookmarksContract
import me.onvo.presentation.feature.misc.BookmarksViewModel
import me.onvo.presentation.feature.misc.FollowersContract
import me.onvo.presentation.feature.misc.FollowersViewModel
import me.onvo.presentation.feature.misc.MusicPlayerContract
import me.onvo.presentation.feature.misc.MusicPlayerViewModel
import me.onvo.presentation.feature.misc.PostDetailsContract
import me.onvo.presentation.feature.misc.PostDetailsViewModel
import me.onvo.presentation.feature.misc.QrIdentityContract
import me.onvo.presentation.feature.misc.QrIdentityViewModel
import me.onvo.presentation.feature.misc.SendBoxContract
import me.onvo.presentation.feature.misc.SendBoxViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.PagesHeader
import me.onvo.ui.common.UserRow
import me.onvo.ui.feature.home.FlaggedContentGate
import me.onvo.ui.feature.home.MorePostActionsSheet
import me.onvo.ui.feature.home.PostContentRender
import me.onvo.ui.feature.home.PostFooter
import me.onvo.ui.feature.home.PostHeader
import me.onvo.ui.feature.home.PostInteractionsSheet
import me.onvo.ui.feature.home.RepostMenuSheet
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.threadUrl
import me.onvo.ui.common.onvoText
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.ui.feature.home.PostAudienceSheet
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.filled.AddPhotoAlternate
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

// ─── Post details ────────────────────────────────────────────────────────────

@Composable
fun PostDetailsRoot(
    postId: String?,
    onReplyClicked: (String, String?) -> Unit,
    onBack: () -> Unit = {},
    onAuthorClicked: (String) -> Unit = {},
    onReportClicked: (String) -> Unit = {},
    // RN parity (`PostItem.jsx` `openPostDetails`): tapping a parent or reply opens ITS thread.
    onPostClicked: (String) -> Unit = {},
    currentUserAvatarUrl: String? = null,
    threadId: String? = null,
    onQuotePost: (String) -> Unit = {},
    viewModel: PostDetailsViewModel = koinViewModel(),
    shareSheet: ShareSheet = koinInject(),
    clipboard: Clipboard = koinInject(),
    blocking: BlockingRepository = koinInject(),
    appScope: me.onvo.core.dispatcher.AppCoroutineScope = koinInject(),
) {
    LaunchedEffect(postId, threadId) { viewModel.onIntent(PostDetailsContract.Intent.Load(postId, threadId)) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is PostDetailsContract.Effect.NavigateToReply -> onReplyClicked(effect.postId, effect.threadId)
            is PostDetailsContract.Effect.ShowShareSheet ->
                scope.launch { shareSheet.shareUrl(threadUrl(effect.postId)) }
        }
    }
    var showRootMenu by remember { mutableStateOf(false) }
    var audiencePost by remember { mutableStateOf<Post?>(null) }
    val users = koinInject<UserRepository>()
    val me by users.currentUser.collectAsStateWithLifecycle(initialValue = null)
    // Repost-tap menu + interactions sheet — wired exactly like HomeRoot so the Thread-screen
    // repost opens the RepostMenuSheet bottom sheet (RN `RepostMenu.jsx`) instead of toggling.
    var repostMenuPost by remember { mutableStateOf<Post?>(null) }
    var interactionsPost by remember { mutableStateOf<Post?>(null) }
    var interactionsStartReposts by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background).navigationBarsPadding().imePadding()) {
        // RN parity (`PostDetailScreen.jsx:56`): PagesHeader title "Thread" with a
        // back chevron and an overflow kebab opening the post actions sheet.
        PagesHeader(
            title = onvoText("Thread", "المحادثة"),
            onBack = onBack,
            actions = {
                if (state.thread != null) {
                    IconButton(onClick = { showRootMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = onvoText("More", "المزيد"), tint = OnvoTheme.colors.onSurfaceVariant)
                    }
                }
            },
        )

        if (!state.isLoading && state.thread == null) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(onvoText("Couldn't load this conversation.", "تعذّر تحميل المحادثة."))
                androidx.compose.material3.TextButton(onClick = { viewModel.onIntent(PostDetailsContract.Intent.Load(postId, threadId, force = true)) }) { Text(onvoText("Retry", "إعادة المحاولة")) }
            }
        } else if (state.isLoading || state.thread == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val thread = state.thread!!
            var expandedIds by rememberSaveable(thread.root.id, stateSaver = listSaver<Set<String>, String>(
                save = { it.toList() }, restore = { it.toSet() },
            )) { mutableStateOf(emptySet<String>()) }
            val rows = remember(thread, expandedIds) { buildThreadLayout(thread, expandedIds) }
            val rowIndexes = remember(rows) { rows.mapIndexed { index, row -> row.post.id to index }.toMap() }
            val listState = rememberLazyListState()
            var scrollTarget by rememberSaveable(thread.root.id, postId) { mutableStateOf<String?>(null) }
            var revealedRoute by rememberSaveable(thread.root.id, postId) { mutableStateOf(false) }
            var handledPublication by rememberSaveable(thread.root.id) { mutableStateOf<String?>(null) }
            val focusedId = state.focusedPostId ?: thread.root.id
            val focusedPost = rows.firstOrNull { it.post.id == focusedId }?.post ?: thread.root
            // A targeted comment opens only its ancestry. Ordinary thread refreshes never open
            // branches the reader has chosen to hide, and expansion choices survive navigation.
            LaunchedEffect(thread.root.id, postId) {
                if (!revealedRoute) {
                    revealedRoute = true
                    if (postId != null) expandedIds = expandedIds + expansionPath(thread, postId)
                    scrollTarget = postId?.takeIf { id -> thread.replies.any { it.id == id } } ?: thread.root.id
                }
            }
            LaunchedEffect(state.lastPublishedReplyId) {
                val publishedId = state.lastPublishedReplyId
                if (publishedId != null && publishedId != handledPublication) {
                    handledPublication = publishedId
                    expandedIds = expandedIds + expansionPath(thread, publishedId)
                    scrollTarget = publishedId
                }
            }
            LaunchedEffect(scrollTarget, rowIndexes) {
                val target = scrollTarget
                val index = target?.let(rowIndexes::get)
                if (index != null) {
                    listState.scrollToItem(index)
                    if (scrollTarget == target) scrollTarget = null
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                items(rows, key = { it.post.id }, contentType = { if (it.isRoot) "root" else "reply" }) { row ->
                    val post = row.post
                    ThreadPostRow(
                        row = row,
                        // Stable keys preserve the reading position. Animate the complete row,
                        // including the end-of-list adjustment when the final branch closes.
                        // Explicit scroll requests here would reset Compose's item animator.
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(140),
                            placementSpec = tween(220, easing = FastOutSlowInEasing),
                            fadeOutSpec = tween(90),
                        ),
                        focused = post.id == focusedId,
                        onToggleReplies = {
                            expandedIds = if (row.isExpanded) expandedIds - post.id else expandedIds + post.id
                        },
                        showActions = !row.isContext,
                        onQuote = { onQuotePost(post.id) },
                        onPostClick = if (post.id == focusedId || row.isContext) null else ({ onPostClicked(post.id) }),
                        onParentClick = row.parent?.let { parent ->
                            { scope.launch { rowIndexes[parent.id]?.let { listState.animateScrollToItem(it) } }; Unit }
                        },
                        onAuthorClicked = onAuthorClicked,
                        onLike = { viewModel.onIntent(PostDetailsContract.Intent.LikeToggled(post.id)) },
                        onBookmark = { viewModel.onIntent(PostDetailsContract.Intent.BookmarkToggled(post.id)) },
                        onRepost = { repostMenuPost = post },
                        onReply = { viewModel.onIntent(PostDetailsContract.Intent.ReplyClicked(post.id)) },
                        onShare = { viewModel.onIntent(PostDetailsContract.Intent.ShareClicked(post.id)) },
                        onReport = { onReportClicked(post.id) },
                        onCopyLink = { clipboard.copy(post.threadUrl()) },
                    )
                }
            }
            ReplyBar(
                avatarUrl = currentUserAvatarUrl,
                target = focusedPost.takeUnless { it.isRoot },
                onClick = { viewModel.onIntent(PostDetailsContract.Intent.ReplyClicked(focusedPost.id)) },
            )
        }
    }

    if (showRootMenu) {
        state.thread?.let { thread ->
            val root = thread.replies.firstOrNull { it.id == state.focusedPostId } ?: thread.root
            MorePostActionsSheet(
                authorUsername = if (root.isAnonymous) "anon_user" else root.authorUsername,
                onDismiss = { showRootMenu = false },
                onReplyClicked = { viewModel.onIntent(PostDetailsContract.Intent.ReplyClicked(root.id)) },
                onReportClicked = { onReportClicked(root.id) },
                onCopyLinkClicked = if (root.visibility == PostVisibility.Public) ({ clipboard.copy(root.threadUrl()) }) else null,
                onAudienceClicked = if (ApiFeatures.editPostAudience && root.isRoot && root.authorId == me?.user?.id && root.visibility != PostVisibility.Followers) ({ audiencePost = root }) else null,
                // App-scoped so blocking completes even if the user pops the thread; the sheet
                // dismisses immediately so feedback parity with ProfileRoot is a follow-up (D1).
                onBlockClicked = if (root.isAnonymous || root.authorId == me?.user?.id) null else ({ appScope.scope.launch { blocking.block(root.authorId) } }),
            )
        }
    }

    // Repost-tap menu (RN `RepostMenu.jsx`) — identical wiring to HomeRoot.
    repostMenuPost?.let { p ->
        RepostMenuSheet(
            isReposted = p.viewerActions.reposted,
            onRepostToggle = { viewModel.onIntent(PostDetailsContract.Intent.RepostToggled(p.id)) },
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
    audiencePost?.let { PostAudienceSheet(it, onDismiss = { audiencePost = null }) }
    // "View interactions" Likes/Reposts sheet (RN `PostsInteraction.jsx`).
    interactionsPost?.let { p ->
        PostInteractionsSheet(
            postId = p.id,
            startOnReposts = interactionsStartReposts,
            onUserClick = onAuthorClicked,
            onDismiss = { interactionsPost = null },
        )
    }
}

/** A measured row draws only the real parent edges; sibling branches never become a chain. */
@Composable
private fun ThreadPostRow(
    row: ThreadLayoutRow,
    focused: Boolean,
    onToggleReplies: () -> Unit,
    showActions: Boolean,
    onQuote: () -> Unit,
    onAuthorClicked: (String) -> Unit,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onRepost: () -> Unit,
    onReply: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    onCopyLink: () -> Unit,
    modifier: Modifier = Modifier,
    onPostClick: (() -> Unit)? = null,
    onParentClick: (() -> Unit)? = null,
) {
    val post = row.post
    val spacing = OnvoTheme.spacing
    val branchStep = spacing.huge
    val lineColor = OnvoTheme.colors.onSurfaceVariant.copy(alpha = 0.5f)
    val rowPadding = if (row.isRoot || row.isContext) spacing.md else spacing.sm
    val avatarCenterY = rowPadding + 22.dp
    val nested = row.parent?.isRoot == false && !row.isContext && !row.isRoot
    val unavailableParent = !row.isRoot && !row.isContext && row.parent == null && post.replyToId != null
    val parentName = row.parent?.let {
        if (it.isAnonymous) onvoText("ONVO Guest", "ضيف ONVO") else "\u2066@${it.authorUsername}\u2069"
    }
    val parentContext = when {
        nested -> onvoText("Replying to $parentName", "ردًا على $parentName")
        unavailableParent -> onvoText("Replying to an unavailable comment", "ردًا على تعليق غير متاح")
        else -> null
    }
    // A context row can re-enter the viewport during an end-clamp animation.
    // Paint the row surface so its text is revealed as this row moves away,
    // rather than showing through the moving post for a frame.
    Column(modifier.fillMaxWidth().background(OnvoTheme.colors.background)) {
        Box(
            Modifier.fillMaxWidth()
                .then(if (onPostClick != null) Modifier.clickable(onClick = onPostClick) else Modifier)
                .padding(horizontal = spacing.rowH)
                .drawBehind {
                    // PostHeader anchors its 44dp avatar to the top. The 40dp branch step
                    // leaves 18dp of visible elbow before the child's circle, in either direction.
                    val direction = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                    fun x(depth: Int): Float {
                        val offset = 22.dp.toPx() + branchStep.toPx() * depth
                        return if (layoutDirection == LayoutDirection.Rtl) size.width - offset else offset
                    }
                    val center = avatarCenterY.toPx()
                    val avatarRadius = 22.dp.toPx()
                    val stroke = 1.dp.toPx()
                    val corner = 8.dp.toPx()
                    val incoming = row.branchFromDepth
                    val curved = incoming != null && incoming != row.depth
                    row.connectorAbove.forEach { depth ->
                        val end = when {
                            depth == row.depth -> center - avatarRadius
                            curved && depth == incoming && depth !in row.connectorBelow -> center - corner
                            else -> center
                        }
                        drawLine(lineColor, Offset(x(depth), 0f), Offset(x(depth), end.coerceAtLeast(0f)), stroke, StrokeCap.Round)
                    }
                    row.connectorBelow.forEach { depth ->
                        val start = if (depth == row.depth) center + avatarRadius else center
                        drawLine(lineColor, Offset(x(depth), start), Offset(x(depth), size.height), stroke, StrokeCap.Round)
                    }
                    if (curved) {
                        val parentX = x(incoming!!)
                        val avatarEdge = x(row.depth) - direction * (avatarRadius - 1.dp.toPx())
                        val branch = Path().apply {
                            moveTo(parentX, center - corner)
                            quadraticTo(parentX, center, parentX + direction * corner, center)
                            lineTo(avatarEdge, center)
                        }
                        drawPath(branch, lineColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
                    }
                },
        ) {
            Column(Modifier.fillMaxWidth().padding(start = branchStep * row.depth).padding(vertical = rowPadding)) {
                PostHeader(
                    post = post,
                    onAuthorClick = { onAuthorClicked(post.authorId) },
                    onReportClicked = if (showActions) onReport else null,
                    onCopyLinkClicked = if (showActions && post.visibility == PostVisibility.Public) onCopyLink else null,
                    onQuoteClicked = if (showActions && post.visibility == PostVisibility.Public) onQuote else null,
                    // The context is a compact header subtitle. Parent navigation stays in
                    // the 48dp overflow control, rather than reserving a whole extra text row.
                    onParentClicked = if (nested) onParentClick else null,
                    supportingContent = parentContext?.let { context ->
                        {
                            Text(context, style = OnvoTheme.typography.headerHandle.copy(textDirection = TextDirection.Content),
                                color = OnvoTheme.colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    },
                )
                Column(Modifier.fillMaxWidth().padding(start = if (row.isRoot) 0.dp else 54.dp)) {
                    FlaggedContentGate(post.flagged, post.flaggedReason, contentKey = post.id to post.content) {
                        PostContentRender(post.content, bodyMaxLines = if (row.isRoot || focused) Int.MAX_VALUE else 10, messageId = post.id)
                    }
                    if (showActions) PostFooter(
                        post = post,
                        onLikeToggle = onLike,
                        onBookmarkToggle = onBookmark,
                        onReplyClick = onReply,
                        onRepostClick = onRepost,
                        onShareClick = onShare,
                        showRepost = row.isRoot && post.isRoot && post.visibility == PostVisibility.Public,
                        showShare = row.isRoot && post.isRoot && post.visibility == PostVisibility.Public,
                        spread = row.isRoot,
                        replyExpansion = if (!row.isRoot && !row.isContext && row.directReplyCount > 0)
                            PostReplyExpansion(row.directReplyCount, row.isExpanded, onToggleReplies) else null,
                    )
                }
            }
        }
        if (row.showDivider) HorizontalDivider(color = OnvoTheme.colors.threadBorder)
    }
}

/**
 * Persistent reply bar at the bottom of the thread (RN `PostsDetailsFooter.jsx`):
 * current-user avatar + a rounded "Type your reply" field. Tapping opens the reply
 * composer (anon + media handled there).
 */
@Composable
private fun ReplyBar(
    avatarUrl: String?,
    target: Post? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(OnvoTheme.colors.background)
            .padding(horizontal = OnvoTheme.spacing.md, vertical = OnvoTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
    ) {
        Box(
            Modifier
                .size(35.dp)
                .clip(CircleShape)
                .background(OnvoTheme.colors.surfaceVariant),
        ) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                modifier = Modifier.size(35.dp).clip(CircleShape),
            )
        }
        Box(
            Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(OnvoTheme.colors.surfaceVariant)
                .clickable(onClick = onClick)
                .padding(horizontal = OnvoTheme.spacing.md),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                if (target == null) onvoText("Write a reply…", "اكتب ردًا…")
                else if (target.isAnonymous) onvoText("Reply to ONVO Guest…", "رد على ضيف ONVO…")
                else onvoText("Reply to @${target.authorUsername}…", "رد على \u2066@${target.authorUsername}\u2069…"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = OnvoTheme.colors.onSurfaceMuted,
                style = OnvoTheme.typography.bodyMedium,
            )
        }
        IconButton(onClick = onClick) { Icon(Icons.Filled.AddPhotoAlternate, onvoText("Add photo", "إضافة صورة"), tint = OnvoTheme.colors.onSurfaceVariant) }
        IconButton(onClick = onClick) { Icon(Icons.Filled.Brush, onvoText("Draw", "رسم"), tint = OnvoTheme.colors.onSurfaceVariant) }
    }
}

// ─── Bookmarks ───────────────────────────────────────────────────────────────

@Composable
fun BookmarksRoot(
    onPostClicked: (String) -> Unit,
    viewModel: BookmarksViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is BookmarksContract.Effect.NavigateToPost -> onPostClicked(effect.postId)
        }
    }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background).padding(OnvoTheme.spacing.lg)) {
        Text(
            "Bookmarks",
            style = OnvoTheme.typography.displaySmall,
            color = OnvoTheme.colors.onSurface,
            // M23: mark the screen title as a heading for screen-reader navigation.
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(OnvoTheme.spacing.lg))
        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.posts.isEmpty() -> Text("No bookmarks yet", color = OnvoTheme.colors.onSurfaceVariant)
            else ->
                LazyColumn(Modifier.fillMaxSize()) {
                    items(state.posts, key = { it.id }) { post ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.onIntent(BookmarksContract.Intent.PostClicked(post.id)) }
                                .padding(OnvoTheme.spacing.md),
                        ) {
                            Text("@${post.authorUsername}", style = OnvoTheme.typography.username, color = OnvoTheme.colors.onSurface)
                            // Render every content type (media/music/movie/drawing), not just text,
                            // via the shared renderer — text-only previously left non-text bookmarks blank.
                            FlaggedContentGate(post.flagged, post.flaggedReason, contentKey = post.id to post.content) {
                                PostContentRender(post.content, messageId = post.id)
                            }
                        }
                    }
                }
        }
    }
}

// ─── Followers / Following ───────────────────────────────────────────────────

/**
 * RN parity: `modals/Followers.jsx` ships Followers/Following swipeable pages,
 * initial page picked from the `isFollowing` route param. Each tab change (tap or
 * swipe) refetches the corresponding list via [FollowersContract.Intent.TabChanged].
 */
@Composable
fun FollowersRoot(
    userId: String,
    showFollowing: Boolean,
    onProfileClicked: (String) -> Unit,
    onBack: () -> Unit = {},
    viewModel: FollowersViewModel = koinViewModel(),
    userRepository: me.onvo.domain.repository.UserRepository = koinInject(),
) {
    val signedIn by userRepository.currentUser.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(userId, showFollowing) {
        viewModel.onIntent(FollowersContract.Intent.Load(userId, showFollowing))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is FollowersContract.Effect.NavigateToProfile -> onProfileClicked(effect.userId)
        }
    }

    val pagerState = rememberPagerState(initialPage = if (showFollowing) 1 else 0) { 2 }
    val scope = rememberCoroutineScope()

    // Swipe-/tap-driven tab change -> dispatch intent so the VM fetches the right list.
    // M6: `drop(1)` skips the initial page emission so we don't re-dispatch a fetch for
    // the tab `Load` already loaded. This is timing-independent — keying a LaunchedEffect
    // on `currentPage` raced the `Load` effect (both fired on first composition).
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }
            .drop(1)
            .collect { page ->
                viewModel.onIntent(FollowersContract.Intent.TabChanged(page == 1))
            }
    }

    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        // Top bar with a back chevron (RN PagesHeader) — the screen previously had only the TabRow,
        // leaving no way back. Title follows the active tab.
        PagesHeader(
            title = if (pagerState.currentPage == 1) "Following" else "Followers",
            onBack = onBack,
        )
        // RN parity: a simple full-width 2-tab strip with a WHITE active indicator (the Material
        // TabRow defaults its indicator to the accent/primary). Mirrors the other custom tab strips.
        Row(Modifier.fillMaxWidth().background(OnvoTheme.colors.background)) {
            listOf("Followers", "Following").forEachIndexed { idx, label ->
                val isActive = pagerState.currentPage == idx
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                        .padding(vertical = OnvoTheme.spacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        style = OnvoTheme.typography.labelLarge,
                        color = if (isActive) OnvoTheme.colors.onSurface else OnvoTheme.colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(OnvoTheme.spacing.xs))
                    Box(
                        Modifier
                            .width(40.dp)
                            .height(2.dp)
                            .background(if (isActive) OnvoTheme.colors.onSurface else Color.Transparent),
                    )
                }
            }
        }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val isFollowingPage = page == 1
            // Only render the currently-active list (the VM holds the single list)
            // to avoid both pages painting stale data during transitions.
            val showSpinner = state.isLoading && state.showingFollowing == isFollowingPage
            val users = if (state.showingFollowing == isFollowingPage) state.users else persistentListOfNoUsers
            when {
                showSpinner ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                users.isEmpty() ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No users", color = OnvoTheme.colors.onSurfaceVariant)
                    }
                else -> {
                    // Infinite-scroll: paginate when near the tail. Only the ACTIVE tab triggers
                    // (the VM holds the single active list); offset advances by 30 per page.
                    // Uses a snapshotFlow collector (not derivedState+keyed-LaunchedEffect) because this
                    // lives inside a HorizontalPager page, where recomposition-timed triggers are flaky;
                    // snapshotFlow observes the LazyColumn layout directly in a page-lifetime coroutine.
                    val listState = rememberLazyListState()
                    LaunchedEffect(listState, isFollowingPage) {
                        snapshotFlow {
                            val info = listState.layoutInfo
                            val total = info.totalItemsCount
                            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                            total > 0 && last >= total - 3
                        }.distinctUntilChanged().collect { nearTail ->
                            if (nearTail &&
                                state.hasMore &&
                                !state.isLoadingMore &&
                                !state.isLoading &&
                                state.showingFollowing == isFollowingPage
                            ) {
                                viewModel.onIntent(FollowersContract.Intent.LoadMore)
                            }
                        }
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        // Shared row renders the AVATAR (AsyncImage), name, @handle + verified badge.
                        // The old inline row drew an empty colored Box for the avatar — hence blank images.
                        items(users, key = { it.id }) { user ->
                            UserRow(
                                user = user,
                                onClick = { viewModel.onIntent(FollowersContract.Intent.UserClicked(user.id)) },
                                trailing = if (isFollowingPage || userId != signedIn?.user?.id) null else ({
                                    me.onvo.ui.feature.notifications.RemoveFollower(user, userRepository) {
                                        viewModel.onIntent(FollowersContract.Intent.Load(userId, false))
                                    }
                                }),
                            )
                        }
                        if (state.isLoadingMore && state.showingFollowing == isFollowingPage) {
                            item(key = "__followers_append_loader__") {
                                Box(
                                    Modifier.fillMaxWidth().padding(OnvoTheme.spacing.md),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator(color = OnvoTheme.colors.onSurface) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val persistentListOfNoUsers = kotlinx.collections.immutable.persistentListOf<me.onvo.domain.feature.profile.User>()

// ─── QR Identity → Account Control hub ───────────────────────────────────────

/**
 * RN reference: `screens/ID/Main.jsx`. This is NOT a QR-style picker — the RN
 * route renders an "Account Control" hub teasing four upcoming profile
 * customisation features plus a "Notify me when ready" CTA that POSTs to
 * `/v2/notify`. We mirror the layout 1-for-1:
 *
 *  - Photographic backdrop (RN `alo.jpg`, migrated to
 *    `qr_cover_backdrop.jpg`) painted full-screen behind a 60% black overlay,
 *    mirroring the LoginRoot backdrop pattern. Falls back to opaque black
 *    when the [LocalQrHubIcons] bundle is absent (previews / tests).
 *  - 120-dp circular avatar near the top with a 1-dp white border, pulled from
 *    [UserRepository.currentUser]. Falls back to a grey circle when there's
 *    no avatar URL.
 *  - Centred title "Take control over your account" (22 sp bold white) and
 *    subtitle (14 sp white @ 70 % alpha).
 *  - A translucent "Coming Soon" card
 *    (`0xBF191919` / 12-dp corner radius — matches RN's intensity-35 dark blur)
 *    holding a 32-dp leading icon, title (16 sp semiBold) + description
 *    (12 sp muted), and a trailing `›` chevron. A tap shows a "Coming
 *    soon" Snackbar (RN uses a system Alert; on Desktop/Web a Snackbar avoids
 *    stealing focus the way an alert dialog would).
 *  - Full-width 55-dp white CTA at the bottom with a leading king crown icon
 *    and "Notify me when ready" label. Tapping dispatches
 *    [QrIdentityContract.Intent.NotifyClicked] which POSTs `/v2/notify`
 *    with the current user id and optimistically flips the button into a
 *    disabled "Notified ✓" state (RN parity: `setIsNotified(true)` before
 *    the network call).
 *
 * Icons handoff: [LocalQrHubIcons] receives a [QrHubIcons] bundle from
 * `:composeApp/App.kt`; when the provider is absent the row falls back to text
 * emoji glyphs (same fallback pattern as
 * [me.onvo.ui.feature.home.PostFooterIcons]) so previews still render.
 */
@Composable
fun QrIdentityRoot(
    onClose: () -> Unit,
    onOpenQrCard: () -> Unit = {},
    viewModel: QrIdentityViewModel = koinViewModel(),
    userRepository: UserRepository = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentUser by userRepository.currentUser.collectAsStateWithLifecycle(initialValue = null)

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val icons = LocalQrHubIcons.current

    // RN parity (`Main.jsx:251-272`): the success message reads "Notified" —
    // surfaced as a Snackbar on success, an error pill on failure.
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            QrIdentityContract.Effect.Notified ->
                scope.launch { snackbarHostState.showSnackbar("Notified — we'll let you know") }
            is QrIdentityContract.Effect.Error ->
                scope.launch { snackbarHostState.showSnackbar("Couldn't send — try again") }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // RN `Main.jsx:81-84`: `alo.jpg` painted full-bleed behind a 60%
        // black overlay. Mirrors the LoginRoot backdrop pattern in
        // `LoginRoot.kt:97-111` — when [LocalQrHubIcons] is absent (preview /
        // tests) we collapse to a single opaque black background painted by
        // the enclosing Box.
        if (icons != null) {
            Image(
                painter = painterResource(icons.coverBackdrop),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = OnvoTheme.spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(80.dp))

            // Avatar — 120×120 dp, circular, 1-dp white border. RN inner image
            // is 100×100 with a 40-dp radius inside a 120-dp container; we
            // simplify to a single 120-dp circular avatar since the visual is
            // indistinguishable at typical viewing density. Tapping the
            // avatar opens the [QrCardRoot] (RN swaps to it via the
            // swipeable web-id pager; KMP collapses to a tap-to-open since
            // we don't ship the pager).
            Box(
                Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenQrCard)
                    .border(1.dp, Color.White, CircleShape)
                    // M36: RN's QR/Account avatar placeholder fill is transparent, not grey.
                    .background(Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                val avatarUrl = currentUser?.user?.avatarUrl
                if (!avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = currentUser?.user?.username?.let { "Avatar for @$it" },
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                }
            }

            Spacer(Modifier.height(OnvoTheme.spacing.lg))
            Text(
                "Take control over your account",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(OnvoTheme.spacing.sm))
            Text(
                "We're working on giving you new tools to express yourself",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(OnvoTheme.spacing.xl))

            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
            ) {
                ComingSoonCard(
                    icon = icons?.getVerified,
                    emojiFallback = "✓",
                    title = "Get Verified",
                    description = "Apply for a verified badge",
                    chevron = icons?.chevronRight,
                    onClick = { scope.launch { snackbarHostState.showSnackbar("Coming soon") } },
                )
            }

            Spacer(Modifier.weight(1f))

            // CTA — RN parity: POST /v2/notify { user: <userId> } via
            // [QrIdentityViewModel.NotifyClicked]. The VM optimistically flips
            // `isNotified` before awaiting the network call, matching RN's
            // `setIsNotified(true)` in `Main.jsx:34-46`. On failure the VM
            // emits an Error effect that we surface as a snackbar above; the
            // button stays in "Notified ✓" state regardless (RN never rolls
            // back either — the user shouldn't double-fire the POST).
            Button(
                onClick = { viewModel.onIntent(QrIdentityContract.Intent.NotifyClicked) },
                enabled = !state.isNotified,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        // RN parity: white CTA carries black content (label + glyph), not brand purple.
                        contentColor = OnvoTheme.colors.onPrimary,
                        disabledContainerColor = Color.White,
                        disabledContentColor = OnvoTheme.colors.onPrimary,
                    ),
                shape = RoundedCornerShape(50),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(55.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    val leading = icons?.premiumKing
                    if (leading != null) {
                        Image(
                            painter = painterResource(leading),
                            contentDescription = null,
                            // Black king glyph — tint the brand premium colour so it's visible.
                            colorFilter = ColorFilter.tint(OnvoTheme.colors.premium),
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Text(
                            if (state.isNotified) "✓" else "♛",
                            fontSize = 18.sp,
                            color = OnvoTheme.colors.onPrimary,
                        )
                    }
                    Spacer(Modifier.width(OnvoTheme.spacing.sm))
                    Text(
                        if (state.isNotified) "Notified ✓" else "Notify me when ready",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = OnvoTheme.colors.onPrimary,
                    )
                }
            }
            Spacer(Modifier.height(OnvoTheme.spacing.lg))
            Text(
                "Close",
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.clickable(onClick = onClose).padding(OnvoTheme.spacing.sm),
            )
            Spacer(Modifier.height(OnvoTheme.spacing.lg))
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(OnvoTheme.spacing.lg),
        )
    }
}

/**
 * Single "Coming Soon" row. RN `screens/ID/Main.jsx` renders these inside a
 * `BlurView` with `intensity=35` over a darkened background — Compose
 * Multiplatform's Desktop/iOS targets don't ship a usable native blur, so we
 * approximate the appearance with a translucent dark fill (`0xBF191919`) and a
 * matching 12-dp rounded shape. The icon column uses a fixed 32-dp slot so
 * rows align visually whether the real PNG or the emoji fallback paints.
 */
@Composable
private fun ComingSoonCard(
    icon: DrawableResource?,
    emojiFallback: String,
    title: String,
    description: String,
    chevron: DrawableResource?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xBF191919))
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Image(
                    painter = painterResource(icon),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(28.dp),
                )
            } else {
                Text(emojiFallback, color = Color.White, fontSize = 20.sp)
            }
        }
        Spacer(Modifier.width(OnvoTheme.spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                description,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.5f),
            )
        }
        if (chevron != null) {
            Image(
                painter = painterResource(chevron),
                contentDescription = null,
                colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.5f)),
                modifier = Modifier.size(20.dp),
            )
        } else {
            Text("›", color = Color.White.copy(alpha = 0.5f), fontSize = 20.sp)
        }
    }
}

// ─── Music player (full screen) ───────────────────────────────────────────────

/**
 * Full-screen music player. RN reference:
 * `components/player/expanded/ExpandedMusicPlayer.jsx:134-289` +
 * `PlayerStyle.js:13-263`.
 *
 * Visual contract (parity with RN):
 *  - **Backdrop** (`blurContainer` + `overlay`): the current album art
 *    painted full-bleed and `blur(60dp)`, a 0..#121212 vertical gradient over
 *    it, and an 85%-black scrim. Compose's `Modifier.blur` is supported on
 *    Android API 31+/iOS/Desktop; on older Android it degrades gracefully to
 *    no blur, matching RN's iOS-only `BlurView` behavior.
 *  - **Top indicator** (`topIndicator`): 40×4dp drag-handle pill.
 *  - **Album art**: `width - 60dp` square (we use `fillMaxWidth()` minus
 *    30-dp horizontal padding on both sides), 12-dp corner, 12-dp shadow.
 *  - **Title row**: title 18sp/600 + artist 18sp/0.5 + a 32-dp info-menu
 *    circle (`rgba(0.075)`).
 *  - **WAVE badge row**: two horizontal gradient lines (transparent→white /
 *    white→transparent @15%) flanking centered "WAVE" 12sp white@80% — matching
 *    RN's LinearGradients (`ExpandedMusicPlayer.jsx:215-227`).
 *  - **Controls row**: prev / 72-dp **transparent** play-pause (icon 50sp
 *    white — NOT a filled accent disc) / next.
 *  - **Progress slider**: scaled to ~1.75× thickness, white@50% / white@10%.
 *  - **Secondary row**: shuffle / bookmark (with saved-state pill) / queue
 *    (opens [QueueMenuSheet]). Each is a 44×44 transparent tap target.
 *  - **Drag-to-dismiss**: a vertical-drag handler accumulates downward drag
 *    and triggers [onClose] after 120dp — RN parity for the modal sheet
 *    dismiss gesture. There is no literal "Close" text button anymore.
 */
@Composable
fun MusicPlayerRoot(
    onClose: () -> Unit,
    viewModel: MusicPlayerViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val track = state.nowPlaying
    var showQueueMenu by remember { mutableStateOf(false) }

    // Drag-to-dismiss accumulator. RN parity: `DraggableMenu` in
    // `ExpandedMusicPlayer.jsx:284-288` dismisses the modal once the user
    // pulls the sheet down past ~half. The 120-dp threshold here is the same
    // value used by the existing `rememberSwipeBackModifier` so the gesture
    // feels consistent across the app.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thresholdPx = with(density) { 120.dp.toPx() }
    val dragAccum = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val dragState =
        rememberDraggableState { delta ->
            if (delta > 0f) {
                dragAccum.floatValue += delta
                if (dragAccum.floatValue >= thresholdPx) {
                    dragAccum.floatValue = -Float.MAX_VALUE
                    onClose()
                }
            }
        }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .draggable(
                orientation = Orientation.Vertical,
                state = dragState,
                // Reset the accumulator at the start/end of each gesture. Without this, partial
                // downward drags that don't reach the threshold persisted and accumulated across
                // separate gestures until they crossed 120dp and dismissed the player unexpectedly.
                onDragStarted = { dragAccum.floatValue = 0f },
                onDragStopped = { dragAccum.floatValue = 0f },
            ),
    ) {
        // ─── Backdrop: blurred artwork + gradient + 85% scrim. Extracted into a stable-param child
        // so its 60dp blur + AsyncImage are SKIPPED when the player recomposes on the ~4Hz positionMs
        // tick (the artwork URL doesn't change every tick).
        PlayerBackdrop(artUrl = track?.artworkUrl)

        // ─── Foreground column. ─────────────────────────────────────────────
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top indicator bar.
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.1f)),
            )
            Spacer(Modifier.height(20.dp))

            // Album art — extracted into a stable-param child so the AsyncImage decode is skipped
            // on the 4Hz recomposition.
            PlayerArtwork(artUrl = track?.artworkUrl)

            Spacer(Modifier.height(30.dp))

            // Title + artist + info-menu (...) button.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        track?.title ?: "Nothing playing",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        track?.artist.orEmpty(),
                        color = Color.White.copy(alpha = 0.5f),
                        fontSize = 18.sp,
                        maxLines = 1,
                    )
                }
                // 32-dp circular info-menu button at `rgba(0.075)`.
                Box(
                    // Info-menu sheet (share/copy/report) isn't implemented yet; render the glyph
                    // non-interactive (dimmed) rather than as a control that does nothing on tap.
                    Modifier
                        .padding(start = 16.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.04f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("⋯", color = Color.White, fontSize = 18.sp)
                }
            }

            Spacer(Modifier.height(20.dp))

            // ─── WAVE badge row: two flanking lines + centered "WAVE" text. ─
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                // RN parity (`ExpandedMusicPlayer.jsx:215-227`): the flanking lines are horizontal
                // gradients fading transparent→white (left) and white→transparent (right) at 0.15 alpha,
                // not flat translucent bars.
                Box(
                    Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.15f)),
                            ),
                        ),
                )
                Text(
                    "WAVE",
                    modifier = Modifier.padding(horizontal = 10.dp),
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(7.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                listOf(Color.White.copy(alpha = 0.15f), Color.Transparent),
                            ),
                        ),
                )
            }

            Spacer(Modifier.height(40.dp))

            // ─── Controls row: prev / 72-dp transparent play-pause / next. ──
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 17.5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MusicCircleButton(
                    glyph = "⏮",
                    sizeDp = 50,
                    glyphSp = 40,
                    label = "Previous",
                    onClick = { viewModel.onIntent(MusicPlayerContract.Intent.PreviousClicked) },
                )
                // Transparent 72-dp circular play-pause — NO accent fill.
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .clickable(
                            onClickLabel = if (state.isPlaying) "Pause" else "Play",
                            role = Role.Button,
                        ) { viewModel.onIntent(MusicPlayerContract.Intent.PlayPauseToggled) }
                        .semantics { stateDescription = if (state.isPlaying) "Playing" else "Paused" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        // RN parity (`ExpandedMusicPlayer.jsx:244-251`): the expanded player shows a
                        // STOP/square glyph while playing (not a pause bar); a play arrow when paused.
                        if (state.isPlaying) "■" else "▶",
                        color = Color.White,
                        fontSize = 50.sp,
                    )
                }
                MusicCircleButton(
                    glyph = "⏭",
                    sizeDp = 50,
                    glyphSp = 40,
                    label = "Next",
                    onClick = { viewModel.onIntent(MusicPlayerContract.Intent.NextClicked) },
                )
            }

            Spacer(Modifier.height(20.dp))

            // ─── Progress slider with scaled track. ─────────────────────────
            Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp)) {
                // While scrubbing, track the drag locally and commit a single SeekTo on release —
                // dispatching SeekTo on every onValueChange tick spammed the player/backend.
                var seekDrag by remember { mutableStateOf<Float?>(null) }
                Slider(
                    value = seekDrag ?: state.positionMs.toFloat().coerceAtLeast(0f),
                    valueRange = 0f..(track?.durationMs?.toFloat() ?: 1f).coerceAtLeast(1f),
                    onValueChange = { seekDrag = it },
                    onValueChangeFinished = {
                        seekDrag?.let { viewModel.onIntent(MusicPlayerContract.Intent.SeekTo(it.toLong())) }
                        seekDrag = null
                    },
                    colors =
                        androidx.compose.material3.SliderDefaults.colors(
                            thumbColor = Color.Transparent,
                            activeTrackColor = Color.White.copy(alpha = 0.5f),
                            inactiveTrackColor = Color.White.copy(alpha = 0.1f),
                        ),
                    // RN `transform:[{scaleY:1.75}]` — scaleY only widens the track
                    // visually. `graphicsLayer` lets us emulate that on Compose.
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer(scaleY = 1.75f),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        formatMs(state.positionMs),
                        color = Color.White.copy(alpha = 0.25f),
                        fontSize = 12.sp,
                    )
                    Text(
                        formatMs(track?.durationMs ?: 0L),
                        color = Color.White.copy(alpha = 0.25f),
                        fontSize = 12.sp,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            // ─── Secondary row: shuffle / bookmark / queue. ─────────────────
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MusicCircleButton(
                    glyph = "⇄",
                    sizeDp = 44,
                    glyphSp = 22,
                    label = "Shuffle",
                    // Disabled: shuffle isn't in the player contract yet — render it visibly
                    // inactive rather than as a control that silently does nothing.
                    enabled = false,
                    onClick = {},
                )
                MusicCircleButton(
                    glyph = if (state.isSaved) "♥" else "♡",
                    sizeDp = 44,
                    glyphSp = 22,
                    label = "Save track",
                    stateLabel = if (state.isSaved) "Saved" else "Not saved",
                    // M35: dim until saved (RN controlIcon base 0.25 → 1.0 when isSaved).
                    glyphAlpha = if (state.isSaved) 1f else 0.25f,
                    onClick = { viewModel.onIntent(MusicPlayerContract.Intent.SaveToggled) },
                )
                MusicCircleButton(
                    glyph = "≡",
                    sizeDp = 44,
                    glyphSp = 22,
                    label = "Queue",
                    // M35: secondary control rendered dim (RN white@0.25).
                    glyphAlpha = 0.25f,
                    onClick = { showQueueMenu = true },
                )
            }

            Spacer(Modifier.height(40.dp))
        }

        // ─── QueueMenu sheet (overlays everything when visible). ────────────
        if (showQueueMenu) {
            me.onvo.ui.feature.music.QueueMenuSheet(
                state = state,
                onTabPicked = { viewModel.onIntent(MusicPlayerContract.Intent.TabChanged(it)) },
                onTrackPicked = { viewModel.onIntent(MusicPlayerContract.Intent.TrackPicked(it)) },
                onDismiss = { showQueueMenu = false },
            )
        }
    }
}

/** Blurred-artwork backdrop + gradient + 85% scrim. Stable [artUrl] param → skipped on the 4Hz tick. */
@Composable
private fun PlayerBackdrop(artUrl: String?) {
    if (!artUrl.isNullOrBlank()) {
        // M16: the backdrop is blurred 60dp, which destroys all fine detail — decode it
        // at a small size and let it upscale, instead of decoding a full-res bitmap just
        // to throw the detail away. Same pattern as ProfileRoot's cover blur.
        val platformContext = coil3.compose.LocalPlatformContext.current
        val backdropRequest =
            remember(artUrl) {
                coil3.request
                    .ImageRequest
                    .Builder(platformContext)
                    .data(artUrl)
                    .size(256, 256)
                    .build()
            }
        AsyncImage(
            model = backdropRequest,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(60.dp),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
        Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color(0xFF121212),
                ),
            ),
        )
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)))
}

/** Square album art with shadow/placeholder. Stable [artUrl] param → AsyncImage skipped on 4Hz tick. */
@Composable
private fun PlayerArtwork(artUrl: String?) {
    Box(
        Modifier
            .padding(horizontal = 30.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .shadow(elevation = 12.dp, shape = RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!artUrl.isNullOrBlank()) {
            AsyncImage(
                model = artUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        } else {
            Text("♪", fontSize = 64.sp, color = Color.White.copy(alpha = 0.3f))
        }
    }
}

/**
 * Transparent circular button with a centered glyph — the canonical
 * primary/secondary control in the full-screen player. RN parity:
 * `controlButton`/`secondaryButton` are both transparent tap-targets in
 * `PlayerStyle.js:238-275`; only the icon tint varies between them.
 */
@Composable
private fun MusicCircleButton(
    glyph: String,
    sizeDp: Int,
    glyphSp: Int,
    label: String,
    enabled: Boolean = true,
    stateLabel: String? = null,
    // M35: RN's expanded player renders secondary-row glyphs (shuffle/save/queue) dim
    // (controlIcon base white@0.25), with the saved heart overriding to full white. Primary
    // controls (prev/next/play) keep the 1f default.
    glyphAlpha: Float = 1f,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(sizeDp.dp)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
            .then(if (stateLabel != null) Modifier.semantics { stateDescription = stateLabel } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = Color.White.copy(alpha = if (enabled) glyphAlpha else 0.3f), fontSize = glyphSp.sp)
    }
}

private fun formatMs(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return "$m:${s.toString().padStart(2, '0')}"
}
