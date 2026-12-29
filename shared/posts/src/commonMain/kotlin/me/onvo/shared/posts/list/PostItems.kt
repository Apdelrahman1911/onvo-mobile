package me.onvo.shared.posts.list

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import me.onvo.core.paging.PagedPhase
import me.onvo.core.paging.PagedState
import me.onvo.design.media.rememberImagePrefetcher
import me.onvo.design.theme.OnvoSize
import me.onvo.domain.posts.Post
import me.onvo.domain.posts.PostMedia
import me.onvo.shared.posts.card.PostCard

/** What every row of posts has in common, so that a lazy list reuses its parts. */
object PostRow {
    const val POST = "post"
    const val EXTRA = "post-extra"
    const val END = "post-end"
    private const val PREFIX = "post/"

    fun key(post: Post): String = PREFIX + post.id

    /** The message behind the key of a row, or null for any other row. */
    fun messageId(key: Any): String? = (key as? String)?.takeIf { it.startsWith(PREFIX) }?.substring(PREFIX.length)
}

/**
 * The rows of a list of posts with every state it can be in: skeletons, an error with a way to try
 * again, nothing at all, and the end. For the lazy list of a page that also has other rows, such as
 * the header of a profile. Everything else uses [PostList].
 *
 * @param extra rows of the screen between the posts, by the number of posts above them. The key
 * has to stay the same while the list grows.
 */
fun LazyListScope.postItems(
    state: PagedState<Post>,
    events: PostListEvents,
    extra: Map<Int, @Composable LazyItemScope.() -> Unit> = emptyMap(),
    empty: @Composable () -> Unit = { NoPosts() },
) {
    val posts = state.items
    if (posts.isEmpty()) {
        item(key = "post-placeholder", contentType = PostRow.EXTRA) { PostPlaceholder(state.phase, events.onRetry, empty) }
        return
    }
    var from = 0
    for (to in (extra.keys.filter { it in 1..posts.size }.sorted() + posts.size).distinct()) {
        val first = from
        items(to - first, key = { PostRow.key(posts[first + it]) }, contentType = { PostRow.POST }) { offset ->
            PostListRow(posts, first + offset, events)
        }
        extra[to]?.let { row -> item(key = "post-extra-$to", contentType = PostRow.EXTRA, content = row) }
        from = to
    }
    item(key = "post-end", contentType = PostRow.END) {
        PostListEnd(state, events.onRetryMore)
    }
}

@Composable
private fun LazyItemScope.PostListRow(
    posts: ImmutableList<Post>,
    index: Int,
    events: PostListEvents,
) {
    val post = posts[index]
    LaunchedEffect(post.id) { events.onShown(post) }
    PostCard(post, Modifier.animateItem(fadeInSpec = null).readable())
}

/** A column that is comfortable to read on tablets and in landscape. */
fun Modifier.readable(): Modifier = fillMaxWidth().wrapContentWidth().widthIn(max = OnvoSize.readable).fillMaxWidth()

@Composable
internal fun PostPlaceholder(
    phase: PagedPhase,
    onRetry: () -> Unit,
    empty: @Composable () -> Unit,
) {
    when (phase) {
        PagedPhase.Idle, PagedPhase.Loading -> PostSkeletons()
        is PagedPhase.Failed -> PostListFailure(phase.error, onRetry)
        PagedPhase.Loaded -> empty()
    }
}

/**
 * Single list-level image prefetcher that waits for fast flings to settle before decoding upcoming
 * post media, avoiding per-row coroutine/decode storms during active scrolling.
 */
@Composable
internal fun PrefetchPostMedia(
    posts: ImmutableList<Post>,
    listState: LazyListState,
) {
    if (posts.isEmpty()) return
    val prefetch = rememberImagePrefetcher(prefetchSize)
    LaunchedEffect(posts, listState, prefetch) {
        snapshotFlow {
            if (listState.isScrollInProgress) {
                null
            } else {
                listState.layoutInfo.visibleItemsInfo
                    .lastOrNull { PostRow.messageId(it.key) != null }
                    ?.let { PostRow.messageId(it.key) }
            }
        }.distinctUntilChanged().collectLatest { lastVisibleId ->
            if (lastVisibleId == null) return@collectLatest
            val idx = posts.indexOfFirst { it.id == lastVisibleId }
            if (idx < 0) return@collectLatest
            val urls = (idx + 1..idx + PREFETCHED).mapNotNull { posts.getOrNull(it)?.media?.picture }
            if (urls.isNotEmpty()) prefetch(urls)
        }
    }
}

private const val PREFETCHED = 3
private val prefetchSize = DpSize(340.dp, 255.dp)

private val PostMedia.picture: String?
    get() =
        when (this) {
            is PostMedia.Image -> url
            is PostMedia.Drawing -> url
            is PostMedia.Movie -> backdrop ?: poster
            else -> null
        }
