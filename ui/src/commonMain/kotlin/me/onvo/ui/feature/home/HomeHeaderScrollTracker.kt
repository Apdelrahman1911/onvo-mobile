package me.onvo.ui.feature.home

import kotlin.math.abs

/**
 * Header visibility decisions without inventing a fixed pixel height for list rows.
 * Within one row, small movements accumulate until the existing 20px threshold.
 * Across row boundaries the index determines direction, regardless of image height.
 */
internal class HomeHeaderScrollTracker {
    private var lastIndex = 0
    private var lastOffset = 0

    /** Returns a new visibility decision, or null while movement stays below threshold. */
    fun update(index: Int, offset: Int): Boolean? {
        val indexDirection = index.compareTo(lastIndex)
        val offsetDelta = offset.toLong() - lastOffset.toLong()
        if (indexDirection == 0 && abs(offsetDelta) <= 20L) return null

        lastIndex = index
        lastOffset = offset
        return when {
            indexDirection < 0 || (indexDirection == 0 && offsetDelta < 0) -> true
            index > 0 || offset > 50 -> false
            else -> null
        }
    }
}
