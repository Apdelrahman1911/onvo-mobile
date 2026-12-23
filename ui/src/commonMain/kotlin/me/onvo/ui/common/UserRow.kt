package me.onvo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.nativra.cupertino.icons.CupertinoIcon
import io.github.nativra.cupertino.icons.CupertinoIcons
import me.onvo.domain.feature.profile.User
import me.onvo.ui.theme.OnvoColor
import me.onvo.ui.theme.OnvoFont
import me.onvo.ui.theme.OnvoSpacing
import me.onvo.ui.theme.pressScale

/**
 * Tappable user row matching iOS `UserRow.swift` (search, suggestions, followers, likers).
 * Navigates to the user's profile; [trailing] sits outside the clickable region so buttons
 * like [FollowButton] remain independently tappable.
 */
@Composable
fun UserRow(
    avatarUrl: String?,
    displayName: String,
    username: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bio: String? = null,
    verified: Boolean = false,
    plusActive: Boolean = false,
    showDisclosure: Boolean = false,
    onClickLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val label = displayName.ifBlank { username }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = OnvoSpacing.lg, vertical = OnvoSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier =
                Modifier
                    .weight(1f)
                    .clickable(
                        onClickLabel = onClickLabel,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(OnvoSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(
                url = avatarUrl,
                name = label,
                size = 44.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = label,
                        style = OnvoFont.subheadline.copy(fontWeight = FontWeight.SemiBold).autoDirection(),
                        color = OnvoColor.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (verified) {
                        VerifiedBadge(size = 14.dp, decorative = true)
                    }
                    if (plusActive) {
                        Text(
                            text = tr("profile.plusBadge"),
                            style = OnvoFont.caption2.copy(fontWeight = FontWeight.SemiBold),
                            color = OnvoColor.brand,
                            modifier =
                                Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(OnvoColor.brand.copy(alpha = 0.12f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    text = ltrHandle(username),
                    style = OnvoFont.caption1.copy(textDirection = TextDirection.Ltr),
                    color = OnvoColor.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!bio.isNullOrBlank()) {
                    Text(
                        text = bio,
                        style = OnvoFont.caption1.autoDirection(),
                        color = OnvoColor.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showDisclosure) {
            CupertinoIcon(
                iconCode = CupertinoIcons.chevronRight,
                size = 11.dp,
                tint = OnvoColor.tertiaryLabel,
                contentDescription = null,
                modifier =
                    Modifier
                        .padding(end = 2.dp)
                        .graphicsLayer { scaleX = if (isRtl) -1f else 1f },
            )
        }
        trailing?.invoke()
    }
}

/** Domain [User] overload kept for convenience and backward compatibility with existing callers. */
@Composable
fun UserRow(
    user: User,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showDisclosure: Boolean = false,
    onClickLabel: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    UserRow(
        avatarUrl = user.avatarUrl,
        displayName = user.fullName.ifBlank { user.username },
        username = user.username,
        onClick = onClick,
        modifier = modifier,
        bio = subtitle ?: user.bio.takeIf { it.isNotBlank() },
        verified = user.isVerified,
        plusActive = user.hasPlus,
        showDisclosure = showDisclosure,
        onClickLabel = onClickLabel,
        trailing = trailing,
    )
}

/**
 * Compact capsule follow / requested / following toggle matching iOS `FollowButton` (~31 pt tall).
 */
@Composable
fun FollowButton(
    isFollowing: Boolean,
    requested: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val key =
        when {
            requested -> "privacy.requested"
            isFollowing -> "search.following"
            else -> "search.follow"
        }
    val secondaryStyle = isFollowing || requested
    val containerColor = if (secondaryStyle) OnvoColor.tertiarySystemFill else OnvoColor.brand
    val textColor = if (secondaryStyle) OnvoColor.primary else Color.White
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier =
            modifier
                .height(31.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .pressScale(interactionSource)
                .clip(CircleShape)
                .background(containerColor, CircleShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tr(key),
            style = OnvoFont.footnote.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1,
        )
    }
}
