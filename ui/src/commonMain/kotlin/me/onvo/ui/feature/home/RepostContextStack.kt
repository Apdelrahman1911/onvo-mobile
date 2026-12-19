package me.onvo.ui.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import me.onvo.domain.feature.feed.RepostContext
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Reposter-context stack rendered in the post's LEFT GUTTER (RN `RepostsPerview.jsx`): a vertical
 * column of up to two reposter avatars (20dp), each with a small orange repost badge, followed by a
 * `+N` overflow count when `total_reposts > shown`. It sits along the thread-connector line, below the
 * root avatar — exactly like the screenshot (the connector passes behind it linking the post to its
 * reply). Caller positions it via [modifier] (gutter offset).
 */
@Composable
fun RepostContextStack(
    context: RepostContext,
    onReposterClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (context.reposters.isEmpty() && context.totalReposts <= 0) return
    val shown = context.reposters.take(2)
    val overflow = (context.totalReposts - shown.size).coerceAtLeast(0)
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shown.forEach { reposter ->
            Box(
                Modifier
                    .size(20.dp)
                    .clickable { onReposterClick(reposter.id) },
            ) {
                AsyncImage(
                    model = reposter.avatarUrl,
                    contentDescription = reposter.username,
                    modifier =
                        Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(OnvoTheme.colors.surfaceVariant),
                )
                // Small repost badge (RN `smallIconRepost`: orange circle top-left with a repost glyph
                // PNG, `assets/icons/posts/replay square…png`). KMP reuses the wired footer repost asset
                // tinted white rather than a "↺" text character, which rendered as a flat unstyled glyph.
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(OnvoTheme.colors.warning),
                    contentAlignment = Alignment.Center,
                ) {
                    val repostIcon = LocalPostFooterIcons.current?.repost
                    if (repostIcon != null) {
                        Image(
                            painter = painterResource(repostIcon),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(Color.White),
                            modifier = Modifier.size(7.dp),
                        )
                    } else {
                        // Fallback only when icons aren't provided (previews / tests).
                        Text("↺", color = Color.White, fontSize = 6.sp)
                    }
                }
            }
        }
        if (overflow > 0) {
            // RN `+N` overflow count (`RepostsPerview.jsx` textContainer): a 22dp box filled with the
            // PAGE BACKGROUND colour so it MASKS the thread-connector line running behind the gutter,
            // with the count centred in white at 10sp. KMP previously drew bare text, so the connector
            // showed through the digits (the "incorrect background-shape" difference).
            Box(
                Modifier
                    .size(22.dp)
                    .background(OnvoTheme.colors.background),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+$overflow",
                    color = OnvoTheme.colors.onSurface,
                    style = OnvoTheme.typography.labelSmall,
                    fontSize = 10.sp,
                )
            }
        }
    }
}
