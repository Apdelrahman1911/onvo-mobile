package me.onvo.ui.feature.qr

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * Encodes an [ImageBitmap] to PNG bytes. Desktop/iOS use Skia (`asSkiaBitmap`);
 * Android uses `Bitmap.compress`.
 */
internal expect fun ImageBitmap.toPngBytes(): ByteArray?

/**
 * Renders a [Painter] (the qrose QR painter) off-screen onto a white [sizePx]² canvas
 * and returns the PNG bytes — used by the QR card's "Download" action. No composition
 * is required, so this can run on a click without capturing the on-screen node.
 */
internal fun Painter.renderToPngBytes(sizePx: Int = DEFAULT_QR_EXPORT_PX): ByteArray? = try {
    val bitmap = ImageBitmap(sizePx, sizePx)
    val canvas = Canvas(bitmap)
    val size = Size(sizePx.toFloat(), sizePx.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, size) {
        drawRect(Color.White)
        with(this@renderToPngBytes) { draw(size) }
    }
    bitmap.toPngBytes()
} catch (t: Throwable) {
    null
}

private const val DEFAULT_QR_EXPORT_PX = 1024
