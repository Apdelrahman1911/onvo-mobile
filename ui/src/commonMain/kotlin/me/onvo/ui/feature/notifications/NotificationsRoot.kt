package me.onvo.ui.feature.notifications

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.onvo.presentation.feature.notifications.NotificationsContract
import me.onvo.presentation.feature.notifications.NotificationsViewModel
import me.onvo.ui.common.ObserveAsEvents
import me.onvo.ui.common.Refreshable
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.UserSkeletonRow
import me.onvo.ui.theme.OnvoTheme
import me.onvo.domain.repository.NotificationFilter
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import me.onvo.domain.feature.notifications.NotificationDestination

val LocalEnableAlerts = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
fun NotificationsRoot(
    onOpen: (NotificationDestination) -> Unit,
    viewModel: NotificationsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val actionError = onvoText("Couldn’t update notification.", "تعذّر تحديث الإشعار.")
    val muted = onvoText("Future alerts for this post are muted.", "تم كتم الإشعارات الجديدة لهذا المنشور.")
    val readError = onvoText("Couldn’t mark the notification as read. Try again.", "تعذّر تحديد الإشعار كمقروء. حاول مرة أخرى.")
    ObserveAsEvents(viewModel.effect) { effect ->
        when (effect) {
            is NotificationsContract.Effect.Open -> onOpen(effect.destination)
            NotificationsContract.Effect.ActionFailed -> scope.launch { snackbar.showSnackbar(actionError) }
            NotificationsContract.Effect.Muted -> scope.launch { snackbar.showSnackbar(muted) }
            NotificationsContract.Effect.ReadFailed -> scope.launch { snackbar.showSnackbar(readError) }
        }
    }
    val listState = rememberLazyListState()
    val enableAlerts = LocalEnableAlerts.current
    var requestRefresh by remember { mutableStateOf(0) }
    LaunchedEffect(state.filter) { listState.scrollToItem(0) }
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = Clock.System.now() } }
    val zone = TimeZone.currentSystemDefault()
    val today = now.toLocalDateTime(zone).date.toEpochDays()
    val groups = state.items.groupBy { n ->
        val age = today - n.updatedAt.toLocalDateTime(zone).date.toEpochDays()
        when { age <= 0 -> 0; age == 1L -> 1; else -> 2 }
    }
    Box(Modifier.fillMaxSize().background(OnvoTheme.colors.background)) {
        Refreshable(
            isRefreshing = state.isRefreshing,
            onRefresh = { requestRefresh++; viewModel.onIntent(NotificationsContract.Intent.Refresh) },
            state = rememberPullToRefreshState(), modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                if (enableAlerts != null) item(key = "__enable_alerts") {
                    TextButton(onClick = enableAlerts, modifier = Modifier.fillMaxWidth()) {
                        Text(onvoText("Enable push notifications", "تفعيل الإشعارات"))
                    }
                }
                item(key = "__requests") {
                    FollowRequests(requestRefresh, onOpen)
                }
                item(key = "__filters") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NotificationFilter.entries.forEach { filter ->
                            val active = state.filter == filter
                            Box(
                                Modifier.heightIn(min = 48.dp).selectable(selected = active, role = Role.Tab) {
                                    viewModel.onIntent(NotificationsContract.Intent.SelectFilter(filter))
                                },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(when (filter) {
                                    NotificationFilter.All -> onvoText("All", "الكل")
                                    NotificationFilter.Replies -> onvoText("Replies", "الردود")
                                    NotificationFilter.Likes -> onvoText("Likes", "الإعجابات")
                                    NotificationFilter.Follows -> onvoText("Follows", "المتابعات")
                                }, style = OnvoTheme.typography.labelLarge,
                                    color = if (active) OnvoTheme.colors.onFollowingContainer else OnvoTheme.colors.onSurfaceVariant,
                                    modifier = Modifier.background(if (active) OnvoTheme.colors.followingContainer else OnvoTheme.colors.surface, CircleShape)
                                        .padding(horizontal = 16.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
                if (state.isLoading && state.items.isEmpty()) {
                    items(6) { UserSkeletonRow() }
                } else if (state.items.isEmpty() && state.error == null) {
                    item { Box(Modifier.fillParentMaxSize()) { NotificationsEmptyState() } }
                } else {
                    groups.forEach { (bucket, rows) ->
                        item(key = "__date_$bucket") {
                            Text(when (bucket) {
                                0 -> onvoText("Today", "اليوم")
                                1 -> onvoText("Yesterday", "أمس")
                                else -> onvoText("Earlier", "سابقًا")
                            }, style = OnvoTheme.typography.titleSmall, color = OnvoTheme.colors.onSurface,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.md).semantics { heading() })
                        }
                        items(rows, key = { it.id }) { n ->
                            NotificationItem(n, onClick = { viewModel.onIntent(NotificationsContract.Intent.ItemClicked(n)) },
                                onRemove = { viewModel.onIntent(NotificationsContract.Intent.Remove(n.id)) },
                                onMute = if (n.destination is NotificationDestination.Post)
                                    ({ viewModel.onIntent(NotificationsContract.Intent.Mute(n.id)) }) else null,
                                onMarkRead = { viewModel.onIntent(NotificationsContract.Intent.MarkRead(n.id)) },
                                readPending = n.id in state.pendingReads, now = now)
                        }
                    }
                }
                if (state.error != null) item(key = "__retry") {
                    Column(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
                        Text(onvoText("Couldn’t load notifications. Try again.", "تعذّر تحميل الإشعارات. حاول مرة أخرى."),
                            color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodyMedium)
                        TextButton(onClick = { viewModel.onIntent(NotificationsContract.Intent.Retry) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(onvoText("Try again", "حاول مرة أخرى"), color = OnvoTheme.colors.accent)
                        }
                    }
                } else if (state.isLoadingMore) item(key = "__loading_more") {
                    Box(Modifier.fillMaxWidth().padding(OnvoTheme.spacing.lg), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = OnvoTheme.colors.accent, modifier = Modifier.size(24.dp))
                    }
                } else if (state.hasMore) item(key = "__load_more") {
                    TextButton(onClick = { viewModel.onIntent(NotificationsContract.Intent.LoadMore) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(onvoText("Load more notifications", "تحميل إشعارات أخرى"), color = OnvoTheme.colors.accent)
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/**
 * RN parity (`components/notifications/NotificationsList.jsx:51-66` + styles at 121-162):
 *
 * ```
 *   container        flex:1, centered, paddingHorizontal:40
 *   iconContainer    120×120 circle, bg rgba(white,0.1), border 1px rgba(white,0.15), mb 32
 *   emptyIcon        48×48, tinted white, opacity 0.8
 *   emptyTitle       24sp / 600 / white,        mb 12
 *   emptySubtitle    16sp / rgba(white,0.7) / lineHeight 22, centered, maxWidth 280
 * ```
 *
 * The ringtone glyph is optional — if `LocalNotificationIcons` is null or its
 * `emptyStateRingtone` is unset, the 120dp circle still renders (graceful fallback per
 * the task description: "a circle outline + the typography copy is acceptable").
 */
@Composable
private fun NotificationsEmptyState() {
    val icons = LocalNotificationIcons.current
    // RN renders these white in its dark-only UI; base them on onSurface so they also
    // read correctly in light theme (onSurface = white in dark, black in light).
    val onSurface = OnvoTheme.colors.onSurface
    val white10 = onSurface.copy(alpha = 0.1f)
    val white15 = onSurface.copy(alpha = 0.15f)
    val white70 = onSurface.copy(alpha = 0.7f)
    Box(Modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 280.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(white10)
                        .border(width = 1.dp, color = white15, shape = CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                icons?.emptyStateRingtone?.let { res ->
                    Image(
                        painter = painterResource(res),
                        contentDescription = null,
                        // Black bell glyph — tint muted so the empty-state icon is visible on the
                        // translucent circle instead of vanishing.
                        colorFilter =
                            androidx.compose.ui.graphics.ColorFilter
                                .tint(OnvoTheme.colors.onSurfaceVariant),
                        modifier = Modifier.size(48.dp),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
            Text(
                text = onvoText("No Notifications", "لا توجد إشعارات"),
                color = OnvoTheme.colors.onSurface,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                // M23: the empty-state title is this screen's heading (Notifications is a
                // top-level tab with no PagesHeader) — mark it for screen-reader navigation.
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = onvoText("You're all caught up! We'll notify you when something new happens.", "كل الإشعارات عندك محدثة. هنبلغك لما يكون فيه جديد."),
                color = white70,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
