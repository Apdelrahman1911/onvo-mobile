package me.onvo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import me.onvo.domain.feature.profile.User
import me.onvo.ui.theme.OnvoTheme

/**
 * Shared row composable used by Search results, Followers list, Suggested users,
 * Inbox compose recipient list, etc. Mirrors RN `components/users/SearchList.jsx`
 * (and the variants in `components/users/Suggested.jsx`).
 */
@Composable
fun UserRow(
    user: User,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    // M20: screen-reader action label. Defaults to the dominant use (profile navigation);
    // callers that reuse the row for a different action (e.g. recipient selection) override it.
    onClickLabel: String = "Open profile",
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
            .padding(horizontal = OnvoTheme.spacing.lg, vertical = OnvoTheme.spacing.md),
        horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                // RN avatar placeholders use the light translucent fill (rgba(255,255,255,0.1)).
                .background(OnvoTheme.colors.threadBorder),
        ) {
            AsyncImage(
                model = user.avatarUrl,
                contentDescription = null,
                modifier = Modifier.size(44.dp).clip(CircleShape),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.xs)) {
                Text(
                    user.fullName.ifBlank { user.username },
                    style = OnvoTheme.typography.titleSmall,
                    color = OnvoTheme.colors.onSurface,
                )
                if (user.isVerified) {
                    // Shared check-badge image (RN `check badge` PNG) for parity with
                    // PostHeader / Profile, instead of a bare Unicode tick.
                    VerifiedBadge()
                }
                if (user.hasPlus) {
                    Text("+", color = OnvoTheme.colors.premium, style = OnvoTheme.typography.labelSmall)
                }
            }
            Text(
                "@${user.username}",
                style = OnvoTheme.typography.labelSmall,
                color = OnvoTheme.colors.onSurfaceVariant,
            )
            // Optional bio subtitle (RN search results show the user's bio).
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = OnvoTheme.typography.bodySmall,
                    color = OnvoTheme.colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}
