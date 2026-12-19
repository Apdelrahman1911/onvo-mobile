package me.onvo.domain.common

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Cursor type — matches RN backend pagination shape (ONVO_RN_OVERVIEW.md §8.3). */
sealed interface PageCursor {
    /**
     * Used for: posts (home timeline, category, user posts). Mirrors RN `usePosts.js`, which sends
     * `first_id`/`last_id` PLUS the matching timestamps `fs`/`ls` and paginates by them. The
     * timestamps are required: the backend's per-user posts route filters `WHERE date < :ls`, and
     * the production timeline uses the id+timestamp pair to seek older pages. Omitting `ls`/`fs`
     * (the old bug) made the server return the same first page forever, so load-more never advanced.
     */
    data class IdRange(
        val firstId: String? = null,
        val lastId: String? = null,
        /** Unix-seconds timestamp of the first item (RN `fs`). */
        val firstTimestamp: Long? = null,
        /** Unix-seconds timestamp of the last item (RN `ls`). */
        val lastTimestamp: Long? = null,
    ) : PageCursor

    /** Used for: followers, stories, notifications. */
    data class Offset(
        val offset: Int = 0,
        val limit: Int = 20,
    ) : PageCursor

    /** First page request. */
    data object FirstPage : PageCursor
}

data class PagedResult<T>(
    val items: ImmutableList<T>,
    val nextCursor: PageCursor?,
    val hasMore: Boolean,
    val feedSource: FeedSource? = null,
    val hasFollowing: Boolean? = null,
) {
    companion object {
        fun <T> empty(): PagedResult<T> = PagedResult(persistentListOf(), nextCursor = null, hasMore = false)
    }
}

enum class FeedSource { Following, Trending }
