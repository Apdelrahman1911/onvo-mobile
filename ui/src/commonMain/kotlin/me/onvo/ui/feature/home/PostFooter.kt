package me.onvo.ui.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.onvo.domain.feature.feed.Post
import me.onvo.ui.common.onvoText
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

data class PostReplyExpansion(val count: Int, val expanded: Boolean, val onToggle: () -> Unit)

/** Original ONVO assets with equal touch targets that fit the indented phone thread rail. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PostFooter(
    post: Post,
    onLikeToggle: () -> Unit,
    onBookmarkToggle: () -> Unit,
    onReplyClick: () -> Unit = {},
    onRepostClick: () -> Unit = {},
    onShareClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    showRepost: Boolean = true,
    showShare: Boolean = true,
    spread: Boolean = false,
    replyExpansion: PostReplyExpansion? = null,
) {
    val counts = post.engagement
    val actions = post.viewerActions
    val icons = LocalPostFooterIcons.current
    val tint = OnvoTheme.colors.onSurfaceVariant
    val likeScale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 4.dp)) {
        // Feed roots retain their established distribution even when callers omit `spread`.
        val compactComment = !post.isRoot && !spread
        val slots = 3 + (if (showRepost) 1 else 0) + (if (showShare) 1 else 0) + 1
        val hasViewCount = post.isRoot && counts.viewCount > 0
        val inlineViews = hasViewCount && maxWidth >= (slots * 48).dp
        // Four controls share one row whenever every action can retain a 48dp target.
        val inlineExpansion = replyExpansion != null && maxWidth >= 192.dp && !showRepost && !showShare
        val expansionWidth = (maxWidth - 144.dp).coerceIn(48.dp, 128.dp)
        Column {
        val renderActions: @Composable (Modifier) -> Unit = { actionModifier ->
            FooterAction(icons?.reply, Icons.AutoMirrored.Filled.Reply, counts.replyCount, tint, onReplyClick,
                onvoText("Reply", "رد"), actionModifier)
            if (showRepost) FooterAction(icons?.repost, Icons.Filled.Repeat, counts.repostCount,
                if (actions.reposted) OnvoTheme.colors.warning else tint, onRepostClick, onvoText("Repost options", "خيارات إعادة النشر"), actionModifier)
            FooterAction(if (actions.liked) icons?.likeFilled else icons?.like, if (actions.liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                counts.likeCount, if (actions.liked) Color(0xFFF43F5E) else tint,
                onClick = {
                    scope.launch { likeScale.snapTo(1f); likeScale.animateTo(1.2f, tween(100)); likeScale.animateTo(1f, tween(100)) }
                    onLikeToggle()
                }, label = onvoText("Like", "إعجاب"), modifier = actionModifier,
                state = if (actions.liked) onvoText("Liked", "تم الإعجاب") else null, scale = likeScale.value)
            if (inlineViews) ViewCount(counts.viewCount, actionModifier.heightIn(min = 48.dp))
            if (showShare) FooterAction(icons?.share, Icons.Filled.Share, null, tint, onShareClick, onvoText("Share", "مشاركة"), actionModifier)
            FooterAction(if (actions.bookmarked) icons?.bookmarkFilled else icons?.bookmark,
                if (actions.bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, null,
                if (actions.bookmarked) OnvoTheme.colors.accent else tint, onBookmarkToggle,
                onvoText("Bookmark", "حفظ"), actionModifier,
                state = if (actions.bookmarked) onvoText("Bookmarked", "محفوظ") else null)
            if (inlineExpansion) RepliesExpansionAction(replyExpansion!!, Modifier.width(expansionWidth))
        }
        if (compactComment) {
            // Natural layout direction puts the group at the right in Arabic and left in English.
            // Wrapping protects targets when indentation or font scaling leaves too little width.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                renderActions(Modifier.widthIn(min = 48.dp))
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                renderActions(Modifier.weight(1f))
            }
        }
        if (replyExpansion != null && !inlineExpansion) RepliesExpansionAction(replyExpansion,
            if (compactComment) Modifier.widthIn(min = 48.dp, max = 128.dp) else Modifier.fillMaxWidth())
        if (hasViewCount && !inlineViews) ViewCount(counts.viewCount, Modifier.padding(vertical = 2.dp))
        }

    }
}

@Composable
private fun RepliesExpansionAction(expansion: PostReplyExpansion, modifier: Modifier) {
    val label = if (expansion.expanded) onvoText("Hide replies", "إخفاء الردود")
        else onvoText("Show replies (${expansion.count})", "عرض الردود (${expansion.count})")
    val expansionState = if (expansion.expanded) onvoText("Expanded", "موسّع") else onvoText("Collapsed", "مطوي")
    val rotation by animateFloatAsState(if (expansion.expanded) 180f else 0f, tween(180), label = "Replies chevron")
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier) {
        val text = when {
            maxWidth >= 100.dp * fontScale -> if (expansion.expanded) onvoText("Hide replies", "إخفاء الردود") else onvoText("Show replies", "عرض الردود")
            maxWidth >= 66.dp * fontScale -> if (expansion.expanded) onvoText("Hide", "إخفاء") else onvoText("Show", "عرض")
            else -> compactCount(expansion.count)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = label, onClick = expansion.onToggle)
            .semantics {
                contentDescription = label
                stateDescription = expansionState
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Filled.ExpandMore, null, tint = OnvoTheme.colors.accent,
                modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation })
            Spacer(Modifier.width(4.dp))
            Text(text, color = OnvoTheme.colors.accent, style = OnvoTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun ViewCount(count: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(Icons.Filled.BarChart, onvoText("Views", "مشاهدات"), tint = OnvoTheme.colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text(compactCount(count), color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodySmall)
    }
}

@Composable
private fun FooterAction(
    icon: DrawableResource?, fallback: ImageVector, count: Int?, tint: Color,
    onClick: () -> Unit, label: String, modifier: Modifier, state: String? = null, scale: Float = 1f,
) {
    Row(modifier.heightIn(min = 48.dp).clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
        .then(if (state == null) Modifier else Modifier.semantics { stateDescription = state }),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        val iconModifier = Modifier.size(18.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        if (icon != null) Image(painterResource(icon), contentDescription = null, colorFilter = ColorFilter.tint(tint), modifier = iconModifier)
        else Icon(fallback, contentDescription = null, tint = tint, modifier = iconModifier)
        if (count != null && count > 0) {
            Spacer(Modifier.width(3.dp))
            Text(compactCount(count), style = OnvoTheme.typography.bodySmall, color = tint, maxLines = 1)
        }
    }
}

private fun compactCount(count: Int): String = when {
    count >= 1_000_000 -> "${count / 1_000_000}.${count / 100_000 % 10}M"
    count >= 1000 -> "${count / 1000}.${count / 100 % 10}K"
    else -> count.toString()
}
