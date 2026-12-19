package me.onvo.ui.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import me.onvo.ui.common.onvoText
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.onvo.ui.common.ApiFeatures
import me.onvo.domain.repository.UserRepository
import me.onvo.domain.feature.feed.PostVisibility
import org.koin.compose.koinInject
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import me.onvo.domain.feature.feed.Post
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.theme.contentCard

/** Keep the question, answer and any inline comments together in all feeds. */
@Composable
fun PostThreadColumn(
    post: Post,
    onPostClick: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onLike: (String) -> Unit,
    onBookmark: (String) -> Unit,
    onReply: (String) -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier = Modifier,
    onRepostClick: (Post) -> Unit = {},
    onReposterClick: (String) -> Unit = {},
    onReport: ((String) -> Unit)? = null,
    onCopyLink: ((String) -> Unit)? = null,
    onAudience: ((Post) -> Unit)? = null,
    onQuotePost: ((String) -> Unit)? = null,
    showActions: Boolean = true,
) {
    val users = koinInject<UserRepository>()
    val me by users.currentUser.collectAsStateWithLifecycle(initialValue = null)
    var audiencePost by remember { mutableStateOf<Post?>(null) }
    val audienceAction: ((Post) -> Unit) = onAudience ?: { audiencePost = it }
    Column(modifier.fillMaxWidth().contentCard()) {
        post.repostedBy?.takeIf { it.username.isNotBlank() }?.let { actor ->
            Row(Modifier.clickable { onReposterClick(actor.id) }.padding(start = 16.dp, top = 10.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Repeat, null, tint = OnvoTheme.colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text(onvoText("Reposted by @${actor.username}", "أعاد النشر @${actor.username}"),
                    modifier = Modifier.padding(start = 6.dp), style = OnvoTheme.typography.bodySmall,
                    color = OnvoTheme.colors.onSurfaceVariant)
            }
        }
        val replies = post.replies
        post.question?.let { question ->
            ThreadPostRow(question, isRoot = false, lineAbove = false, lineBelow = true,
                onPostClick = { onPostClick(post.id) }, onAuthorClick = onAuthorClick, onLike = onLike, onBookmark = onBookmark, onReply = onReply, onShare = onShare, onRepostClick = onRepostClick,
                onReposterClick = onReposterClick, onReport = null, onCopyLink = null, onAudience = null, showActions = false)
        }
        ThreadPostRow(
            post = post,
            isRoot = true,
            // Root: the line only flows DOWNWARD to the replies (none above it).
            lineAbove = post.question != null,
            lineBelow = replies.isNotEmpty(),
            onPostClick = onPostClick,
            onAuthorClick = onAuthorClick,
            onLike = onLike,
            onBookmark = onBookmark,
            onReply = onReply,
            onShare = onShare,
            onRepostClick = onRepostClick,
            onReposterClick = onReposterClick,
            onReport = onReport,
            onCopyLink = onCopyLink,
            onAudience = if (ApiFeatures.editPostAudience && showActions && post.isRoot && post.authorId == me?.user?.id && post.visibility != PostVisibility.Followers) ({ audienceAction(post) }) else null,
            showActions = showActions,
            onQuotePost = onQuotePost,
        )
        replies.forEachIndexed { index, reply ->
            ThreadPostRow(
                post = reply,
                isRoot = false,
                // Every reply is linked to the post above it; the line continues below until the last one.
                lineAbove = true,
                lineBelow = index != replies.lastIndex,
                onPostClick = onPostClick,
                onAuthorClick = onAuthorClick,
                onLike = onLike,
                onBookmark = onBookmark,
                onReply = onReply,
                onShare = onShare,
                onRepostClick = onRepostClick,
                onReposterClick = onReposterClick,
                onReport = onReport,
                onCopyLink = onCopyLink,
                onAudience = null,
                showActions = showActions,
                onQuotePost = onQuotePost,
            )
        }
    }
    audiencePost?.let { PostAudienceSheet(it, onDismiss = { audiencePost = null }) }
}

@Composable
private fun ThreadPostRow(
    post: Post,
    isRoot: Boolean,
    lineAbove: Boolean,
    lineBelow: Boolean,
    onPostClick: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onLike: (String) -> Unit,
    onBookmark: (String) -> Unit,
    onReply: (String) -> Unit,
    onShare: (String) -> Unit,
    onRepostClick: (Post) -> Unit,
    onReposterClick: (String) -> Unit,
    onReport: ((String) -> Unit)?,
    onCopyLink: ((String) -> Unit)?,
    onAudience: (() -> Unit)?,
    showActions: Boolean,
    onQuotePost: ((String) -> Unit)? = null,
) {
    val vPad = if (lineAbove) 8.dp else 14.dp
    val avatarCenterY = vPad + PostAvatarSize / 2
    val lineColor = OnvoTheme.colors.threadLine
    Box(
        Modifier
            .fillMaxWidth()
            // Whole-row tap opens the post's detail (RN `PostItem` backPostDetails overlay). Footer/header
            // controls are inner clickables and consume their own taps. No vertical padding on the Box so
            // adjacent rows sit flush and the connector segments join into one continuous line.
            .clickable { onPostClick(post.id) }
            .padding(horizontal = 14.dp)
            // Thread-connector line at x=35 (RN `leftThreadConnection` marginLeft:35), painted BEHIND the
            // avatar / reposter stack / body. Drawn here (not as a `fillMaxHeight` child) because feed rows
            // live in a LazyColumn — under an unbounded height constraint `fillMaxHeight` collapses to 0, so
            // the old segments never rendered. `drawBehind` uses the row's real measured height instead.
            // `lineAbove`/`lineBelow` make adjacent rows meet at the shared edge into one continuous line:
            //  - root      → avatar centre → bottom edge (flush with the first reply's top edge),
            //  - mid reply  → top edge → bottom edge,
            //  - last reply → top edge → its avatar centre.
            .drawBehind {
                if (!lineAbove && !lineBelow) return@drawBehind
                val gutter = PostAvatarSize.toPx() / 2
                val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - gutter else gutter
                val center = avatarCenterY.toPx()
                val top = if (lineAbove) 0f else center
                val bottom = if (lineBelow) size.height else center
                drawLine(
                    color = lineColor,
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = 1.5.dp.toPx(),
                )
            },
    ) {
        Column(Modifier.fillMaxWidth().padding(top = vPad, bottom = if (lineBelow) 8.dp else 4.dp)) {
            PostHeader(
                post = post,
                onAuthorClick = { onAuthorClick(post.authorId) },
                onReportClicked = onReport?.let { cb -> { cb(post.id) } },
                onCopyLinkClicked = if (post.visibility == PostVisibility.Public) onCopyLink?.let { cb -> { cb(post.id) } } else null,
                onQuoteClicked = if (showActions && post.visibility == PostVisibility.Public) onQuotePost?.let { cb -> { cb(post.id) } } else null,
                onAudienceClicked = onAudience,
                supportingContent = {
                    FlaggedContentGate(post.flagged, post.flaggedReason, contentKey = post.id to post.content) {
                        PostContentRender(post.content, messageId = post.id)
                    }
                },
            )
            if (showActions) PostFooter(
                post = post,
                onLikeToggle = { onLike(post.id) },
                onBookmarkToggle = { onBookmark(post.id) },
                onReplyClick = { onReply(post.id) },
                onRepostClick = { onRepostClick(post) },
                onShareClick = { onShare(post.id) },
                // Replies carry no repost/share actions (RN `data.type !== 'post'`).
                showRepost = isRoot && post.isRoot && post.visibility == PostVisibility.Public,
                showShare = isRoot && post.isRoot && post.visibility == PostVisibility.Public,
            )
        }

        if (isRoot) {
            post.repostContext?.let { context ->
                RepostContextStack(
                    context = context,
                    onReposterClick = onReposterClick,
                    modifier =
                        Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = PostAvatarSize / 2 - 10.dp),
                )
            }
        }
    }
}
