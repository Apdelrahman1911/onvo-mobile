package me.onvo.ui.common

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Compact relative time like "Just now", "5m", "2h", "3d", "12w".
 * RN parity: `utils/Helps.js#formatRelative`.
 */
fun relativeTime(
    then: Instant,
    now: Instant = Clock.System.now(),
): String {
    val delta = now - then
    return when {
        delta < 60.seconds -> "Just now"
        delta < 1.hours -> "${delta.inWholeMinutes}m"
        delta < 1.days -> "${delta.inWholeHours}h"
        delta < 7.days -> "${delta.inWholeDays}d"
        delta < 30.days -> "${delta.inWholeDays / 7}w"
        delta < 365.days -> "${delta.inWholeDays / 30}mo"
        else -> "${delta.inWholeDays / 365}y"
    }
}
