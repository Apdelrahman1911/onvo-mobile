package me.onvo.ui.feature.misc

import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostThread

/** Rail indices and [depth] are visual levels, capped at two indents. */
data class ThreadLayoutRow(
    val post: Post,
    val parent: Post?,
    val depth: Int,
    val isContext: Boolean,
    val isRoot: Boolean,
    /** Vertical rails from the row's top to its avatar centre. */
    val connectorAbove: Set<Int>,
    /** Vertical rails from the avatar centre to the row's bottom. */
    val connectorBelow: Set<Int>,
    /** Incoming elbow starts on this parent rail and ends at this row's depth. */
    val branchFromDepth: Int?,
    val showDivider: Boolean,
    /** Loaded, deduplicated direct children; never the server's total descendant count. */
    val directReplyCount: Int,
    val isExpanded: Boolean,
)

private const val MAX_VISUAL_DEPTH = 2
private val railSets = List(1 shl (MAX_VISUAL_DEPTH + 1)) { mask ->
    buildSet { for (depth in 0..MAX_VISUAL_DEPTH) if ((mask and (1 shl depth)) != 0) add(depth) }
}
private data class ThreadWalk(val index: Int, val depth: Int, val continuingRails: Int)
private data class ThreadGraph(
    val root: Post,
    val context: Map<String, Post>,
    val comments: List<Post>,
    val indices: Map<String, Int>,
    val known: Map<String, Post>,
    val parents: IntArray,
    val resolvedParents: Array<Post?>,
)

/**
 * Build one canonical root section followed by visible, parent-first comment subtrees.
 *
 * Previous context keeps its server order; an embedded question is appended if
 * absent. Roots, context and duplicate replies appear once. Invalid parent IDs
 * stay unknown; a cycle loses one incoming edge, never gains an invented parent.
 * The functional parent graph is normalized and walked iteratively in O(n) time
 * and memory. Rail masks have three bits even for arbitrarily deep threads.
 * Top-level comments are always visible. Expanding a comment reveals its direct
 * children; each child keeps its own expansion choice. Hidden rows emit no rails.
 */
fun buildThreadLayout(thread: PostThread, expandedIds: Set<String> = emptySet()): List<ThreadLayoutRow> {
    val graph = normalizeThread(thread)
    val root = graph.root
    val context = graph.context
    val comments = graph.comments
    val parents = graph.parents
    val resolvedParents = graph.resolvedParents

    // Reverse sibling links let a LIFO walk retain the original server order,
    // without allocating a child list or ancestor list for every deep-chain row.
    val lastChild = IntArray(comments.size) { -1 }
    val previousSibling = IntArray(comments.size) { -1 }
    val roots = ArrayList<Int>()
    val childCounts = HashMap<String, Int>()
    for (index in comments.indices) {
        resolvedParents[index]?.id?.let { id -> childCounts[id] = (childCounts[id] ?: 0) + 1 }
        val parent = parents[index]
        if (parent < 0) roots.add(index)
        else { previousSibling[index] = lastChild[parent]; lastChild[parent] = index }
    }

    val rows = ArrayList<ThreadLayoutRow>(context.size + roots.size + 1)
    context.values.forEachIndexed { index, post ->
        rows.add(ThreadLayoutRow(post, post.replyToId?.let(graph.known::get), 0, isContext = true, isRoot = false,
            connectorAbove = if (index == 0) railSets[0] else railSets[1], connectorBelow = railSets[1],
            branchFromDepth = null, showDivider = false,
            directReplyCount = childCounts[post.id] ?: 0, isExpanded = true))
    }
    rows.add(ThreadLayoutRow(root, root.replyToId?.let(graph.known::get), 0, isContext = false, isRoot = true,
        connectorAbove = if (context.isEmpty()) railSets[0] else railSets[1], connectorBelow = railSets[0],
        branchFromDepth = null, showDivider = true,
        directReplyCount = childCounts[root.id] ?: 0, isExpanded = true))

    val pending = ArrayDeque<ThreadWalk>()
    for (branch in roots) {
        pending.addLast(ThreadWalk(branch, 0, 0))
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            val post = comments[current.index]
            val directReplyCount = childCounts[post.id] ?: 0
            val expanded = directReplyCount > 0 && post.id in expandedIds
            val visualDepth = current.depth.coerceAtMost(MAX_VISUAL_DEPTH)
            val parentDepth = if (current.depth == 0) null else (current.depth - 1).coerceAtMost(MAX_VISUAL_DEPTH)
            val incoming = parentDepth?.let { 1 shl it } ?: 0
            val below = current.continuingRails or (if (expanded) (1 shl visualDepth) else 0)
            rows.add(ThreadLayoutRow(post, resolvedParents[current.index], visualDepth,
                isContext = false, isRoot = false, connectorAbove = railSets[current.continuingRails or incoming],
                connectorBelow = railSets[below], branchFromDepth = parentDepth, showDivider = false,
                directReplyCount = directReplyCount, isExpanded = expanded))
            if (expanded) {
                var child = lastChild[current.index]
                while (child >= 0) {
                    val continuation = current.continuingRails or (if (child != lastChild[current.index]) (1 shl visualDepth) else 0)
                    pending.addLast(ThreadWalk(child, current.depth + 1, continuation))
                    child = previousSibling[child]
                }
            }
        }
        // A divider belongs to the visible subtree's final row, never between siblings.
        rows[rows.lastIndex] = rows.last().copy(showDivider = true)
    }
    return rows
}

