package me.onvo.ui.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import me.onvo.domain.feature.feed.MediaKind
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostMedia
import me.onvo.domain.feature.feed.TrackPreview
import me.onvo.ui.common.onvoText
import me.onvo.domain.repository.AuthRepository
import me.onvo.ui.common.LinkifiedText
import androidx.compose.ui.text.style.TextDirection
import me.onvo.ui.theme.OnvoTheme
import me.onvo.ui.feature.media.MessageImage
import me.onvo.ui.common.onvoText
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject

@Composable
fun PostContentRender(
    content: PostContent,
    onMovieView: (() -> Unit)? = null,
    // RN parity (`PostItem.jsx:118` `numberOfLines={!isPerview ? 10 : null}`): feed bodies clamp to
    // 10 lines; the focused post in the detail screen passes Int.MAX_VALUE to render in full.
    bodyMaxLines: Int = 10,
    onMentionClick: ((String) -> Unit)? = null,
    // RN's inbox `MessageContent.jsx` renders `message.text` itself and hands `MediaRender` only the
    // `media_content` (no text). The inbox card therefore passes `false` so this shared renderer draws
    // the media card WITHOUT its caption — otherwise the body text renders twice (once as the message
    // body, once as the card caption). Feed/thread/profile keep the default `true`.
    includeCaption: Boolean = true,
    messageId: String? = null,
) {
    when (content) {
        is PostContent.Text -> if (includeCaption) BodyText(content.text, bodyMaxLines, onMentionClick)
        is PostContent.Media -> {
            if (includeCaption) {
                content.text?.takeIf { it.isNotBlank() }?.let {
                    BodyText(it, bodyMaxLines, onMentionClick)
                }
            }
            PostMediaCarousel(content.media, messageId)
        }
        is PostContent.Music -> {
            if (includeCaption) {
                content.text?.takeIf { it.isNotBlank() }?.let {
                    BodyText(it, bodyMaxLines, onMentionClick)
                }
            }
            if (content.track.title.isBlank()) UnavailableAttachment() else TrackCard(content.track)
        }
        is PostContent.Drawing -> {
            if (includeCaption) {
                content.text?.takeIf { it.isNotBlank() }?.let {
                    BodyText(it, bodyMaxLines, onMentionClick)
                }
            }
            // RN parity (`components/posts/MediaRender.jsx` DrawingLayout `drawingContainer`/`drawingImage`):
            // 2:1 aspect, 15dp radius, a 1px lightBorder outline (no fill), `resizeMode: contain` (Fit),
            // with a "verified art" badge in the top-right.
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 160.dp)
                    .aspectRatio(2f)
                    .clip(RoundedCornerShape(15.dp))
                    .border(1.dp, OnvoTheme.colors.threadBorder, RoundedCornerShape(15.dp)),
            ) {
                MessageImage(
                    url = content.imageUrl,
                    messageId = messageId,
                    description = onvoText("Open drawing", "فتح الرسم"),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    readyOverlay = {
                        // RN `MediaRender.jsx:53-59` DrawingLayout "verified art" badge: the pen-ruler glyph
                        // (tinted white) in a dark translucent pill, top-right. Falls back to a ✓ glyph when
                        // the drawable isn't wired (previews/tests).
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                // RN `verifyArt`: marginTop 8 / marginRight 10, a fixed 25dp rounded (r15) badge.
                                .padding(top = 8.dp, end = 10.dp)
                                .size(25.dp)
                                .clip(RoundedCornerShape(15.dp))
                                // M30: RN `verifyArt` badge is a dark translucent pill (rgba(0,0,0,0.25)),
                                // not the brand-purple accent.
                                .background(Color.Black.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val verifiedArt = LocalPostFooterIcons.current?.drawingVerified
                            if (verifiedArt != null) {
                                Image(
                                    painter = painterResource(verifiedArt),
                                    contentDescription = "Verified art",
                                    colorFilter = ColorFilter.tint(Color.White),
                                    // RN `verifyArtIcon`: 15×15.
                                    modifier = Modifier.size(15.dp),
                                )
                            } else {
                                Text("✓", color = Color.White, style = OnvoTheme.typography.labelSmall)
                            }
                        }
                    },
                )
            }
        }
        is PostContent.Code -> {
            if (includeCaption) {
                content.text?.takeIf { it.isNotBlank() }?.let {
                    BodyText(it, bodyMaxLines, onMentionClick)
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(OnvoTheme.colors.surfaceVariant)
                    .padding(OnvoTheme.spacing.md),
            ) {
                Text(
                    content.code,
                    color = OnvoTheme.colors.onSurface,
                    style = OnvoTheme.typography.bodySmall,
                )
            }
        }
        is PostContent.Repost -> {
            if (includeCaption) {
                content.text?.takeIf { it.isNotBlank() }?.let {
                    BodyText(it, bodyMaxLines, onMentionClick)
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    // M30: RN quote/repost block is a 1px lightBorder outline, not a filled surface.
                    .border(1.dp, OnvoTheme.colors.threadBorder, RoundedCornerShape(12.dp))
                    .padding(OnvoTheme.spacing.md),
            ) {
                Column {
                    Text(
                        "@${content.originalPost.authorUsername}",
                        color = OnvoTheme.colors.onSurfaceVariant,
                        style = OnvoTheme.typography.headerHandle.copy(textDirection = TextDirection.Ltr),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    LinkifiedText(
                        content.originalPost.excerpt,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4,
                    )
                    // Source media uses the original message's authorization and download ID.
                    content.originalPost.content?.takeUnless { it is PostContent.Repost || it is PostContent.Text }?.let { original ->
                        PostContentRender(original, onMovieView = onMovieView, bodyMaxLines = bodyMaxLines, onMentionClick = onMentionClick, includeCaption = false, messageId = content.originalPost.id)
                    }
                }
            }
        }
        is PostContent.Movie -> {
            if (includeCaption) {
                content.text?.takeIf { it.isNotBlank() }?.let {
                    BodyText(it, bodyMaxLines, onMentionClick)
                }
            }
            if (content.movie.title.isBlank()) UnavailableAttachment() else MovieCard(content.movie, onViewClicked = onMovieView)
        }
    }
}

/**
 * Each body paragraph follows its content direction; the surrounding avatar rail keeps the app layout direction.
 */
@Composable
private fun UnavailableAttachment() {
    BodyText(onvoText("This attachment is unavailable.", "هذا المرفق غير متاح."))
}

@Composable
private fun BodyText(
    text: String,
    maxLines: Int = Int.MAX_VALUE,
    onMentionClick: ((String) -> Unit)? = null,
) {
    LinkifiedText(
        text = text,
        style = LocalTextStyle.current,
        modifier = Modifier.fillMaxWidth(),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onMentionClick = onMentionClick,
    )
}

@Composable
private fun PostMediaCarousel(media: List<PostMedia>, messageId: String?) {
    if (media.size == 1) {
        SingleMedia(media.first(), Modifier.fillMaxWidth(), messageId)
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(OnvoTheme.spacing.sm)) {
            // M10: key by index+url. PostMedia has no id and a single post can legitimately
            // carry duplicate URLs (same image attached twice) — keying by `url` alone throws
            // "Key was already used" and crashes the feed. The index makes the key unique.
            itemsIndexed(media, key = { index, item -> "$index:${item.url}" }) { _, item ->
                SingleMedia(item, Modifier.height(220.dp).aspectRatio(1f), messageId, useIntrinsicAspect = false)
            }
        }
    }
}

