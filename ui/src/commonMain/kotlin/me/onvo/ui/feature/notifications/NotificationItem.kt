package me.onvo.ui.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.time.Instant
import me.onvo.domain.feature.notifications.AppNotification
import me.onvo.domain.feature.notifications.NotificationKind
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.contentCard
import org.jetbrains.compose.resources.DrawableResource

// Asset provider remains compatible with the app shell.
data class NotificationIcons(
    val newFollower: DrawableResource,
    val intoUser: DrawableResource,
    val emptyStateRingtone: DrawableResource? = null,
)
val LocalNotificationIcons = staticCompositionLocalOf<NotificationIcons?> { null }

@Composable
fun NotificationItem(
    notification: AppNotification,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onMarkRead: () -> Unit = {},
    readPending: Boolean = false,
    now: Instant = kotlin.time.Clock.System.now(),
    onRemove: (() -> Unit)? = null,
    onMute: (() -> Unit)? = null,
) {
    val unreadLabel = onvoText("Unread", "غير مقروء")
    val available = notification.destination != null
    val knownActor = notification.actorName?.takeIf { it.isNotBlank() }
        ?: notification.actorUsername?.takeIf { it.isNotBlank() }
    val actor = knownActor ?: onvoText("Someone", "شخص ما")
    val others = (notification.actorCount - 1).coerceAtLeast(0)
    val actors = when {
        others == 0 -> actor
        knownActor == null -> onvoText("${notification.actorCount} people", "${notification.actorCount} أشخاص")
        else -> onvoText("$actor and $others others", "$actor و$others آخرون")
    }
    val action = when (notification.kind) {
        NotificationKind.NewFollower -> onvoText("started following you", "بدأ بمتابعتك")
        NotificationKind.PostLike -> onvoText("liked your post", "أعجب بمنشورك")
        NotificationKind.PostReply -> onvoText("replied to your post", "رد على منشورك")
        NotificationKind.Repost -> onvoText("reposted your post", "أعاد نشر منشورك")
        NotificationKind.Bookmark -> onvoText("saved your post", "حفظ منشورك")
        NotificationKind.StoryLike -> onvoText("liked your story", "أعجب بقصتك")
        NotificationKind.StoryReply -> onvoText("commented on your story", "علّق على قصتك")
        NotificationKind.StoryView -> onvoText("viewed your story", "شاهد قصتك")
        NotificationKind.MessageReceived -> onvoText("sent you a message", "أرسل إليك رسالة")
        NotificationKind.MentionInPost, NotificationKind.MentionInStory -> onvoText("mentioned you", "أشار إليك")
        NotificationKind.Recommendation -> onvoText("shared an update", "شارك تحديثًا")
        NotificationKind.System -> onvoText("New notification", "إشعار جديد")
    }
    val icon = when (notification.kind) {
        NotificationKind.NewFollower -> Icons.Outlined.PersonAdd
        NotificationKind.PostLike, NotificationKind.StoryLike -> Icons.Outlined.FavoriteBorder
        NotificationKind.PostReply, NotificationKind.StoryReply -> Icons.Outlined.ChatBubbleOutline
        NotificationKind.Repost -> Icons.Outlined.Repeat
        NotificationKind.Bookmark -> Icons.Outlined.BookmarkBorder
        NotificationKind.StoryView -> Icons.Outlined.Visibility
        NotificationKind.MessageReceived -> Icons.Outlined.MailOutline
        else -> Icons.Outlined.NotificationsNone
    }
    Row(
        modifier.fillMaxWidth().contentCard()
            .then(if (notification.isRead) Modifier else Modifier.background(OnvoTheme.colors.accent.copy(alpha = .075f)))
            .then(if (available) Modifier.clickable(role = Role.Button, onClickLabel = onvoText("Open notification", "فتح الإشعار"), onClick = onClick) else Modifier)
            .semantics { if (!notification.isRead) stateDescription = unreadLabel }
            .padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(52.dp)) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(OnvoTheme.colors.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PersonOutline, contentDescription = null, tint = OnvoTheme.colors.onSurfaceVariant, modifier = Modifier.size(26.dp))
                notification.actorAvatarUrl?.takeIf { it.isNotBlank() }?.let {
                    AsyncImage(it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Box(Modifier.align(Alignment.BottomEnd).size(23.dp).clip(CircleShape)
                .background(OnvoTheme.colors.followingContainer).border(2.dp, OnvoTheme.colors.surface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = OnvoTheme.colors.onFollowingContainer, modifier = Modifier.size(13.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(buildAnnotatedString {
                if (notification.kind != NotificationKind.System) {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(actors) }
                    append(" ")
                }
                append(action)
            }, style = OnvoTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = OnvoTheme.colors.onSurface)
            if (available && notification.body.isNotBlank()) {
                Text(notification.body, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = OnvoTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                    color = OnvoTheme.colors.onSurfaceVariant)
            }
            Text(notificationTime(notification.updatedAt, now), style = OnvoTheme.typography.bodySmall,
                color = if (notification.isRead) OnvoTheme.colors.onSurfaceVariant else OnvoTheme.colors.accent)
            if (!available) {
                Text(onvoText("This content is no longer available.", "هذا المحتوى لم يعد متاحًا."),
                    style = OnvoTheme.typography.bodySmall, color = OnvoTheme.colors.onSurfaceVariant)
                if (!notification.isRead) TextButton(onClick = onMarkRead, enabled = !readPending, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(onvoText("Mark as read", "تحديد كمقروء"), color = OnvoTheme.colors.accent)
                }
            }
        }
        Box {
            if (onRemove != null) {
                var menu by remember(notification.id) { mutableStateOf(false) }
                IconButton({ menu = true }) {
                    Icon(Icons.Outlined.MoreHoriz, onvoText("Actions", "خيارات"), tint = OnvoTheme.colors.onSurfaceVariant)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (!notification.isRead && available) DropdownMenuItem(
                        text = { Text(onvoText("Mark as read", "تحديد كمقروء")) }, onClick = { menu = false; onMarkRead() })
                    if (onMute != null) DropdownMenuItem(
                        text = { Text(onvoText("Mute this post", "كتم المنشور")) }, onClick = { menu = false; onMute() })
                    DropdownMenuItem(text = { Text(onvoText("Remove notification", "حذف الإشعار")) },
                        onClick = { menu = false; onRemove() })
                }
            }
            if (!notification.isRead) Box(Modifier.align(Alignment.TopEnd).size(7.dp).clip(CircleShape).background(OnvoTheme.colors.accent))
        }
    }
}

@Composable
private fun notificationTime(time: Instant, now: Instant): String {
    val seconds = (now - time).inWholeSeconds.coerceAtLeast(0)
    return when {
        seconds < 60 -> onvoText("Just now", "الآن")
        seconds < 3600 -> onvoText("${seconds / 60}m", "منذ ${seconds / 60} د")
        seconds < 86400 -> onvoText("${seconds / 3600}h", "منذ ${seconds / 3600} س")
        else -> onvoText("${seconds / 86400}d", "منذ ${seconds / 86400} ي")
    }
}