/**
 * Comment IDs to expand so [targetId] is visible. The target itself stays closed.
 * Uses exactly the layout's normalized parent graph, including its deterministic
 * cycle cut; missing parents, context and the canonical root need no expansion.
 */
fun expansionPath(thread: PostThread, targetId: String): Set<String> {
    val graph = normalizeThread(thread)
    val target = graph.indices[targetId] ?: return emptySet()
    val ancestors = linkedSetOf<String>()
    var parent = graph.parents[target]
    while (parent >= 0) {
        ancestors.add(graph.comments[parent].id)
        parent = graph.parents[parent]
    }
    return ancestors
}

private fun normalizeThread(thread: PostThread): ThreadGraph {
    val root = thread.root
    val context = linkedMapOf<String, Post>()
    thread.previous.forEach { if (it.id != root.id && it.id !in context) context[it.id] = it }
    // Replace a duplicate context payload with the canonical embedded question,
    // keeping its existing position in the ordered context chain.
    root.question?.let { if (it.id != root.id) context[it.id] = it }

    val commentsById = linkedMapOf<String, Post>()
    thread.replies.forEach { post ->
        if (post.id != root.id && post.id !in context && post.id !in commentsById) commentsById[post.id] = post
    }
    val comments = commentsById.values.toList()
    val indices = HashMap<String, Int>(comments.size)
    comments.forEachIndexed { index, post -> indices[post.id] = index }
    val known = HashMap<String, Post>(context.size + comments.size + 1)
    known.putAll(context); known.putAll(commentsById); known[root.id] = root

    val parents = IntArray(comments.size) { index -> comments[index].replyToId?.let(indices::get) ?: -1 }
    val resolvedParents = Array<Post?>(comments.size) { index -> comments[index].replyToId?.let(known::get) }
    val colors = ByteArray(comments.size)
    val path = IntArray(comments.size)
    for (start in comments.indices) {
        if (colors[start].toInt() != 0) continue
        var node = start
        var length = 0
        while (node >= 0 && colors[node].toInt() == 0) {
            colors[node] = 1
            path[length++] = node
            node = parents[node]
        }
        if (node >= 0 && colors[node].toInt() == 1) {
            // Choose the first server-ordered member of this cycle as its root.
            // A tail encountered before the cycle stays attached to its parent.
            var cut = node
            var member = parents[node]
            while (member != node) {
                if (member < cut) cut = member
                member = parents[member]
            }
            parents[cut] = -1
            resolvedParents[cut] = null
        }
        for (index in 0 until length) colors[path[index]] = 2
    }

    return ThreadGraph(root, context, comments, indices, known, parents, resolvedParents)
}
