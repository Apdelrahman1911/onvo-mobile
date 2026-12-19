package me.onvo.presentation.feature.generic

/** Long questions can fill the viewport; shorter rows must show at least 60% of their height. */
fun isInboxRowReadable(offset: Int, size: Int, viewportStart: Int, viewportEnd: Int): Boolean {
    val viewportHeight = viewportEnd - viewportStart
    if (size <= 0 || viewportHeight <= 0) return false
    val visible = (minOf(offset + size, viewportEnd) - maxOf(offset, viewportStart)).coerceAtLeast(0)
    return visible.toLong() * 5 >= minOf(size, viewportHeight).toLong() * 3
}
