package me.onvo.ui.feature.stories

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import me.onvo.domain.feature.stories.StoryGroup
import me.onvo.ui.theme.OnvoTheme
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

private const val DurationMs = 5000

@Composable
fun StoryViewerRoot(
    group: StoryGroup,
    startIndex: Int = 0,
    isSelf: Boolean,
    onClose: () -> Unit,
    // Called when THIS author's stories all finish (last story's bar completes, or "next" tapped past
    // the end). The host advances to the next author's page; only the final author closes. Defaults to
    // onClose so a standalone single-group viewer still closes at the end.
    onFinished: () -> Unit = onClose,
    // True only while this is the pager's current (visible) page. The auto-advance ticker runs only
    // when active, so off-screen/adjacent pages neither play nor advance the pager.
    isActive: Boolean = true,
    // (storyId, nowLiked) — nowLiked is the post-tap state so the caller fires like vs unlike.
    onLikeToggle: (String, Boolean) -> Unit,
    onViewed: (String) -> Unit,
    onDelete: (String) -> Unit,
    onReport: (String) -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
    clipboard: me.onvo.platform.system.Clipboard = koinInject(),
) {
    if (group.stories.isEmpty()) return
    var index by remember(group.authorId, startIndex) { mutableStateOf(startIndex.coerceIn(0, group.stories.size - 1)) }
    // Primitive-specialized state: the 50ms ticker writes ~20x/sec, so avoid boxing each Float.
    var progress by remember(index) { mutableFloatStateOf(0f) }
    // RN parity (`StoriesBody.jsx` resolve-on-load): the progress ticker waits for THIS story's image
    // to finish loading before it starts. Reset per story (keyed on index).
    var imageLoaded by remember(index) { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val current = group.stories.getOrNull(index) ?: return
    var panel by remember(current.id) { mutableStateOf<StoryPanel?>(null) }
    var captionText by remember(current.id, current.caption) { mutableStateOf(current.caption) }
    val storyIcons = LocalStoryIcons.current
    var showViewers by remember { mutableStateOf(false) }
    // Local optimistic like state (RN `StoriesFooter` owns `isLiked` locally). The shared
    // StoriesViewModel doesn't echo the toggle back into the feed Story, so the heart must drive off
    // local state or it would never fill on tap. Re-seeded per story (keyed on id).
    var liked by remember(current.id) { mutableStateOf(current.viewerHasLiked) }
    // The footer seeds from the feed's `self.views_count`, but the viewers sheet fetches the LIVE total
    // (`getViews` count). Once it resolves, surface it here so the footer matches the sheet (the user
    // saw "0 Views" in the footer while the sheet listed a viewer). Keyed per story so it resets.
    var resolvedViewCount by remember(current.id) { mutableStateOf<Int?>(null) }

    // Report the view exactly ONCE per story shown. Keyed on index only — keying it on
    // `paused` too (as the ticker is) re-fired onViewed on every pause/resume (e.g. opening the
    // overflow menu), double-counting story views.
    var viewed by remember(current.id) { mutableStateOf(false) }
    LaunchedEffect(current.id, isActive, imageLoaded) {
        if (isActive && imageLoaded && !viewed) {
            viewed = true
            onViewed(current.id)
        }
    }
    LaunchedEffect(current.id, paused, imageLoaded, isActive, panel) {
        // RN parity (`StoriesBody.jsx` resolve-on-load): run the 5s timer only once the current story
        // image has loaded AND this page is the active one — so a slow image doesn't burn its window
        // on a blank frame and an off-screen page can't advance the pager.
        if (!imageLoaded || !isActive || panel != null) return@LaunchedEffect
        val tickMs = 50L
        while (progress < 1f && !paused) {
            delay(tickMs)
            progress += tickMs.toFloat() / DurationMs
        }
        if (progress >= 1f) {
            // Within this author: advance to the next story. At the LAST story: hand off to the host
            // (onFinished) which moves to the next author's page and closes only at the final author.
            if (index < group.stories.size - 1) index += 1 else onFinished()
        }
    }

    // RN parity (`hooks/Stories.js#StoriesGesture` line 22-44):
    // dismiss when cumulative downward drag > 200dp, OR velocity > 1000dp/s & drag > 50dp.
    // Compose's detectVerticalDragGestures gives incremental delta + onDragEnd; we
    // accumulate per-gesture and consult a VelocityTracker for the second clause.
    var dragTotal by remember { mutableFloatStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dismissPx = with(density) { 200.dp.toPx() }
    val nudgePx = with(density) { 50.dp.toPx() }
    val velocityThresholdPxPerSec = with(density) { 1000.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                val velocityTracker =
                    androidx.compose.ui.input.pointer.util
                        .VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = {
                        dragTotal = 0f
                        velocityTracker.resetTracking()
                    },
                    onVerticalDrag = { change, dragAmount ->
                        dragTotal += dragAmount
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                    },
                    onDragEnd = {
                        val v = velocityTracker.calculateVelocity().y
                        if (dragTotal > dismissPx ||
                            (v > velocityThresholdPxPerSec && dragTotal > nudgePx)
                        ) {
                            onClose()
                        }
                        dragTotal = 0f
                    },
                    onDragCancel = { dragTotal = 0f },
                )
            },
    ) {
        AsyncImage(
            model = current.mediaUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            // Gate the progress ticker on load (RN `StoriesBody#resolve`). onError also releases the
            // gate so a broken image can't hang the viewer forever.
            onSuccess = { imageLoaded = true },
            onError = { imageLoaded = true },
            modifier = Modifier.fillMaxSize(),
        )

        // Loading spinner until the image is ready (RN renders a PageLoader while the story image
        // resolves). Sits over the black backdrop, beneath the header/footer.
        if (!imageLoaded) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Top header — gradient backdrop + progress segments + avatar/name/time + close X.
        // Replaces the previous bare "@authorUsername" Text + segmented progress row.
        StoriesHeader(
            avatarUrl = group.authorAvatarUrl,
            // Prefer the display name (RN shows fullname); fall back to the @handle if absent.
            fullName = group.authorFullname.ifBlank { group.authorUsername },
            createdAt = current.createdAt,
            timeLabel = current.relativeTime,
            stories = group.stories,
            activeIndex = index,
            activeProgress = { progress },
            onClose = onClose,
            // RN parity (`StoriesHeader.jsx:29` → `openProfile`): open the author's profile. The nav
            // host's `onOpenProfile` already closes the viewer (single pop) before pushing the profile —
            // do NOT also call `onClose()` here, or the back stack pops twice.
            onAuthorClick = { onOpenProfile(group.authorId) },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Top-right overflow ⋯ — sits just below the gradient so the StoriesHeader's
        // close-X remains the only "main" trailing affordance. Hidden when self (RN's
        // `UserStoryFooter` exposes delete inside the views row instead).
        if (!isSelf) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 60.dp, end = 56.dp),
            ) {
                Text(
                    "⋯",
                    color = Color.White,
                    style = OnvoTheme.typography.titleLarge,
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClickLabel = "Story options", role = Role.Button) {
                                paused = true
                                menuExpanded = true
                            },
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = {
                        menuExpanded = false
                        paused = false
                    },
                ) {
                    DropdownMenuItem(
                        text = { Text("Report story") },
                        onClick = {
                            menuExpanded = false
                            paused = false
                            onReport(current.id)
                        },
                    )
                    // No user/story mute endpoint exists (BlockingRepository only blocks); render the
                    // row disabled rather than shipping a control that silently does nothing.
                    DropdownMenuItem(
                        text = { Text("Mute @${group.authorUsername}") },
                        enabled = false,
                        onClick = {},
                    )
                    DropdownMenuItem(
                        text = { Text("Copy link") },
                        onClick = {
                            menuExpanded = false
                            paused = false
                            clipboard.copy("https://onvo.me/${group.authorUsername}")
                        },
                    )
                }
            }
        }

        // Tap zones (left = back, right = next) sit ABOVE the bottom composer. RN parity
        // (`hooks/Stories.js:153-195`): a quick tap navigates, but pressing-and-holding PAUSES the
        // progress ticker until release (`onPressIn`/`onPressOut` → pause/resume). `detectTapGestures`
        // gives both: `onPress` pauses for the hold's duration, `onTap` fires only on a quick release.
        Row(
            Modifier
                .fillMaxSize()
                .padding(top = 140.dp, bottom = 96.dp),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                paused = true
                                tryAwaitRelease()
                                paused = false
                            },
                            onTap = { if (index > 0) index -= 1 else onClose() },
                        )
                    }.semantics {
                        role = Role.Button
                        onClick(label = "Previous story") {
                            if (index > 0) index -= 1 else onClose()
                            true
                        }
                    },
            )
            Box(
                Modifier
                    .fillMaxHeight()
                    .weight(1f)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                paused = true
                                tryAwaitRelease()
                                paused = false
                            },
                            onTap = { if (index < group.stories.size - 1) index += 1 else onFinished() },
                        )
                    }.semantics {
                        role = Role.Button
                        onClick(label = "Next story") {
                            if (index < group.stories.size - 1) index += 1 else onFinished()
                            true
                        }
                    },
            )
        }

        // Bottom: self → views count + delete; other → caption + a single centered heart (RN parity).
        if (isSelf) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // RN parity: render the caption for own stories too (previously only shown for others').
                captionText?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        caption,
                        color = Color.White,
                        style = OnvoTheme.typography.bodyMedium,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = OnvoTheme.spacing.md, vertical = OnvoTheme.spacing.sm),
                    )
                }
                StoryActions(true) { panel = it }
                SelfStoryFooter(
                    viewCount = resolvedViewCount ?: current.viewCount,
                    onClick = {
                        // Open the viewers list (RN MenuViews); pause the ticker while it's open.
                        showViewers = true
                        paused = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.md),
            ) {
                captionText?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        caption,
                        color = Color.White,
                        style = OnvoTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = OnvoTheme.spacing.lg),
                    )
                }
                StoryActions(false) { panel = it }
                // 50dp circular heart overlay (RN `StoriesFooter.jsx:38-46`): white @10% bg, heart
                // glyph, no numeric like count.
                Box(
                    Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable(
                            onClickLabel = if (liked) "Unlike story" else "Like story",
                            role = Role.Button,
                        ) {
                            liked = !liked
                            onLikeToggle(current.id, liked)
                        }.semantics { stateDescription = if (liked) "Liked" else "Not liked" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (storyIcons != null) {
                        // RN parity (`StoriesFooter.jsx` heart PNGs): filled + red when liked, outline +
                        // white otherwise, 28dp.
                        Image(
                            painter = painterResource(if (liked) storyIcons.likeFilled else storyIcons.like),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(if (liked) OnvoTheme.colors.error else Color.White),
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Text(
                            if (liked) "♥" else "♡",
                            color = if (liked) OnvoTheme.colors.error else Color.White,
                            fontSize = 28.sp,
                        )
                    }
                }
            }
        }

        panel?.let { active ->
            StoryPanelSheet(current.id, active, captionText.orEmpty(), onOpenProfile = onOpenProfile,
                onCaption = { captionText = it }, close = { panel = null })
        }
        // Own-story viewers list (RN UserStoryFooter → MenuViews), opened from the footer count.
        if (showViewers) {
            StoryViewersSheet(
                storyId = current.id,
                viewCount = resolvedViewCount ?: current.viewCount,
                onCountResolved = { resolvedViewCount = it },
                onDismiss = {
                    showViewers = false
                    paused = false
                },
                onDelete = { onDelete(current.id) },
                onOpenProfile = onOpenProfile,
            )
        }
    }
}

/**
 * Self-story footer — RN parity (`UserStoryFooter.jsx`): a centered, tappable "👁 N Views" that
 * opens the viewers list ([StoryViewersSheet]). Delete lives in that sheet's header (RN), not here.
 */
@Composable
private fun SelfStoryFooter(
    viewCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icons = LocalStoryIcons.current
    Box(
        modifier
            .padding(bottom = 50.dp)
            .height(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClickLabel = "See who viewed", role = Role.Button, onClick = onClick)
                    .semantics(mergeDescendants = true) { contentDescription = "$viewCount views" },
        ) {
            if (icons != null) {
                Image(
                    painter = painterResource(icons.views),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(Color.White),
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Text("👁", color = Color.White, fontSize = 20.sp)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "$viewCount Views",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