private data class MediaAspectMemo(val messageId: String?, val url: String, val session: Long, val aspect: Float)

private val MediaAspectMemoSaver = listSaver<MediaAspectMemo, Any>(
    save = { listOf(it.messageId.orEmpty(), it.url, it.session, it.aspect) },
    restore = { MediaAspectMemo((it[0] as String).takeIf(String::isNotEmpty), it[1] as String, it[2] as Long, it[3] as Float) },
)

@Composable
private fun SingleMedia(
    item: PostMedia,
    modifier: Modifier,
    messageId: String?,
    useIntrinsicAspect: Boolean = true,
    auth: AuthRepository = koinInject(),
) {
    val generation by auth.sessionGeneration.collectAsState()
    // Lazy-list reuse retains only dimensions, never pixels or authorization, for this image/session.
    var memo by rememberSaveable(messageId, item.url, generation, stateSaver = MediaAspectMemoSaver) {
        mutableStateOf(MediaAspectMemo(messageId, item.url, generation, 0f))
    }
    // Saved-state restoration itself does not validate rememberSaveable's inputs.
    val inferredAspect = memo.aspect.takeIf {
        memo.messageId == messageId && memo.url == item.url && memo.session == generation && it.isFinite() && it > 0f
    }
    val w = item.width
    val h = item.height
    val declaredAspect = if (w != null && h != null && w > 0 && h > 0) w.toFloat() / h.toFloat() else null
    // Even a valid 1×1600 PNG must fit a bounded lazy-row preview. Fit keeps its full content,
    // while the image viewer provides detail; normal photos retain their natural proportions.
    val aspect = if (useIntrinsicAspect && item.kind != MediaKind.Video)
        (declaredAspect ?: inferredAspect ?: 1f).coerceAtLeast(0.5f)
        else declaredAspect?.coerceIn(0.5f, 2f) ?: 1f
    Box(
        modifier
            .heightIn(min = 160.dp)
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(12.dp))
            .background(OnvoTheme.colors.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (item.kind == MediaKind.Video) {
            // This existing branch is a preview, not a native playback surface. Failures get
            // recovery controls instead of leaving a play icon over a blank region.
            MessageImage(item.url, description = onvoText("Video preview", "معاينة الفيديو"),
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, allowOpen = false,
                readyOverlay = {
                    Box(Modifier.clip(RoundedCornerShape(50)).background(OnvoTheme.colors.overlay).padding(OnvoTheme.spacing.md)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null,
                            tint = OnvoTheme.colors.onSurface, modifier = Modifier.size(24.dp))
                    }
                })
        } else {
            MessageImage(item.url, messageId, Modifier.fillMaxSize(), ContentScale.Fit,
                auth = auth,
                onImageSize = { size ->
                    if (useIntrinsicAspect && declaredAspect == null && inferredAspect == null && auth.sessionGeneration.value == generation) {
                        val ratio = size.width.toFloat() / size.height.toFloat()
                        if (ratio.isFinite() && ratio > 0f) memo = MediaAspectMemo(messageId, item.url, generation, ratio)
                    }
                },
            )
        }
        if (item.kind == MediaKind.Gif) {
            Box(
                Modifier
                    .padding(OnvoTheme.spacing.sm)
                    .clip(RoundedCornerShape(6.dp))
                    .background(OnvoTheme.colors.overlay)
                    .padding(horizontal = OnvoTheme.spacing.sm, vertical = OnvoTheme.spacing.xxs),
            ) {
                Text("GIF", color = OnvoTheme.colors.onSurface, style = OnvoTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun TrackCard(track: TrackPreview) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            // RN `musicContainer`: 1px lightBorder outline, radius 15, NO fill, overflow hidden — the
            // 75dp poster sits FLUSH at the left edge (clipped to the rounded corners), no padding.
            .border(1.dp, OnvoTheme.colors.threadBorder, RoundedCornerShape(15.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // RN `musicPoster`: a flush 75dp square (clipped by the row's rounded corners), with a faint
        // lightBorder fallback fill behind a missing/loading cover (issue #5). No separate radius.
        Box(
            Modifier
                .size(75.dp)
                .background(OnvoTheme.colors.threadBorder),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = "Track artwork",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    "♪",
                    color = OnvoTheme.colors.onSurfaceVariant,
                    style = OnvoTheme.typography.titleMedium,
                )
            }
        }
        // RN `ArtistsTitleContainer` marginLeft 15.
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = OnvoTheme.colors.onSurface,
                // RN `songText`: 13sp / lineHeight 20 (regular weight) — NOT titleSmall (16sp SemiBold).
                fontSize = 13.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    track.artist,
                    // RN `songArtist`: the same 13sp `songText`, title colour (white) at 0.5 opacity, marginTop 2.
                    color = OnvoTheme.colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        // RN `playButton`: a 35dp transparent tap area (marginRight 10) holding the 24dp white play
        // glyph. RN's `MediaRender` MusicLayout uses the `loading play-43...png` PNG; wire it via
        // LocalPostFooterIcons (same pattern as the drawing badge / footer icons). Falls back to the
        // Material play glyph when the local is unbound (previews/tests). RN swaps to a pause glyph
        // while the track is playing — feed playback state is deferred (D-3), so only the default shows.
        Box(
            Modifier
                .padding(end = 10.dp)
                .size(35.dp),
            contentAlignment = Alignment.Center,
        ) {
            val playIcon = LocalPostFooterIcons.current?.musicPlay
            if (playIcon != null) {
                Image(
                    painter = painterResource(playIcon),
                    contentDescription = "Play",
                    colorFilter = ColorFilter.tint(OnvoTheme.colors.onSurface),
                    modifier = Modifier.size(24.dp),
                )
            } else {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "Play",
                    tint = OnvoTheme.colors.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}
