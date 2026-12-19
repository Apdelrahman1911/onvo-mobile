package me.onvo.ui.feature.qr

import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import me.onvo.platform.system.DesktopGallerySaver

/**
 * Verifies the Desktop leg of the QR "Download" pipeline: [DesktopGallerySaver] writes
 * PNG bytes to a real file (pure I/O — host-verifiable here).
 *
 * The off-screen render + Skia PNG encode ([Painter.renderToPngBytes] / [toPngBytes]) needs
 * the Skia *native* runtime, which a compose-*library* unit-test JVM doesn't bundle (only the
 * graphical app and `runDesktopComposeUiTest` do). That leg is therefore verified by the
 * QrCardRoot screenshot harness, which renders the real qrose painter and saves it.
 */
class QrSaveDesktopTest {
    private val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    // 1x1 transparent PNG — exercises the saver without depending on Skia.
    private val onePxPng: ByteArray =
        Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==",
        )

    @Test
    fun `DesktopGallerySaver writes a PNG file`() = runBlocking {
        val saved = DesktopGallerySaver().savePng(onePxPng, "onvo-qr-test-save")
        assertNotNull(saved, "savePng returned null")
        val file = File(saved)
        try {
            assertTrue(file.exists() && file.length() > 0, "saved file missing/empty: $saved")
            val head = file.readBytes().copyOfRange(0, pngMagic.size)
            assertTrue(head.contentEquals(pngMagic), "saved file is not a PNG")
        } finally {
            file.delete()
        }
    }
}
