@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package me.onvo.ui.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import me.onvo.domain.feature.messaging.Conversation
import me.onvo.domain.feature.messaging.InboxSenderHint
import me.onvo.domain.feature.messaging.QuotedMessage
import me.onvo.ui.common.LinkifiedText
import me.onvo.ui.common.VerifiedBadge
import me.onvo.ui.common.onvoText
import me.onvo.ui.common.relativeTime
import me.onvo.ui.feature.home.PostIdentityText
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.contentCard

/** A compact question card. Metadata stays quiet while body, media and reply remain prominent. */
@Composable
fun InboxMessageCard(
    conv: Conversation,
    onClick: () -> Unit,
    onReplyClicked: () -> Unit,
    onProfileClicked: () -> Unit,
    onQuoteClicked: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    showReplyAction: Boolean = true,
    onChanged: (() -> Unit)? = null,
    onReport: (() -> Unit)? = null,
    isPlus: Boolean = false,
    onUpgradeClicked: () -> Unit = {},
) {
    val profileTappable = !conv.isAnonymous && conv.otherUserId.isNotBlank()
    val unread = conv.unreadCount > 0 && conv.lastMessage?.isFromMe != true
    val unreadLabel = onvoText("Unread", "غير مقروءة")
    val profileLabel = onvoText("Open profile", "فتح الملف الشخصي")
    val replyLabel = onvoText("Reply", "رد")
    val senderHint = conv.senderHint.takeIf { conv.isAnonymous && showReplyAction }
    var showSenderInfo by remember(conv.id) { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth()
            .contentCard()
            .clickable(onClick = onClick)
            .semantics { if (unread) stateDescription = unreadLabel }
            .padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f)
                    .then(if (profileTappable) Modifier.heightIn(min = 48.dp).clickable(onClickLabel = profileLabel, role = Role.Button, onClick = onProfileClicked) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
            ) {
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(OnvoTheme.colors.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (conv.otherAvatarUrl != null && !conv.isAnonymous) {
                        AsyncImage(conv.otherAvatarUrl, contentDescription = null, modifier = Modifier.size(38.dp).clip(CircleShape))
                    } else {
                        Icon(Icons.Outlined.PersonOutline, contentDescription = null,
                            tint = OnvoTheme.colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xxs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xs)) {
                        Text(
                            when {
                                conv.isAnonymous -> onvoText("ONVO Guest", "ضيف ONVO")
                                conv.otherFullName.isNotBlank() -> conv.otherFullName
                                conv.otherUsername.isNotBlank() -> conv.otherUsername
                                else -> onvoText("Unknown", "غير معروف")
                            },
                            style = OnvoTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                            color = OnvoTheme.colors.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (conv.otherIsVerified && !conv.isAnonymous) VerifiedBadge()
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xxs),
                    ) {
                        if (!conv.isAnonymous && conv.otherUsername.isNotBlank()) {
                            Text("@${conv.otherUsername}", style = OnvoTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                                color = OnvoTheme.colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        (senderHint as? InboxSenderHint.Revealed)?.id?.let { id ->
                            Text("#${id.removePrefix("#")}",
                                style = OnvoTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr, fontFamily = FontFamily.Monospace),
                                color = OnvoTheme.colors.onSurfaceVariant)
                        }
                        Text(relativeTime(conv.updatedAt), style = OnvoTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                            color = OnvoTheme.colors.onSurfaceVariant)
                    }
                }
            }
            if (onChanged != null) QuestionMenu(conv, !showReplyAction, isPlus, onChanged, onReport, onUpgradeClicked)
            if (unread) {
                Box(Modifier.padding(start = OnvoTheme.spacing.sm).size(6.dp).clip(CircleShape).background(OnvoTheme.colors.accent))
            }
        }

        val snippet = conv.lastMessage
        if (snippet == null) {
            Text(onvoText("Tap to start a conversation", "اضغط لبدء محادثة"),
                color = OnvoTheme.colors.onSurfaceVariant, style = OnvoTheme.typography.bodyMedium)
        } else {
            // Keep every part of a flagged question behind the recipient's explicit reveal.
            me.onvo.ui.feature.home.FlaggedContentGate(conv.flagged, conv.flaggedReason, contentKey = conv.id to snippet) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
                    snippet.text?.takeIf { it.isNotBlank() }?.let { body ->
                        LinkifiedText(body, modifier = Modifier.fillMaxWidth(),
                            style = OnvoTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content))
                    }
                    snippet.content?.let { content ->
                        me.onvo.ui.feature.home.PostContentRender(content, includeCaption = false, messageId = snippet.id)
                    } ?: snippet.mediaUrl?.let { url ->
                        me.onvo.ui.feature.media.MessageImage(url, messageId = snippet.id,
                            description = onvoText("Message attachment", "مرفق الرسالة"),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp).clip(RoundedCornerShape(16.dp)).background(OnvoTheme.colors.surfaceVariant))
                    }
                    snippet.quote?.let { quote ->
                        QuotedMessagePreview(quote, onClick = if (onQuoteClicked != null && quote.id.isNotBlank()) ({ onQuoteClicked(quote.id) }) else null)
                    }
                }
            }
        }
        if (!showReplyAction) SentReceiptLabel(conv, onUpgradeClicked)
        if (showReplyAction) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
                TextButton(onClick = onReplyClicked, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(replyLabel, color = OnvoTheme.colors.accent, style = OnvoTheme.typography.labelLarge,
                        modifier = Modifier.background(OnvoTheme.colors.accent.copy(alpha = .14f), CircleShape)
                            .padding(horizontal = 14.dp, vertical = 6.dp))
                }
                if (senderHint != null) {
                    TextButton(onClick = {
                        if (senderHint is InboxSenderHint.Locked) onUpgradeClicked() else showSenderInfo = true
                    }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(onvoText("Sender info", "معلومات المرسل"), color = OnvoTheme.colors.onSurfaceVariant,
                            style = OnvoTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
    if (showSenderInfo && senderHint is InboxSenderHint.Revealed) {
        AlertDialog(
            onDismissRequest = { showSenderInfo = false },
            title = { Text(onvoText("Sender info", "معلومات المرسل")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
                    senderHint.id?.let { Text("#${it.removePrefix("#")}", style = OnvoTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr)) }
                    SenderRegionLabel(conv.id, senderHint.country, isPlus, onUpgradeClicked)
                    senderHint.device?.let { Text(onvoText("Device: $it", "الجهاز: $it")) }

                }
            },
            confirmButton = { TextButton(onClick = { showSenderInfo = false }) { Text(onvoText("Close", "إغلاق")) } },
        )
    }
}

/**
 * RN parity: `components/posts/PostQoute.jsx` + `PostHeader isQoute={true}`. The quoted (parent)
 * message a reply references, rendered as a bordered card — a small 20dp avatar, the bold display
 * name + @handle + relative time, then the quoted text. This is the full preview RN shows; the old
 * KMP card only rendered raw quote text (and even that was never populated by the mapper).
 *
 * RN geometry: container 1px lightBorder, radius 15, marginTop 5, paddingBottom 5. Header avatar is
 * 20×20 (marginLeft 14, marginTop 12); the identity line sits at marginLeft 45 (avatar 14..34 + ~11
 * gap). Quoted text: paddingHorizontal 15, 14.5sp / lineHeight 20, marginBottom 10. The handle/time
 * use separate handle and time roles, consistent with every other KMP post header.
 */
@Composable
private fun QuotedMessagePreview(
    quote: QuotedMessage,
    onClick: (() -> Unit)? = null,
) {
    val displayName =
        when {
            quote.isAnonymous -> onvoText("ONVO Guest", "ضيف ONVO")
            quote.authorFullName.isNotBlank() -> quote.authorFullName
            quote.authorUsername.isNotBlank() -> quote.authorUsername
            else -> onvoText("Unknown", "غير معروف")
        }
    // RN `PostQoute` wraps the card in a TouchableNativeFeedback — tap opens the quoted post.
    // Applied after the clip (below) so the press indication respects the rounded shape; nested
    // inside the card's own clickable, this inner handler consumes the tap so the row's
    // compose-to-reply tap does NOT also fire (matches RN's distinct PostQoute onPress).
    val clickModifier =
        if (onClick != null) {
            Modifier.clickable(onClickLabel = onvoText("Open quoted message", "فتح الرسالة المقتبسة"), role = Role.Button, onClick = onClick)
        } else {
            Modifier
        }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 5.dp)
            .clip(RoundedCornerShape(15.dp))
            .then(clickModifier)
            .border(1.dp, OnvoTheme.colors.threadBorder, RoundedCornerShape(15.dp))
            .padding(bottom = 5.dp),
    ) {
        Row(
            Modifier.padding(start = 14.dp, top = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(OnvoTheme.colors.threadBorder),
            ) {
                AsyncImage(
                    model = quote.authorAvatarUrl,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).clip(CircleShape),
                )
            }
            Spacer(Modifier.width(11.dp))
            PostIdentityText(
                displayName = displayName,
                handle = quote.authorUsername.takeIf { !quote.isAnonymous && it.isNotBlank() }?.let { "@$it" },
                verified = quote.authorIsVerified && !quote.isAnonymous,
                timestamp = quote.timeAgo,
                modifier = Modifier.weight(1f),
            )
        }
        quote.text?.takeIf { it.isNotBlank() }?.let { body ->
            Text(
                body,
                color = OnvoTheme.colors.onSurface,
                style = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                textAlign = TextAlign.Start,
                // RN `PostQoute` bodyText: 14.5sp / lineHeight 20.
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth().padding(start = 15.dp, end = 15.dp, top = 6.dp, bottom = 10.dp),
            )
        }
    }
}
