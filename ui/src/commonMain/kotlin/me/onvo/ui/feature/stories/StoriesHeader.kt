package me.onvo.ui.feature.stories

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.painterResource

/**
 * Top header for the stories viewer + add-story modal.
 *
 * RN parity (`components/stories/StoriesHeader.jsx:14-48`):
 *  - vertical-gradient backdrop rgba(0,0,0,0.75) → transparent, 150dp tall
 *  - a SINGLE full-width progress bar along the top showing the current story's
 *    progress (RN renders one `IndicatorStyle` bar, not per-story segments)
 *  - 42dp avatar circle + fullname bold + 2.5dp dot + relative time
 *  - close-X tappable target on the trailing edge
 *
 * The bar slots here so the gradient stacks beneath it — mirroring RN's
 * `IndicatorStyle` animated bar sitting above the `linearBack`. [stories] /
 * [activeIndex] remain for the "Story N of M" accessibility announcement.
 */
@Composable
fun StoriesHeader(
    avatarUrl: String?,
    fullName: String,
    createdAt: Instant?,
    // RN parity: the stories wire sends a relative label ("19h"), not an instant. When provided, it's
    // shown verbatim; otherwise the header falls back to computing relative time from [createdAt].
    timeLabel: String? = null,
    stories: ImmutableList<*>,
    activeIndex: Int,
    // Deferred read so the caller (StoryViewerRoot) doesn't recompose ~20x/sec from the progress
    // ticker — only this header reads the value, via the segment loop below.
    activeProgress: () -> Float,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    showProgressSegments: Boolean = true,
    // RN parity (`StoriesHeader.jsx:29`): tapping the avatar/name block opens the author's profile.
    // Null disables it (e.g. the AddStory header, where the author is the current user).
    onAuthorClick: (() -> Unit)? = null,
) {
    val storyIcons = LocalStoryIcons.current
    Box(modifier.fillMaxWidth()) {
        // Vertical gradient backdrop — RN `StoriesHeader.jsx#linearBack`: rgba(0,0,0,0.75) → transparent,
        // 150dp tall, anchored at the very top (behind the status bar / notch).
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent),
                    ),
                ),
        )

        Column(
            Modifier
                .fillMaxWidth()
                // RN `container` paddingTop = insets.top + 15 — push the bar/avatar below the
                // status bar/notch, while the gradient above still bleeds to the screen top.
                .statusBarsPadding()
                .padding(top = 15.dp),
        ) {
            if (showProgressSegments) {
                // RN parity (`StoriesHeader.jsx:24-28`): a SINGLE full-width progress bar — height 2,
                // pill-rounded, white fill on a 20%-white track, 15dp horizontal padding. It reflects
                // the CURRENT story's progress and resets per story (NOT per-story segments).
                LinearProgressIndicator(
                    progress = { activeProgress().coerceIn(0f, 1f) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 15.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .clearAndSetSemantics {
                                contentDescription = "Story ${activeIndex + 1} of ${stories.size}"
                            },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.2f),
                )
            }

            Spacer(Modifier.height(15.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // RN parity (`StoriesHeader.jsx:29`): avatar + name form one tappable block that
                // opens the author's profile. The close-X (below) stays a separate target.
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .then(
                                if (onAuthorClick != null) {
                                    Modifier.clickable(
                                        onClickLabel = "Open profile",
                                        role = Role.Button,
                                        onClick = onAuthorClick,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.1f)),
                    ) {
                        if (avatarUrl != null) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = fullName.ifBlank { "User" },
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    val resolvedTimeLabel =
                        timeLabel?.takeIf { it.isNotBlank() }
                            ?: createdAt?.let {
                                me.onvo.ui.common
                                    .relativeTime(it)
                            }
                    if (!resolvedTimeLabel.isNullOrBlank()) {
                        Spacer(Modifier.width(5.dp))
                        Box(
                            Modifier
                                .size(2.5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f)),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = resolvedTimeLabel,
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 14.sp,
                        )
                    }
                }
                // Close X — RN renders a 28dp tinted PNG inside a 35dp tappable square.
                Box(
                    Modifier
                        .size(35.dp)
                        .minimumInteractiveComponentSize()
                        .clickable(onClickLabel = "Close", role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    if (storyIcons != null) {
                        // RN parity: `assets/icons/home/close remove-...png`, 28dp white.
                        Image(
                            painter = painterResource(storyIcons.close),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(Color.White),
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Text(
                            "×",
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
