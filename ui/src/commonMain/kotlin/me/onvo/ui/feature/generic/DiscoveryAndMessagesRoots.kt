@file:OptIn(ExperimentalMaterial3Api::class)

package me.onvo.ui.feature.generic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import me.onvo.presentation.feature.generic.isInboxRowReadable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.onvo.domain.feature.feed.PostCategory
import me.onvo.domain.feature.messaging.InboxTab
import me.onvo.platform.system.Clipboard
import me.onvo.platform.system.ShareSheet
import me.onvo.presentation.feature.generic.DiscoveryContract
import me.onvo.presentation.feature.generic.DiscoveryViewModel
import me.onvo.presentation.feature.generic.MessagesContract
import me.onvo.presentation.feature.generic.MessagesViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.Refreshable
import me.onvo.ui.common.onvoText
import me.onvo.ui.feature.messages.InboxMessageCard
import me.onvo.ui.feature.messages.ShareProfileTag
import me.onvo.ui.theme.OnvoTheme
import androidx.compose.material3.Icon
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import me.onvo.ui.common.threadUrl
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun DiscoveryRoot(
    onPostClicked: (String) -> Unit,
    onAuthorClicked: (String) -> Unit = {},
    onReportClicked: (String) -> Unit = {},
    onQuotePost: (String) -> Unit = {},
    viewModel: DiscoveryViewModel = koinViewModel(),
    shareSheet: ShareSheet = koinInject(),
    clipboard: Clipboard = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var repostPost by remember { mutableStateOf<me.onvo.domain.feature.feed.Post?>(null) }
    var interactionPost by remember { mutableStateOf<me.onvo.domain.feature.feed.Post?>(null) }
    val lazyListState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is DiscoveryContract.Effect.NavigateToPost -> onPostClicked(effect.postId)
        }
    }
    // Infinite-scroll trigger: when the last visible item is within 3 of the tail, request more.
    val nearTail by remember {
        derivedStateOf {
            val info = lazyListState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(nearTail, state.hasMore, state.isLoading, state.isLoadingMore) {
        if (nearTail && state.hasMore && !state.isLoading && !state.isLoadingMore) {
            viewModel.onIntent(DiscoveryContract.Intent.LoadMore)
        }
    }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        LaunchedEffect(state.activeTab) { lazyListState.scrollToItem(0) }
        CategoryPicker(state.activeTab) { viewModel.onIntent(DiscoveryContract.Intent.TabChanged(it)) }
        Refreshable(
            // RN parity (`PostsFetch` RefreshControl): pull down to reload the active category.
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.onIntent(DiscoveryContract.Intent.Refresh) },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.posts.isEmpty() ->
                    // Single scrollable item so the pull gesture works on the empty state too (RN wraps
                    // the FlatList incl. its empty component in the RefreshControl).
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                if (state.loadFailed) {
                                    TextButton(onClick = { viewModel.onIntent(DiscoveryContract.Intent.Refresh) }) {
                                        Text(onvoText("Try again", "حاول مرة أخرى"), color = OnvoTheme.colors.accent)
                                    }
                                } else Text(onvoText("No posts yet", "لا توجد منشورات بعد"), color = OnvoTheme.colors.onSurfaceVariant)
                            }
                        }
                    }
                else ->
                    LazyColumn(state = lazyListState, modifier = Modifier.fillMaxSize()) {
                        items(state.posts, key = { it.id }) { post ->
                            // Shared row: post + its inline replies (RN ThreadItem) with the connector;
                            // MovieCard/MusicCard/Drawing render via PostContentRender for any content type.
                            me.onvo.ui.feature.home.PostThreadColumn(
                                post = post,
                                onPostClick = { viewModel.onIntent(DiscoveryContract.Intent.PostClicked(it)) },
                                onAuthorClick = onAuthorClicked,
                                onLike = { viewModel.onIntent(DiscoveryContract.Intent.LikeToggled(it)) },
                                onBookmark = { viewModel.onIntent(DiscoveryContract.Intent.BookmarkToggled(it)) },
                                onReply = { viewModel.onIntent(DiscoveryContract.Intent.PostClicked(it)) },
                                onShare = { id -> scope.launch { shareSheet.shareUrl(threadUrl(state.posts.firstOrNull { it.id == id }?.threadId ?: id)) } },
                                // Keep repost and quote as separate explicit actions.
                                onRepostClick = { repostPost = it },
                                onReposterClick = onAuthorClicked,
                                onReport = { onReportClicked(it) },
                                onCopyLink = { id -> clipboard.copy(threadUrl(state.posts.firstOrNull { it.id == id }?.threadId ?: id)) },
                            )
                        }
                        if (state.isLoadingMore) {
                            item(key = "__discovery_append_loader__") {
                                Column(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.md), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
                                    CircularProgressIndicator(color = OnvoTheme.colors.onSurface)
                                    Text(onvoText("Loading more posts…", "جارٍ تحميل منشورات أخرى…"),
                                        color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
            }
        }
    }
    interactionPost?.let { post ->
        me.onvo.ui.feature.home.PostInteractionsSheet(post.id, startOnReposts = true, onDismiss = { interactionPost = null }, onUserClick = onAuthorClicked)
    }
    repostPost?.let { post ->
        me.onvo.ui.feature.home.RepostMenuSheet(
            isReposted = post.viewerActions.reposted,
            onRepostToggle = { viewModel.onIntent(DiscoveryContract.Intent.RepostToggled(post.id)) },
            onViewInteractions = { interactionPost = post },
            onReport = { onReportClicked(post.id) },
            onDismiss = { repostPost = null },
            onQuote = if (post.visibility == me.onvo.domain.feature.feed.PostVisibility.Public) ({ onQuotePost(post.id) }) else null,
            canRepost = post.visibility == me.onvo.domain.feature.feed.PostVisibility.Public,
        )
    }

}

