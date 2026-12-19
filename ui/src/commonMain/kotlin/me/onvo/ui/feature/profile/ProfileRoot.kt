package me.onvo.ui.feature.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.ui.common.ApiFeatures
import me.onvo.domain.feature.feed.Post
import me.onvo.platform.system.Clipboard
import me.onvo.platform.system.ShareSheet
import me.onvo.presentation.feature.profile.ProfileContract
import me.onvo.presentation.feature.profile.ProfileViewModel
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.PostSkeletonRow
import me.onvo.ui.common.Refreshable
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.common.threadUrl
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileRoot(
    userId: String?,
    username: String?,
    onMessageClicked: (String) -> Unit,
    onFollowersClicked: (String, Boolean) -> Unit = { _, _ -> },
    onEditProfile: () -> Unit = {},
    onOpenExternalUrl: (String) -> Unit = {},
    onBack: () -> Unit = {},
    onComposeClicked: () -> Unit = {},
    onAuthorClicked: (String) -> Unit = {},
    onReplyClicked: (String) -> Unit = {},
    // (targetId, targetType): the profile reports BOTH the user (the more-sheet) and posts (post rows),
    // so the caller must say which — onvo-new-api `POST /v3/reports` requires the matching target_type.
    onReportClicked: (String, me.onvo.domain.repository.ReportTarget) -> Unit = { _, _ -> },
    onPostClicked: (String) -> Unit = {},
    onQuotePost: (String) -> Unit = {},
    onMyComments: () -> Unit = {},
    onDirectMessage: (String, String) -> Unit = { _, _ -> },
    viewModel: ProfileViewModel = koinViewModel(),
    shareSheet: ShareSheet = koinInject(),
    clipboard: Clipboard = koinInject(),
) {
    LaunchedEffect(userId, username) {
        viewModel.onIntent(ProfileContract.Intent.Open(userId, username))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    var showProfileMenu by remember { mutableStateOf(false) }
    var shareUrl by remember { mutableStateOf<String?>(null) }
    var confirmBlock by remember { mutableStateOf(false) }
    // Repost-tap menu + "View interactions" sheet (RN `RepostMenu.jsx` / `PostsInteraction.jsx`).
    var repostMenuPost by remember { mutableStateOf<Post?>(null) }
    var interactionsPost by remember { mutableStateOf<Post?>(null) }
    var interactionsStartReposts by remember { mutableStateOf(false) }
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is ProfileContract.Effect.NavigateToConversation -> onMessageClicked(effect.userId)
            // Self "Post" pill / FAB — open the public-post composer (NOT a DM).
            ProfileContract.Effect.NavigateToCompose -> onComposeClicked()
            // Profile share — invoke the platform share sheet with the profile URL.
            is ProfileContract.Effect.ShareUrl -> { shareUrl = effect.url }
            is ProfileContract.Effect.NavigateToFollowers ->
                onFollowersClicked(effect.userId, effect.showFollowing)
            // RN parity: the profile gear opens the EDIT form (RN `ProfileModal`), not a settings list.
            ProfileContract.Effect.NavigateToEditProfile -> onEditProfile()
            is ProfileContract.Effect.OpenExternalUrl -> onOpenExternalUrl(effect.url)
            is ProfileContract.Effect.ShowMessage -> scope.launch { snackbarHostState.showSnackbar(effect.text) }
        }
    }

    if (state.isLoading) {
        Box(Modifier.fillMaxSize().background(OnvoTheme.colors.background), contentAlignment = Alignment.Center) {
            // Brand-tint the spinner (compose-ui-ux/material): default fell back to Material primary.
            CircularProgressIndicator(color = OnvoTheme.colors.onSurface)
        }
        return
    }

    if (state.user.id.isBlank()) {
        Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(onvoText("Couldn't load this profile", "تعذر تحميل البروفايل"), color = OnvoTheme.colors.onSurface)
            TextButton(onClick = { viewModel.onIntent(ProfileContract.Intent.Refresh) }) {
                Text(onvoText("Try again", "حاول مرة أخرى"))
            }
        }
        return
    }

    val lazyListState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val inset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerHeight = inset + 56.dp

    Refreshable(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.onIntent(ProfileContract.Intent.Refresh) },
        state = pullState,
        indicatorTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
        desktopControlModifier = {
            Modifier.align(Alignment.TopEnd).padding(top = inset + 8.dp, end = 60.dp)
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(OnvoTheme.colors.background)
        ) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = headerHeight, bottom = 20.dp),
            ) {
                item(key = "header") {
                    ProfileHeaderBody(state, viewModel::onIntent, onMyComments, onDirectMessage)
                }
                when (state.threadsState) {
                    ProfileContract.ThreadsState.Loading ->
                        items(6) { PostSkeletonRow() }
                    ProfileContract.ThreadsState.Empty ->
                        item(key = "threads_empty") {
                            if (state.user.isBlocked || state.user.isMuted) Text(
                                onvoText("You blocked this account", "أنت حظرت هذا الحساب"),
                                modifier = Modifier.padding(24.dp), color = OnvoTheme.colors.onSurfaceVariant,
                            ) else if (state.user.isPrivate && !state.isSelf && !state.user.isFollowing) Text(
                                if (state.user.followRequested)
                                    onvoText("Request sent. Tap Requested to cancel.", "أُرسل الطلب. اضغط على «تم الطلب» للإلغاء.")
                                else onvoText("Private account. Follow to request access to posts and stories.",
                                    "حساب خاص. اطلب المتابعة لرؤية المنشورات والقصص."),
                                modifier = Modifier.padding(24.dp), color = OnvoTheme.colors.onSurfaceVariant,
                            ) else ProfileThreadsEmpty(isSelf = state.isSelf)
                        }
                    ProfileContract.ThreadsState.Error ->
                        item(key = "threads_error") {
                            ProfileThreadsError(onRetry = { viewModel.onIntent(ProfileContract.Intent.RetryThreads) })
                        }
                    ProfileContract.ThreadsState.Content -> {
                        items(state.posts, key = { it.id }) { post ->
                            // Renders the post AND its inline replies (RN ThreadItem) with the thread
                            // connector — shared with Home/Discovery so all content types match.
                            me.onvo.ui.feature.home.PostThreadColumn(
                                post = post,
                                onPostClick = onPostClicked,
                                onAuthorClick = onAuthorClicked,
                                onLike = { viewModel.onIntent(ProfileContract.Intent.LikeToggled(it)) },
                                onBookmark = { viewModel.onIntent(ProfileContract.Intent.BookmarkToggled(it)) },
                                onReply = onReplyClicked,
                                onShare = { scope.launch { shareSheet.shareUrl(post.threadUrl()) } },
                                // RN: the repost icon opens a menu (not a direct toggle).
                                onRepostClick = { repostMenuPost = it },
                                onReposterClick = onAuthorClicked,
                                onReport = { onReportClicked(it, me.onvo.domain.repository.ReportTarget.Message) },
                                onCopyLink = { clipboard.copy(post.threadUrl()) },
                                onQuotePost = onQuotePost,
                            )
                        }
                    }
                }
                if (state.hasMore && !state.isRefreshing) {
                    // A short page may never toggle a near-end scroll observer. Keep the
                    // next request attached to the footer and pause on failure.
                    item(key = "more") {
                        if (state.error != null) {
                            TextButton(onClick = { viewModel.onIntent(ProfileContract.Intent.LoadMore) },
                                modifier = Modifier.fillMaxWidth()) {
                                Text(onvoText("Try again", "حاول مرة أخرى"))
                            }
                        } else {
                            LaunchedEffect(state.user.id, state.posts.lastOrNull()?.id) {
                                viewModel.onIntent(ProfileContract.Intent.LoadMore)
                            }
                            if (state.isLoadingMore) Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = OnvoTheme.colors.accent)
                            }
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().background(OnvoTheme.colors.background)
                    .padding(top = inset, start = 8.dp, end = 8.dp).height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, onvoText("Back", "رجوع"), tint = OnvoTheme.colors.onSurface)
                }
                Text(state.user.fullName.ifBlank { state.user.username }, modifier = Modifier.weight(1f),
                    style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                androidx.compose.material3.IconButton(onClick = { showProfileMenu = true }) {
                    Icon(Icons.Filled.MoreHoriz, onvoText("More", "المزيد"), tint = OnvoTheme.colors.onSurface,
                        modifier = Modifier.size(38.dp).background(OnvoTheme.colors.surface, CircleShape).padding(8.dp))
                }
            }


        }
    }

    if (showProfileMenu) {
        ProfileMoreSheet(
            title = "@${state.user.username}",
            isBlocked = state.user.isBlocked || state.user.isMuted,
            isSelf = state.isSelf,
            onDismiss = { showProfileMenu = false },
            onEdit = onEditProfile,
            onShare = { viewModel.onIntent(ProfileContract.Intent.ShareClicked) },
            onReport = { onReportClicked(state.user.id, me.onvo.domain.repository.ReportTarget.User) },
            onBlock = { if (state.user.isBlocked || state.user.isMuted) viewModel.onIntent(ProfileContract.Intent.BlockClicked) else confirmBlock = true },
        )
    }

    shareUrl?.let { url ->
        ProfileShareSheet(url, onDismiss = { shareUrl = null }, onCopy = { clipboard.copy(url) },
            onShare = { scope.launch { shareSheet.shareUrl(url) } })
    }
    if (confirmBlock) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text(onvoText("Block @${state.user.username}?", "حظر @${state.user.username}؟")) },
            text = { Text(onvoText("This removes your follows in both directions, hides their posts for you, and stops messages from this account. Unblocking won't restore follows.", "سيتم إلغاء المتابعة بينكما وإخفاء منشوراته عنك ومنع رسائله. إلغاء الحظر لا يعيد المتابعة تلقائيًا.")) },
            confirmButton = { TextButton(onClick = { confirmBlock = false; viewModel.onIntent(ProfileContract.Intent.BlockClicked) }) { Text(onvoText("Block", "حظر")) } },
            dismissButton = { TextButton(onClick = { confirmBlock = false }) { Text(onvoText("Cancel", "إلغاء")) } },
        )
    }

    // Repost-tap menu (RN `RepostMenu.jsx`).
    repostMenuPost?.let { p ->
        me.onvo.ui.feature.home.RepostMenuSheet(
            isReposted = p.viewerActions.reposted,
            onRepostToggle = { viewModel.onIntent(ProfileContract.Intent.RepostToggled(p.id)) },
            onViewInteractions = {
                interactionsStartReposts = true
                interactionsPost = p
            },
            onReport = { onReportClicked(p.id, me.onvo.domain.repository.ReportTarget.Message) },
            onDismiss = { repostMenuPost = null },
            onQuote = if (p.visibility == me.onvo.domain.feature.feed.PostVisibility.Public) ({ onQuotePost(p.id) }) else null,
            canRepost = p.isRoot && p.visibility == me.onvo.domain.feature.feed.PostVisibility.Public,
        )
    }
    // "View interactions" Likes/Reposts sheet (RN `PostsInteraction.jsx`).
    interactionsPost?.let { p ->
        me.onvo.ui.feature.home.PostInteractionsSheet(
            postId = p.id,
            startOnReposts = interactionsStartReposts,
            onUserClick = onAuthorClicked,
            onDismiss = { interactionsPost = null },
        )
    }

    // Snackbar overlay for transient messages (e.g. block result). Transparent until shown.
    Box(Modifier.fillMaxSize()) {
        androidx.compose.material3.SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Empty-threads placeholder (RN `ShareProfileTag` onEmpty slot), distinct from the loading skeleton. */
@Composable
private fun ProfileThreadsEmpty(isSelf: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(OnvoTheme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(OnvoTheme.spacing.xl))
        Text(
            if (isSelf) "You haven't posted any threads yet" else "No threads yet",
            style = OnvoTheme.typography.titleMedium,
            color = OnvoTheme.colors.onSurface,
        )
    }
}

