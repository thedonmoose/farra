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
    fun nearestEdgeUsesPillCenter() {
        assertEquals(PillEdge.LEFT, nearestEdge(100, bounds))
        assertEquals(PillEdge.RIGHT, nearestEdge(600, bounds))
        assertEquals(PillEdge.LEFT, nearestEdge(449, bounds))
        assertEquals(PillEdge.RIGHT, nearestEdge(450, bounds))
    }

    @Test
    fun snapRemembersEdgeAndYFraction() {
        val placement = snapToEdge(x = 700, y = 280, bounds = bounds)
        assertEquals(PillEdge.RIGHT, placement.edge)
        assertEquals(0.5f, placement.yFraction, 1e-6f)
        assertEquals(PillPosition(890, 280), positionFor(placement, bounds))
    }

    @Test
    fun snapClampsOutOfRangeY() {
        assertEquals(0f, snapToEdge(0, -100, bounds).yFraction, 1e-6f)
        assertEquals(1f, snapToEdge(0, 9999, bounds).yFraction, 1e-6f)
    }

    @Test
    fun positionForReappliesPlacementOnDifferentBounds() {
        val placement = PillPlacement(PillEdge.LEFT, 1f)
        val other = bounds.copy(displayWidth = 2000, displayHeight = 1000)
        assertEquals(PillPosition(10, 950), positionFor(placement, other))
    }

    @Test
    fun defaultPlacementIsRightEdgeMiddle() {
        assertEquals(PillPlacement(PillEdge.RIGHT, 0.5f), PillPlacement())
    }
}
