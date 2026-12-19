package me.onvo.ui.feature.media

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PhotoDimensionsTest {
    @Test fun boundsLargePhotosAndPreservesAspectWithoutUpscaling() {
        assertEquals(1600 to 1200, photoDimensions(8000, 6000))
        assertEquals(800 to 1600, photoDimensions(2000, 4000))
        assertEquals(640 to 480, photoDimensions(640, 480))
        assertEquals(1 to 1600, photoDimensions(1, 50000))
        assertEquals(1200 to 900, photoDimensions(1600, 1200, 1200))
    }
    @Test fun rejectsInvalidDecoderDimensions() {
        assertFailsWith<IllegalArgumentException> { photoDimensions(0, 100) }
        assertFailsWith<IllegalArgumentException> { photoDimensions(100, -1) }
        assertFailsWith<IllegalArgumentException> { photoDimensions(100, 100, 0) }
    }
}