/**
 * RN parity: `screens/tabs/MessagesScreen.jsx` + `components/inbox/MessagesBody.jsx`.
 *
 * Renders the three-tab inbox surface (Inbox / Archive / Sent) over a list of
 * post-style message cards. There is NO chat-thread viewer in RN — tapping a
 * row opens the SendBox composer for the recipient (see [OnvoNavHost]).
 *
 * Empty state mirrors RN's `MessagesBody.jsx:118` — a centred
 * "Share your profile" card with a single Share button.
 */
@Composable
fun MessagesRoot(
    onConversationClicked: (String) -> Unit,
    onAnswerMessage: (String) -> Unit = onConversationClicked,
    onProfileClicked: (String) -> Unit = {},
    onUpgradeClicked: () -> Unit = {},
    onShareProfileClicked: () -> Unit = {},
    onInboxRulesClicked: () -> Unit = {},
    // RN `PostQoute` taps through to the quoted message's thread (PostDetails); receives its id.
    onOpenThread: (String) -> Unit = {},
    onSentAnswer: (String) -> Unit = onOpenThread,
    onReportQuestion: (String) -> Unit = {},
    viewModel: MessagesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val interactions = org.koin.compose.koinInject<me.onvo.domain.feature.feed.PostInteractionStore>()
    val lazyListState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is MessagesContract.Effect.NavigateToConversation -> onConversationClicked(effect.userId)
            is MessagesContract.Effect.NavigateToProfile -> onProfileClicked(effect.userId)
        }
    }
    LaunchedEffect(state.activeTab) { lazyListState.scrollToItem(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, lazyListState, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                snapshotFlow {
                    if (state.isLoading || state.isRefreshing || state.activeTab == InboxTab.Sent) emptySet<String>()
                    else {
                        val info = lazyListState.layoutInfo
                        val unreadIds = state.conversations.filter { it.unreadCount > 0 }.map { it.id }.toSet()
                        info.visibleItemsInfo.mapNotNull { item ->
                            val id = item.key as? String
                            id?.takeIf { it in unreadIds && isInboxRowReadable(item.offset, item.size, info.viewportStartOffset, info.viewportEndOffset) }
                        }.toSet()
                    }
                }.collect { viewModel.onIntent(MessagesContract.Intent.MessagesVisible(it)) }
            } finally {
                viewModel.onIntent(MessagesContract.Intent.MessagesVisible(emptySet()))
            }
        }
    }
    // Infinite-scroll trigger (RN `MessagesBody` onEndReached): paginate near the tail.
    val nearTail by remember {
        derivedStateOf {
            val info = lazyListState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 3
        }
    }
    LaunchedEffect(nearTail, state.hasMore, state.isLoading, state.isLoadingMore, state.isRefreshing, state.errorMessage) {
        if (nearTail && state.hasMore && !state.isLoading && !state.isLoadingMore && !state.isRefreshing && state.errorMessage == null) {
            viewModel.onIntent(MessagesContract.Intent.LoadMore)
        }
    }
    Column(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        // RN parity (`MessagesScreen.jsx`): the tab strip is fixed at the top. The InboxPromo banner
        // is deliberately NOT here — RN passes it as the inbox FlatList's `ListHeaderComponent`, so it
        // scrolls WITH the messages instead of permanently occupying screen space. It's added as the
        // first list item below, only on the Inbox tab.
        val loadedUnread = state.conversations.count { it.unreadCount > 0 }
        val unreadBadge = if (loadedUnread > 99) "99+" else "$loadedUnread${if (state.hasMore) "+" else ""}"
        PrimaryTabRow(
            selectedTabIndex = state.activeTab.ordinal,
            containerColor = OnvoTheme.colors.background,
            contentColor = OnvoTheme.colors.onSurface,
        ) {
            InboxTab.entries.forEach { tab ->
                Tab(
                    selected = state.activeTab == tab,
                    onClick = { viewModel.onIntent(MessagesContract.Intent.TabChanged(tab)) },
                    selectedContentColor = OnvoTheme.colors.onSurface,
                    unselectedContentColor = OnvoTheme.colors.onSurfaceVariant,
                    modifier = Modifier.heightIn(min = 48.dp),
                    text = {
                        val label = when (tab) {
                            InboxTab.Inbox -> onvoText("Inbox", "الوارد")
                            InboxTab.Archive -> onvoText("Archive", "الأرشيف")
                            InboxTab.Sent -> onvoText("Sent", "المرسلة")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = OnvoTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false))
                            if (tab == InboxTab.Inbox && state.activeTab == tab && loadedUnread > 0) {
                                val countLabel = onvoText("$unreadBadge unread messages", "$unreadBadge رسائل غير مقروءة")
                                Text(unreadBadge, style = OnvoTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                                    modifier = Modifier.semantics { contentDescription = countLabel })
                            }
                        }
                    },
                )
            }
        }
        Refreshable(
            // RN parity (`MessagesBody` RefreshControl): pull down to reload the active inbox tab.
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.onIntent(MessagesContract.Intent.Refresh) },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                // Distinguish a failed fetch (error + retry) from a genuinely empty inbox (Share card).
                state.errorMessage != null && state.conversations.isEmpty() ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Column(
                                Modifier.fillParentMaxSize().padding(OnvoTheme.spacing.xxl),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(onvoText("Couldn’t load messages. Try again.", "تعذّر تحميل الرسائل. حاول مرة أخرى."), style = OnvoTheme.typography.bodyLarge, color = OnvoTheme.colors.onSurface)
                                Spacer(Modifier.height(OnvoTheme.spacing.sm))
                                TextButton(onClick = { viewModel.onIntent(MessagesContract.Intent.Retry) }) {
                                    Text(onvoText("Try again", "حاول مرة أخرى"), color = OnvoTheme.colors.accent, style = OnvoTheme.typography.button)
                                }
                            }
                        }
                    }
                // Single scrollable item so pull-to-refresh works on the empty inbox too.
                state.conversations.isEmpty() ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                if (state.activeTab == InboxTab.Inbox) ShareProfileTag(onShareClicked = onShareProfileClicked)
                                else Text(
                                    if (state.activeTab == InboxTab.Sent) onvoText("No sent messages yet", "لا توجد رسائل مرسلة بعد")
                                    else onvoText("No archived messages", "لا توجد رسائل مؤرشفة"),
                                    style = OnvoTheme.typography.bodyLarge, color = OnvoTheme.colors.onSurfaceVariant,
                                    modifier = Modifier.padding(OnvoTheme.spacing.xxl),
                                )
                            }
                        }
                    }
                else ->
                    LazyColumn(state = lazyListState, modifier = Modifier.fillMaxSize()) {
                        // RN parity (`MessagesScreen.jsx:55`): InboxPromo is the inbox FlatList's
                        // ListHeaderComponent — it scrolls WITH the list and shows only on the Inbox
                        // tab (Archive/Sent pass no header). Variant is chosen by `subscription.plus`
                        // + rules count, wired from MessagesViewModel's Billing/Settings repos.
                        if (state.activeTab == InboxTab.Inbox) {
                            item(key = "__inbox_promo__") {
                                InboxPromo(
                                    isPlus = state.isPlus,
                                    rulesCount = state.rulesCount,
                                    onUpgradeClicked = onUpgradeClicked,
                                    // Both "Edit rules" and "Set up rules" open the Inbox Rules screen.
                                    onEditRulesClicked = onInboxRulesClicked,
                                    onCreateRulesClicked = onInboxRulesClicked,
                                )
                            }
                        }
                        items(state.conversations, key = { it.id }) { conv ->
                            val open: () -> Unit = {
                                if (state.activeTab != InboxTab.Sent) {
                                    interactions.seed(listOf(conv.asComposeContext()))
                                    onAnswerMessage(conv.lastMessage?.id ?: conv.id)
                                } else if (conv.sentPostId != null) {
                                    conv.sentPostId?.let(onSentAnswer)
                                } else if (conv.otherUserId.isNotBlank()) {
                                    onProfileClicked(conv.otherUserId)
                                }
                            }
                            InboxMessageCard(
                                conv = conv,
                                onClick = open,
                                onReplyClicked = open,
                                isPlus = state.isPlus,
                                onChanged = { viewModel.onIntent(MessagesContract.Intent.Refresh) },
                                onReport = { onReportQuestion(conv.id) },
                                // Tapping the avatar or the name opens the sender's profile (RN handleProfilePress) —
                                // suppressed for anonymous senders (no real profile).
                                onProfileClicked = {
                                    if (!conv.isAnonymous && conv.otherUserId.isNotBlank()) {
                                        viewModel.onIntent(MessagesContract.Intent.ProfileClicked(conv.otherUserId))
                                    }
                                },
                                // RN `PostQoute` onPress → open the quoted message's thread (PostDetails).
                                onQuoteClicked = onOpenThread,
                                // RN: Sent tab hides the action row. Inbox/Archive show it.
                                showReplyAction = state.activeTab != InboxTab.Sent,
                                onUpgradeClicked = onUpgradeClicked,
                            )
                        }
                        if (state.errorMessage != null) item(key = "__inbox_retry__") {
                            Column(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(onvoText("Couldn’t load messages. Try again.", "تعذّر تحميل الرسائل. حاول مرة أخرى."),
                                    color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodyMedium)
                                TextButton(onClick = { viewModel.onIntent(MessagesContract.Intent.Retry) }) {
                                    Text(onvoText("Try again", "حاول مرة أخرى"), color = OnvoTheme.colors.accent)
                                }
                            }
                        }
                        if (state.isLoadingMore) {
                            item(key = "__inbox_append_loader__") {
                                Column(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.md), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
                                    CircularProgressIndicator(color = OnvoTheme.colors.onSurface)
                                    Text(onvoText("Loading more messages…", "جارٍ تحميل رسائل أخرى…"),
                                        color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun CategoryPicker(active: PostCategory, select: (PostCategory) -> Unit) {
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PostCategory.featured.chunked(2)) { categories ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { category ->
                    val name = categoryTitle(category)
                    val icon = when (category) {
                        PostCategory.Technology -> Icons.Outlined.Memory
                        PostCategory.Business -> Icons.Outlined.ShowChart
                        PostCategory.Health -> Icons.Outlined.FavoriteBorder
                        PostCategory.Entertainment -> Icons.Outlined.Movie
                        PostCategory.Sports -> Icons.Outlined.SportsSoccer
                        PostCategory.Food -> Icons.Outlined.Restaurant
                        PostCategory.Education -> Icons.Outlined.School
                        PostCategory.Science -> Icons.Outlined.Science
                        PostCategory.Arts -> Icons.Outlined.Palette
                        PostCategory.Travel -> Icons.Outlined.Flight
                        PostCategory.Gaming -> Icons.Outlined.SportsEsports
                        PostCategory.Lifestyle -> Icons.Outlined.Spa
                    }
                    val selected = category == active
                    Row(Modifier.width(164.dp).heightIn(min = 50.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (selected) OnvoTheme.colors.followingContainer else OnvoTheme.colors.surface)
                        .selectable(selected, role = Role.Tab) { select(category) }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(icon, null, tint = if (selected) OnvoTheme.colors.onFollowingContainer else OnvoTheme.colors.accent,
                            modifier = Modifier.size(20.dp))
                        Text(name, style = OnvoTheme.typography.labelLarge,
                            color = if (selected) OnvoTheme.colors.onFollowingContainer else OnvoTheme.colors.onSurface)
                    }
                }
            }
        }
    }
}

/** Private inbox context is seeded only for the selected composer, never published as a feed root. */
internal fun me.onvo.domain.feature.messaging.Conversation.asComposeContext(): me.onvo.domain.feature.feed.Post {
    val snippet = lastMessage
    return me.onvo.domain.feature.feed.Post(
        id = snippet?.id ?: id, authorId = otherUserId, authorUsername = otherUsername,
        authorFullname = otherFullName, authorAvatarUrl = otherAvatarUrl, authorIsVerified = otherIsVerified,
        createdAt = snippet?.createdAt ?: updatedAt,
        content = snippet?.content ?: me.onvo.domain.feature.feed.PostContent.Text(snippet?.text.orEmpty()),
        replyToId = null, originalPostId = null,
        engagement = me.onvo.domain.feature.feed.PostEngagement(0, 0, 0, 0, 0),
        viewerActions = me.onvo.domain.feature.feed.ViewerActions(false, false, false, false),
        isAnonymous = isAnonymous, flagged = flagged, flaggedReason = flaggedReason,
        visibility = me.onvo.domain.feature.feed.PostVisibility.Private, isRoot = false,
    )
}


@Composable
internal fun categoryTitle(category: PostCategory): String = when (category) {
    PostCategory.Technology -> onvoText("Technology", "التقنية")
    PostCategory.Business -> onvoText("Business & finance", "الأعمال والمال")
    PostCategory.Health -> onvoText("Health", "الصحة")
    PostCategory.Entertainment -> onvoText("Entertainment", "الترفيه")
    PostCategory.Sports -> onvoText("Sports", "الرياضة")
    PostCategory.Food -> onvoText("Food", "الطعام")
    PostCategory.Education -> onvoText("Education", "التعليم")
    PostCategory.Science -> onvoText("Science", "العلوم")
    PostCategory.Arts -> onvoText("Arts & design", "الفن والتصميم")
    PostCategory.Travel -> onvoText("Travel", "السفر")
    PostCategory.Gaming -> onvoText("Gaming", "الألعاب")
    PostCategory.Lifestyle -> onvoText("Lifestyle", "أسلوب الحياة")
}
