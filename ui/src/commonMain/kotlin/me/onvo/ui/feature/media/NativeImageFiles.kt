package me.onvo.ui.feature.media

import kotlin.math.min
import kotlin.math.roundToInt

/** Decode only a picked local image, orient it, then encode a static PNG <= 3 MiB. */
expect suspend fun preparePostPhoto(localPath: String): ByteArray

/** Save only freshly authorized bytes; account validity is rechecked before committing. */
internal expect suspend fun saveMessageImage(bytes: ByteArray, mimeType: String, filename: String, isCurrent: () -> Boolean): Boolean

internal fun photoDimensions(width: Int, height: Int, limit: Int = 1600): Pair<Int, Int> {
    require(width > 0 && height > 0 && limit > 0)
    val scale = min(1.0, min(limit.toDouble() / width, limit.toDouble() / height))
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}
