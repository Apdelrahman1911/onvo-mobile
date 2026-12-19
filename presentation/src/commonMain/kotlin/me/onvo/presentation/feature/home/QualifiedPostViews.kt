package me.onvo.presentation.feature.home

import kotlinx.coroutines.*
import me.onvo.core.result.AppResult
import me.onvo.domain.feature.feed.PostInteractionStore
import me.onvo.domain.feature.feed.PostVisibility
import me.onvo.domain.repository.FeedRepository

/** Visibility is supplied only while the screen is resumed, at >=50% of the row. */
class QualifiedPostViews(
    private val scope: CoroutineScope,
    private val feed: FeedRepository,
    private val store: PostInteractionStore,
) {
    private var visible = emptySet<String>()
    private val counted = mutableSetOf<String>()
    private val qualifying = mutableMapOf<String, Job>()
    private val waiting = mutableSetOf<String>()
    private var batch: Job? = null
    private var version = store.sessionVersion

    fun visible(ids: Set<String>) {
        if (version != store.sessionVersion) { clear(); version = store.sessionVersion }
        visible = ids.filter { store.posts.value[it]?.let { post -> post.isRoot && post.visibility == PostVisibility.Public } == true }.take(50).toSet()
        qualifying.keys.filter { it !in visible }.forEach { qualifying.remove(it)?.cancel() }
        visible.filter { it !in counted && it !in qualifying && it !in waiting }.forEach { id ->
            qualifying[id] = scope.launch {
                delay(1000)
                if (id in visible && version == store.sessionVersion) { waiting += id; scheduleBatch() }
                qualifying.remove(id)
            }
        }
        if (waiting.isNotEmpty()) scheduleBatch()
    }

    private fun scheduleBatch() {
        if (batch?.isActive == true) return
        batch = scope.launch {
            delay(120)
            val ids = waiting.filter { store.posts.value[it]?.let { p -> p.isRoot && p.visibility == PostVisibility.Public } == true }.take(50)
            waiting.clear()
            if (ids.isEmpty()) return@launch
            val session = version
            if (session != store.sessionVersion) return@launch
            val result = feed.recordViews(ids)
            if (session != store.sessionVersion) return@launch
            if (result is AppResult.Success) { counted += ids; store.updateViews(result.value) }
            else waiting.addAll(ids)
            batch = null
            if (result is AppResult.Success && waiting.isNotEmpty()) scheduleBatch()
        }
    }

    fun clear() {
        qualifying.values.forEach { it.cancel() }; qualifying.clear()
        batch?.cancel(); batch = null
        counted.clear(); waiting.clear(); visible = emptySet()
    }
}
