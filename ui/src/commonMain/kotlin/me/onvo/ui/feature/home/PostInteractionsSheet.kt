package me.onvo.ui.feature.home

import me.onvo.ui.common.onvoText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.onvo.core.error.AppError
import me.onvo.core.result.AppResult
import me.onvo.core.result.onFailure
import me.onvo.core.result.onSuccess
import me.onvo.domain.common.PageCursor
import me.onvo.domain.common.PagedResult
import me.onvo.domain.feature.profile.User
import me.onvo.domain.repository.FeedRepository
import me.onvo.domain.repository.UserRepository
import me.onvo.ui.common.UserRow
import me.onvo.ui.theme.OnvoTheme
import org.koin.compose.koinInject

/**
 * "View interactions" sheet (RN `components/draggable-menus/PostsInteraction.jsx`): a bottom sheet
 * with two tabs — Likes (`GET /v2/posts/{messageId}/likes`) and Reposts (`GET /v2/posts/{threadId}/reposts`).
 * Each tab is a paginated user list with a Follow/Following toggle. Opens on the Reposts tab when
 * launched from the repost menu ([startOnReposts]).
 *
 * Self-contained (injects the repositories) so it can be dropped into Home OR Profile as local sheet
 * state without threading a dedicated ViewModel through either contract.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostInteractionsSheet(
    postId: String,
    startOnReposts: Boolean,
    onDismiss: () -> Unit,
    onUserClick: (String) -> Unit,
    feedRepository: FeedRepository = koinInject(),
    userRepository: UserRepository = koinInject(),
) {
    val sheetState = rememberModalBottomSheetState()
    var tab by remember { mutableStateOf(if (startOnReposts) 1 else 0) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // RN parity (`contexts/BottomSheet.js:259-261`): bottom sheets use `colors.background` (#000).
        containerColor = OnvoTheme.colors.background,
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth()) {
                InteractionTab("Likes", selected = tab == 0, modifier = Modifier.weight(1f)) { tab = 0 }
                InteractionTab("Reposts", selected = tab == 1, modifier = Modifier.weight(1f)) { tab = 1 }
            }
            HorizontalDivider(color = OnvoTheme.colors.border)
            // Reload the list when the tab flips (key resets the list's remembered paging state).
            androidx.compose.runtime.key(tab) {
                InteractionUserList(
                    loader = { cursor ->
                        if (tab == 0) {
                            feedRepository.fetchPostLikers(postId, cursor)
                        } else {
                            // Reposters are keyed by the MESSAGE id (Post.id), same as likers — NOT the
                            // post/thread id. onvo-new-api `GET /v3/posts/:id/reposters` expects the message id.
                            feedRepository.fetchReposters(postId, cursor)
                        }
                    },
                    userRepository = userRepository,
                    onUserClick = onUserClick,
                )
            }
        }
    }
}

@Composable
private fun InteractionTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = OnvoTheme.spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = OnvoTheme.typography.labelLarge,
            // RN: the active tab label + indicator are white (mainColor), not the accent.
            color = if (selected) OnvoTheme.colors.onSurface else OnvoTheme.colors.onSurfaceVariant,
        )
        if (selected) {
            Box(
                Modifier
                    .padding(top = OnvoTheme.spacing.xs)
                    .width(40.dp)
                    .height(2.dp)
                    .background(OnvoTheme.colors.onSurface),
            )
        }
    }
}

@Composable
private fun InteractionUserList(
    loader: suspend (PageCursor) -> AppResult<PagedResult<User>, AppError>,
    userRepository: UserRepository,
    onUserClick: (String) -> Unit,
) {
    var users by remember { mutableStateOf<List<User>>(emptyList()) }
    var cursor by remember { mutableStateOf<PageCursor>(PageCursor.FirstPage) }
    var hasMore by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var loadedOnce by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        loading = true
        loadError = false
        loader(PageCursor.FirstPage)
            .onSuccess { page ->
                // Dedupe by id (load-more does too): duplicate keys crash the keyed user list.
                users = page.items.distinctBy { it.id }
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
            loader(cursor).onSuccess { page ->
                val merged = (users + page.items).distinctBy { it.id }
                val grew = merged.size > users.size
                users = merged
                cursor = page.nextCursor ?: cursor
                hasMore = page.hasMore && grew
            }
            loading = false
        }
    }

    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 480.dp)) {
        items(users, key = { it.id }) { user ->
            UserRow(
                user = user,
                onClick = { onUserClick(user.id) },
                trailing = { FollowToggleButton(user, userRepository) },
            )
        }
        if (loading) {
            item(key = "__interactions_loader__") {
                Box(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = OnvoTheme.colors.onSurface)
                }
            }
        } else if (users.isEmpty() && loadedOnce) {
            item(key = "__interactions_empty__") {
                Box(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.xxl), contentAlignment = Alignment.Center) {
                    // Distinguish a load failure from a genuinely-empty list.
                    Text(
                        if (loadError) "Couldn't load — try again" else "No one yet",
                        color = OnvoTheme.colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun FollowToggleButton(
    user: User,
    userRepository: UserRepository,
) {
    var following by remember(user.id, user.isFollowing) { mutableStateOf(user.isFollowing) }
    var requested by remember(user.id, user.followRequested) { mutableStateOf(user.followRequested) }
    val scope = rememberCoroutineScope()
    val interactions = koinInject<me.onvo.domain.feature.feed.PostInteractionStore>()
    var pending by remember(user.id) { mutableStateOf(false) }
    val colors = OnvoTheme.colors
    OutlinedButton(
        enabled = !pending,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (following) colors.followingContainer else Color.Transparent,
            disabledContainerColor = if (following) colors.followingContainer else Color.Transparent,
        ),
        border = if (following) BorderStroke(1.dp, colors.followingContainer) else ButtonDefaults.outlinedButtonBorder(enabled = !pending),
        onClick = {
            if (pending) return@OutlinedButton
            pending = true
            val next = !following && !requested
            scope.launch {
                val result = if (next) userRepository.follow(user.id) else userRepository.unfollow(user.id)
                if (result is AppResult.Success) {
                    following = result.value.following
                    requested = result.value.requested
                    interactions.relationshipsChanged()
                }
                pending = false
            }
        },
        shape = RoundedCornerShape(50),
    ) {
        Text(
            when {
                requested -> onvoText("Requested", "تم الطلب")
                following -> onvoText("Following", "تتابعه")
                else -> onvoText("Follow", "متابعة")
            },
            color = if (following) colors.onFollowingContainer else colors.accent,
            style = OnvoTheme.typography.labelMedium,
        )
    }
}
