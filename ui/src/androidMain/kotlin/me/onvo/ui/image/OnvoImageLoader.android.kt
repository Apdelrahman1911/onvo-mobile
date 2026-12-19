package me.onvo.ui.image

import coil3.PlatformContext
import java.io.File

// On Android `coil3.PlatformContext` is the Android `Context`, so its app cache dir is available.
actual fun imageCacheDirPath(context: PlatformContext): String? = File(context.cacheDir, "onvo_image_cache").absolutePath
