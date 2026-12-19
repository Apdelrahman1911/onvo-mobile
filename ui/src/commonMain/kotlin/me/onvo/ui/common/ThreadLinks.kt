package me.onvo.ui.common

import me.onvo.domain.feature.feed.Post

/** Public URLs use the post container ID. Comment IDs are local anchors. */
internal fun threadUrl(postId: String): String = "https://onvo.me/thread/$postId"

internal fun Post.threadUrl(): String = threadUrl(threadId ?: id) +
    if (!isRoot && threadId != null) "#reply-$id" else ""
