package com.thedonmoose.farra.restore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingPillGeometryTest {
    private val bounds = PillBounds(
        displayWidth = 1000,
        displayHeight = 600,
        pillWidth = 100,
        pillHeight = 40,
        margin = 10,
    )

    @Test
    fun tapWithinSlopIsTapAndBeyondIsDrag() {
        assertTrue(isTap(100f, 100f, 103f, 104f, touchSlop = 8f))
        assertFalse(isTap(100f, 100f, 110f, 100f, touchSlop = 8f))
    }

    @Test
    fun clampKeepsPillWithinMargins() {
        assertEquals(PillPosition(10, 10), clampPillPosition(-50, -5, bounds))
        assertEquals(PillPosition(890, 550), clampPillPosition(5000, 5000, bounds))
        assertEquals(PillPosition(300, 200), clampPillPosition(300, 200, bounds))
    }

    @Test
    fun boundsDegradeSafelyWhenDisplayIsSmallerThanPill() {
        val tiny = PillBounds(displayWidth = 50, displayHeight = 20, pillWidth = 100, pillHeight = 40, margin = 10)
        assertEquals(PillPosition(10, 10), clampPillPosition(30, 30, tiny))
    }

    @Test
    fun placementRoundTripsFreeXAndY() {
        val placement = placementFor(x = 300, y = 200, bounds = bounds)
        assertEquals(PillPosition(300, 200), positionFor(placement, bounds))
    }

    @Test
    fun placementIsNotSnappedToAnEdge() {
        val placement = placementFor(x = 450, y = 280, bounds = bounds)
        assertEquals(0.5f, placement.xFraction, 1e-6f)
        assertEquals(PillPosition(450, 280), positionFor(placement, bounds))
    }

    @Test
    fun placementClampsOutOfRangeXAndY() {
        val low = placementFor(-100, -100, bounds)
        assertEquals(0f, low.xFraction, 1e-6f)
        assertEquals(0f, low.yFraction, 1e-6f)
        val high = placementFor(9999, 9999, bounds)
        assertEquals(1f, high.xFraction, 1e-6f)
        assertEquals(1f, high.yFraction, 1e-6f)
    }

    @Test
    fun positionForReappliesPlacementOnDifferentBounds() {
        val placement = PillPlacement(xFraction = 0f, yFraction = 1f)
        val other = bounds.copy(displayWidth = 2000, displayHeight = 1000)
        assertEquals(PillPosition(10, 950), positionFor(placement, other))
    }

    @Test
    fun defaultPlacementIsRightEdgeSeventyPercentDown() {
        assertEquals(PillPlacement(1f, 0.7f), PillPlacement())
        assertEquals(PillPosition(890, 10 + (540 * 0.7f).toInt()), positionFor(PillPlacement(), bounds))
    }
}
