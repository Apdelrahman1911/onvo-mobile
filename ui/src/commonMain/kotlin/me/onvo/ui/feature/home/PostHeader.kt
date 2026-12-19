package me.onvo.ui.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.ui.common.onvoText
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.onvo.domain.feature.feed.Post
import me.onvo.ui.common.relativeTime
import me.onvo.ui.theme.OnvoTheme

/**
 * Centres the header text GLYPHS within their line box. The header Row is already `CenterVertically`,
 * but the default proportional leading puts a 15sp name's extra line-height mostly BELOW the glyph, so
 * the visible text rendered toward the TOP of the 44dp avatar (the Task 22 report). Centring the glyph
 * inside its box lands the name on the avatar's true vertical centre.
 */
private val GlyphCenter =
    LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)

/** RN `components/posts/PostHeader.jsx` — avatar + name/handle + time + ⋯ menu. */
internal val PostAvatarSize = 38.dp

@Composable
fun PostHeader(
    post: Post,
    onAuthorClick: () -> Unit,
    modifier: Modifier = Modifier,
    onReportClicked: (() -> Unit)? = null,
    onMuteAuthorClicked: (() -> Unit)? = null,
    onCopyLinkClicked: (() -> Unit)? = null,
    onAudienceClicked: (() -> Unit)? = null,
    onQuoteClicked: (() -> Unit)? = null,
    onParentClicked: (() -> Unit)? = null,
    supportingContent: (@Composable () -> Unit)? = null,
) {
    // RN parity: anonymous posts render as "ONVO Guest" / "@anon_user" and the
    // author is NOT tappable (there is no profile for a guest). See `Reply.jsx:145`,
    // `PostsDetailsFooter.jsx:32-33`.
    val isAnon = post.isAnonymous
    val displayName =
        if (isAnon) {
            "ONVO Guest"
        } else {
            post.authorFullname?.takeIf { it.isNotBlank() } ?: post.authorUsername
        }
    val handle = post.authorUsername.takeUnless { isAnon || it.isBlank() }
    // M21: the avatar + name + handle share this click modifier. Label it so the tappable
    // avatar (whose AsyncImage has no contentDescription) is announced as a named button
    // rather than an unlabeled clickable image.
    val authorClick =
        if (isAnon || post.authorId.isBlank() || post.authorId == "guest") {
            Modifier
        } else {
            Modifier.clickable(onClickLabel = onvoText("Open profile", "فتح الملف الشخصي"), role = Role.Button, onClick = onAuthorClick)
        }
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
    ) {
        Box(
            Modifier
                .align(Alignment.Top)
                .size(PostAvatarSize)
                .clip(CircleShape)
                .background(OnvoTheme.colors.surfaceVariant)
                .then(authorClick),
            contentAlignment = Alignment.Center,
        ) {
            if (isAnon || post.authorAvatarUrl.isNullOrBlank()) {
                Icon(Icons.Filled.Person, null, tint = OnvoTheme.colors.onSurfaceVariant)
            } else {
                AsyncImage(
                    model = post.authorAvatarUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.size(PostAvatarSize),
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PostIdentityText(
                    displayName = displayName,
                    handle = handle?.let { "@$it" },
                    verified = post.authorIsVerified && !isAnon,
                    timestamp = relativeTime(post.createdAt),
                    privateAudience = post.visibility == PostVisibility.Private,
                    authorModifier = authorClick,
                    modifier = Modifier.weight(1f),
                )
                if (onReportClicked != null || onMuteAuthorClicked != null || onCopyLinkClicked != null || onAudienceClicked != null || onQuoteClicked != null || onParentClicked != null) {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { expanded = true }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Filled.MoreHoriz, onvoText("More options", "خيارات إضافية"), tint = OnvoTheme.colors.onSurfaceVariant)
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            onParentClicked?.let { action ->
                                DropdownMenuItem(text = { Text(onvoText("View parent comment", "عرض التعليق الأصلي")) }, onClick = { expanded = false; action() })
                            }
                            onQuoteClicked?.let { action ->
                                DropdownMenuItem(text = { Text(onvoText("Quote", "اقتباس")) }, onClick = { expanded = false; action() })
                            }
                            onAudienceClicked?.let { action ->
                                DropdownMenuItem(text = { Text(onvoText("Post audience", "خصوصية المنشور")) }, onClick = { expanded = false; action() })
                            }
                            onReportClicked?.let {
                                DropdownMenuItem(text = { Text(onvoText("Report", "إبلاغ")) }, onClick = {
                                    expanded = false
                                    it()
                                })
                            }
                            onMuteAuthorClicked?.let {
                                DropdownMenuItem(text = { Text("Mute @${post.authorUsername}") }, onClick = {
                                    expanded = false
                                    it()
                                })
                            }
                            onCopyLinkClicked?.let {
                                DropdownMenuItem(text = { Text(onvoText("Copy link", "نسخ الرابط")) }, onClick = {
                                    expanded = false
                                    it()
                                })
                            }
                        }
                    }
                }
            }
            supportingContent?.invoke()
        }
    }
}

/** Keep ONVO's inline identity where it fits; protect the name in indented/large-font rows. */
@Composable
internal fun PostIdentityText(
    displayName: String,
    handle: String?,
    verified: Boolean = false,
    timestamp: String? = null,
    modifier: Modifier = Modifier,
    authorModifier: Modifier = Modifier,
    privateAudience: Boolean = false,
    nameStyle: TextStyle = OnvoTheme.typography.postHeaderName,
    handleStyle: TextStyle = OnvoTheme.typography.headerHandle,
) {
    val timeStyle = OnvoTheme.typography.labelSmall.copy(lineHeightStyle = GlyphCenter, textDirection = TextDirection.Ltr)
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val inlineMinimum = (if (timestamp.isNullOrBlank()) 140.dp else 200.dp) +
            (if (verified) 16.dp else 0.dp) + (if (privateAudience) 16.dp else 0.dp)
        val compact = maxWidth < inlineMinimum * density.fontScale
        val metadata: @Composable RowScope.() -> Unit = {
            if (!handle.isNullOrBlank()) {
                Text(
                    handle,
                    style = handleStyle.copy(lineHeightStyle = GlyphCenter, textDirection = TextDirection.Ltr),
                    color = OnvoTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = authorModifier.then(if (compact) Modifier.weight(1f, fill = false) else Modifier.widthIn(max = 88.dp)),
                )
            }
            if (!timestamp.isNullOrBlank()) {
                if (!handle.isNullOrBlank()) Text("·", color = OnvoTheme.colors.onSurfaceVariant, style = timeStyle)
                Text(
                    timestamp,
                    style = timeStyle,
                    color = OnvoTheme.colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 48.dp),
                )
            }
        }
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xs),
            ) {
                Text(
                    displayName,
                    style = nameStyle.copy(lineHeightStyle = GlyphCenter, textDirection = TextDirection.Content),
                    color = OnvoTheme.colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = authorModifier.weight(1f, fill = false),
                )
                if (verified) me.onvo.ui.common.VerifiedBadge()
                if (privateAudience) Icon(Icons.Filled.Lock, onvoText("Only me", "أنا فقط"),
                    tint = OnvoTheme.colors.onSurfaceVariant, modifier = Modifier.size(12.dp))
                if (!compact) metadata()
            }
            if (compact && (!handle.isNullOrBlank() || !timestamp.isNullOrBlank())) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xs),
                    content = metadata,
                )
            }
        }
    }
}