/** Threads load failure with a Retry (mirrors Home's FeedError), distinct from the empty state. */
@Composable
private fun ProfileThreadsError(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(OnvoTheme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(OnvoTheme.spacing.xl))
        Text(
            "Couldn't load threads",
            style = OnvoTheme.typography.titleMedium,
            color = OnvoTheme.colors.onSurface,
        )
        Spacer(Modifier.height(OnvoTheme.spacing.sm))
        TextButton(onClick = onRetry) {
            Text("Retry", color = OnvoTheme.colors.accent, style = OnvoTheme.typography.button)
        }
    }
}

@Composable
private fun ProfileHeaderBody(
    state: ProfileContract.State,
    onIntent: (ProfileContract.Intent) -> Unit,
    onMyComments: () -> Unit,
    onDirectMessage: (String, String) -> Unit,
) {
    val user = state.user
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(OnvoTheme.colors.surfaceVariant),
                contentAlignment = Alignment.Center) {
                val name = user.fullName.ifBlank { user.username }
                if (user.avatarUrl.isNullOrBlank()) {
                    Text(name.take(1).uppercase(), style = OnvoTheme.typography.titleMedium, color = OnvoTheme.colors.onSurface)
                } else {
                    coil3.compose.AsyncImage(user.avatarUrl, name, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize())
                }
            }
            ProfileStat(user.postsCount.toString(), onvoText("Threads", "المنشورات"), Modifier.weight(1f))
            ProfileStat(user.followersCount, onvoText("Followers", "المتابعون"), Modifier.weight(1f),
                onClick = if (user.isPrivate && !state.isSelf && !user.isFollowing) null
                else ({ onIntent(ProfileContract.Intent.FollowersClicked) }))
            ProfileStat(user.followingCount, onvoText("Following", "يتابع"), Modifier.weight(1f),
                onClick = if (user.isPrivate && !state.isSelf && !user.isFollowing) null
                else ({ onIntent(ProfileContract.Intent.FollowingClicked) }))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(user.fullName.ifBlank { user.username }, style = OnvoTheme.typography.titleMedium,
                color = OnvoTheme.colors.onSurface, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f, fill = false))
            if (user.isVerified) me.onvo.ui.common.VerifiedBadge(size = 18.dp)
            if (user.isPrivate) Text(onvoText("Private", "خاص"), color = OnvoTheme.colors.onSurfaceVariant,
                style = OnvoTheme.typography.labelMedium)
            if (user.hasPlus) Text("+", color = OnvoTheme.colors.premium, style = OnvoTheme.typography.labelMedium)
        }
        Text("@${user.username}", style = OnvoTheme.typography.bodyMedium, color = OnvoTheme.colors.onSurfaceVariant)
        if (state.user.bio.isNotBlank()) {
            Spacer(Modifier.height(OnvoTheme.spacing.sm))
            me.onvo.ui.common.LinkifiedText(
                text = state.user.bio,
                style = OnvoTheme.typography.bodyMedium,
            )
        }
        SocialLinksRow(
            links = state.user.socialLinks,
            onClick = { link -> onIntent(ProfileContract.Intent.SocialLinkClicked(link.handle)) },
        )
        Spacer(Modifier.height(12.dp))
        ProfileActionRow(
            isSelf = state.isSelf,
            isFollowing = state.user.isFollowing,
            requested = state.user.followRequested,
            blocked = state.user.isBlocked || state.user.isMuted,
            busy = state.isActing,
            onDirectMessage = { onDirectMessage(user.id, user.username) },
            onIntent = onIntent,
        )
        if (ApiFeatures.commentHistory && state.isSelf) TextButton(onClick = onMyComments) {
            Icon(androidx.compose.material.icons.Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(onvoText("My comments", "تعليقاتي"))
        }
    }
}

