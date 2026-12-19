package me.onvo.ui.feature.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import me.onvo.platform.storage.LocalFileReader
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Rect
import org.jetbrains.skia.EncodedImageFormat

actual suspend fun preparePostPhoto(localPath: String): ByteArray = withContext(Dispatchers.Default) {
    val bytes = checkNotNull(LocalFileReader().readBytes(localPath))
    require(bytes.size in 1..10 * 1024 * 1024)
    Image.makeFromEncoded(bytes).use { image ->
        var limit = 1600
        repeat(10) {
            ensureActive()
            val (width, height) = photoDimensions(image.width, image.height, limit)
            Surface.makeRasterN32Premul(width, height).use { surface ->
                surface.canvas.drawImageRect(image, Rect.makeWH(width.toFloat(), height.toFloat()))
                val png = surface.makeImageSnapshot().use { it.encodeToData(EncodedImageFormat.PNG)?.bytes }
                if (png != null && png.size <= 3 * 1024 * 1024) return@withContext png
            }
            limit = (limit * .75).toInt().coerceAtLeast(64)
        }
    }
    error("Photo could not be prepared")
}

internal actual suspend fun saveMessageImage(bytes: ByteArray, mimeType: String, filename: String, isCurrent: () -> Boolean): Boolean {
    if (!isCurrent()) return false
    val png = Image.makeFromEncoded(bytes).use { it.encodeToData(EncodedImageFormat.PNG)?.bytes } ?: return false
    return isCurrent() && me.onvo.platform.system.GallerySaverFactory().create().savePng(png, filename.substringBeforeLast('.') + ".png") != null
}
