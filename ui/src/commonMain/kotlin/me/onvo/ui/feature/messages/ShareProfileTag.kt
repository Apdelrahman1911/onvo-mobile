package me.onvo.ui.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.onvo.ui.theme.OnvoTheme

/**
 * RN parity: `components/profile/ShareProfileTag.jsx`.
 *
 * Used as the Messages-screen empty state (`MessagesBody.jsx:118`) when the
 * inbox returns no posts. The RN component is a centred block of text (bold
 * "Share your profile" headline, muted subhead, mainColor pill button) with
 * a 220dp top margin so it floats below the InboxHeader chrome.
 *
 * The KMP variant accepts a string-resolver lambda so :ui code stays free of
 * direct `strings_*.xml` imports; callers in :composeApp can plug in real
 * translations via `stringResource(...)`. If you only need the visual default
 * (English) for previews, the parameters have sane defaults.
 */
@Composable
fun ShareProfileTag(
    onShareClicked: () -> Unit,
    modifier: Modifier = Modifier,
    headline: String = "Share your profile",
    subhead: String = "Tap below to share your profile and start a conversation.",
    actionLabel: String = "Share now",
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 220.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        // RN parity: 30sp bold, mainColor (onSurface here), -20 top margin
        // (rolled into the 220 above) — left-aligned, not centred.
        Text(
            headline,
            color = OnvoTheme.colors.onSurface,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
        )
        Spacer(Modifier.height(10.dp))
        // RN parity: 14sp opacity 0.5 mainColor.
        Text(
            subhead,
            color = OnvoTheme.colors.onSurfaceVariant,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(30.dp))
        // RN parity: 40dp tall, 120dp wide, radius 50, mainColor bg, bg-tinted text.
        Box(
            Modifier
                .height(40.dp)
                .width(120.dp)
                .clip(RoundedCornerShape(50.dp))
                .background(OnvoTheme.colors.onSurface)
                .clickable(onClick = onShareClicked),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                actionLabel,
                color = OnvoTheme.colors.background,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * Avatar placeholder used in the empty state and inbox row when no image is set.
 * 40dp circle in surface color — mirrors RN's `defaultSource` rendering.
 */
@Composable
internal fun AvatarCircle(
    modifier: Modifier = Modifier,
    sizeDp: Int = 40,
) {
    Box(
        modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(OnvoTheme.colors.surface),
    )
}