@Composable
private fun ProfileStat(value: String, label: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier.then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = OnvoTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = OnvoTheme.colors.onSurface)
        Text(label, style = OnvoTheme.typography.labelSmall, color = OnvoTheme.colors.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun ProfileActionRow(
    isSelf: Boolean,
    isFollowing: Boolean,
    requested: Boolean,
    blocked: Boolean,
    busy: Boolean,
    onDirectMessage: () -> Unit,
    onIntent: (ProfileContract.Intent) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val shape = RoundedCornerShape(12.dp)
        val button = Modifier.weight(1f).height(48.dp).clip(shape)
        Box(button.background(OnvoTheme.colors.surface).clickable(enabled = !busy, role = Role.Button) {
            onIntent(when {
                blocked -> ProfileContract.Intent.BlockClicked
                isSelf -> ProfileContract.Intent.EditProfileClicked
                else -> ProfileContract.Intent.MessageClicked
            })
        }, contentAlignment = Alignment.Center) {
            Text(when {
                blocked -> onvoText("Unblock", "إلغاء الحظر")
                isSelf -> onvoText("Edit profile", "تعديل البروفايل")
                else -> onvoText("Ask", "اسأل")
            }, color = OnvoTheme.colors.onSurface, style = OnvoTheme.typography.labelLarge)
        }
        if (!blocked) Box(
            button.background(if (isFollowing && !isSelf) OnvoTheme.colors.surfaceVariant else OnvoTheme.colors.followingContainer)
                .clickable(enabled = !busy, role = Role.Button) {
                    onIntent(if (isSelf) ProfileContract.Intent.ShareClicked else ProfileContract.Intent.FollowToggle)
                },
            contentAlignment = Alignment.Center,
        ) {
            val tint = if (isFollowing && !isSelf) OnvoTheme.colors.onSurface else OnvoTheme.colors.onFollowingContainer
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = tint)
            else Text(when {
                isSelf -> onvoText("Share", "مشاركة")
                requested -> onvoText("Requested", "تم الطلب")
                isFollowing -> onvoText("Following", "يتابع")
                else -> onvoText("Follow", "متابعة")
            }, color = tint, style = OnvoTheme.typography.labelLarge)
        }
        if (!isSelf && !blocked) androidx.compose.material3.IconButton(
            onClick = onDirectMessage, modifier = Modifier.size(48.dp).background(OnvoTheme.colors.surface, shape),
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, onvoText("Direct message", "رسالة خاصة"),
                tint = OnvoTheme.colors.onSurface, modifier = Modifier.size(20.dp))
        }
        androidx.compose.material3.IconButton(
            onClick = { onIntent(if (isSelf) ProfileContract.Intent.ComposeClicked else ProfileContract.Intent.ShareClicked) },
            modifier = Modifier.size(48.dp).background(OnvoTheme.colors.surface, shape),
        ) {
            Icon(if (isSelf) Icons.Filled.Edit else Icons.Filled.IosShare,
                if (isSelf) onvoText("Post", "منشور") else onvoText("Share profile", "مشاركة البروفايل"),
                tint = OnvoTheme.colors.onSurface, modifier = Modifier.size(20.dp))
        }
    }
}
