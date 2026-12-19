package me.onvo.ui.image

import coil3.PlatformContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

// iOS Caches directory (~/Library/Caches) — the standard location for an evictable image cache.
actual fun imageCacheDirPath(context: PlatformContext): String? {
    val caches = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).firstOrNull() as? String
    return caches?.let { "$it/onvo_image_cache" }
}
