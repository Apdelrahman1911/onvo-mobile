package me.onvo.ui.image

import coil3.PlatformContext
import java.io.File

// Desktop has no app-scoped cache dir; use a stable subdir of the system temp dir.
actual fun imageCacheDirPath(context: PlatformContext): String? =
    File(System.getProperty("java.io.tmpdir"), "onvo_image_cache").absolutePath
