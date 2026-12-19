package me.onvo.ui.feature.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeHeaderScrollTrackerTest {
    @Test fun forwardAcrossATallImageDoesNotMisreadTheBoundaryAsUpwardScrolling() {
        val tracker = HomeHeaderScrollTracker()
        assertEquals(false, tracker.update(3, 1_650))
        assertEquals(false, tracker.update(4, 5), "The previous 1000px-per-row estimate reversed this direction")
        assertNull(tracker.update(4, 15))
        assertEquals(false, tracker.update(4, 26))
    }

    @Test fun backwardIntoATallImageShowsTheHeaderEvenThoughThePixelOffsetIncreases() {
        val tracker = HomeHeaderScrollTracker()
        assertEquals(false, tracker.update(4, 8))
        assertEquals(true, tracker.update(3, 1_650))
        assertEquals(true, tracker.update(3, 1_625))
    }

    @Test fun shortRowsAndMultipleRowTransitionsKeepTheirActualDirection() {
        val tracker = HomeHeaderScrollTracker()
        assertEquals(false, tracker.update(2, 35))
        assertEquals(false, tracker.update(3, 0))
        assertEquals(false, tracker.update(7, 3))
        assertEquals(true, tracker.update(6, 40))
        assertEquals(true, tracker.update(2, 35))
    }

    @Test fun subThresholdMovementAccumulatesAndDoesNotFlickerTheHeader() {
        val tracker = HomeHeaderScrollTracker()
        assertEquals(false, tracker.update(2, 100))
        assertNull(tracker.update(2, 108))
        assertNull(tracker.update(2, 120))
        assertEquals(false, tracker.update(2, 121))
        assertNull(tracker.update(2, 113))
        assertNull(tracker.update(2, 101))
        assertEquals(true, tracker.update(2, 100))
        assertNull(tracker.update(2, 100))
    }

    @Test fun firstRowKeepsTheInitialTopThresholdAndRevealsOnReturn() {
        val tracker = HomeHeaderScrollTracker()
        assertNull(tracker.update(0, 0))
        assertNull(tracker.update(0, 20))
        assertNull(tracker.update(0, 21))
        assertNull(tracker.update(0, 50))
        assertNull(tracker.update(0, 51))
        assertEquals(false, tracker.update(0, 71))
        assertEquals(true, tracker.update(0, 49))
        assertEquals(true, tracker.update(0, 0))
    }

    @Test fun highItemIndicesDoNotOverflowAPixelCoordinateOrReverseDirection() {
        val tracker = HomeHeaderScrollTracker()
        assertEquals(false, tracker.update(3_000_000, 100))
        assertEquals(false, tracker.update(3_000_001, 0))
        assertEquals(true, tracker.update(3_000_000, 100))
    }
}
