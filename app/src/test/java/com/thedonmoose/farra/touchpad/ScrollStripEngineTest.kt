package com.thedonmoose.farra.touchpad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollStripEngineTest {

    private val actions = mutableListOf<TouchpadAction>()

    private fun engine(naturalScroll: Boolean = true, scrollSpeed: Float = 1f) = ScrollStripEngine(
        config = TouchpadConfig.fromDensity(density = 1f, naturalScroll = naturalScroll, scrollSpeed = scrollSpeed),
        listener = TouchpadActionListener { actions += it },
    )

    private fun totalVertical(): Int = actions.sumOf { (it as TouchpadAction.Scroll).vertical }

    @Test
    fun naturalScrollFollowsFingerDirection() {
        val strip = engine()
        strip.onDown(1L, 50f)
        strip.onMove(1L, 86f)
        assertEquals(listOf(TouchpadAction.Scroll(vertical = 2, horizontal = 0)), actions)

        actions.clear()
        strip.onMove(1L, 50f)
        assertEquals(listOf(TouchpadAction.Scroll(vertical = -2, horizontal = 0)), actions)
    }

    @Test
    fun naturalScrollOffInvertsDirection() {
        val strip = engine(naturalScroll = false)
        strip.onDown(1L, 50f)
        strip.onMove(1L, 86f)
        assertEquals(listOf(TouchpadAction.Scroll(vertical = -2, horizontal = 0)), actions)
    }

    @Test
    fun scrollSpeedScalesNotchesPerTravel() {
        for ((speed, expected) in listOf(0.5f to 5, 1f to 10, 2f to 20)) {
            actions.clear()
            val strip = engine(scrollSpeed = speed)
            strip.onDown(1L, 0f)
            strip.onMove(1L, 180.1f)
            assertEquals(expected, totalVertical())
        }
    }

    @Test
    fun matchesTwoFingerScrollStep() {
        val config = TouchpadConfig.fromDensity(density = 1f)
        val padActions = mutableListOf<TouchpadAction>()
        val pad = TouchpadGestureEngine(
            config = config,
            scheduler = object : LongPressScheduler {
                override fun schedule(delayMs: Long, action: () -> Unit) = Unit
                override fun cancel() = Unit
            },
            listener = TouchpadActionListener { padActions += it },
        )
        pad.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 0f, 0f)), 0L)
        pad.onFrame(FrameAction.POINTER_DOWN, listOf(PointerSample(0, 0f, 0f), PointerSample(1, 40f, 0f)), 5L)
        pad.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 0f, 100f), PointerSample(1, 40f, 100f)), 50L)

        val strip = engine()
        strip.onDown(1L, 0f)
        strip.onMove(1L, 100f)

        assertEquals(padActions, actions)
    }

    @Test
    fun smallMovesAccumulateIntoWholeNotches() {
        val strip = engine()
        strip.onDown(1L, 0f)
        repeat(40) { strip.onMove(1L, (it + 1) * 1f) }

        assertEquals(2, actions.size)
        assertEquals(2, totalVertical())
    }

    @Test
    fun tapEmitsNothing() {
        val strip = engine()
        strip.onDown(1L, 50f)
        strip.onMove(1L, 53f)
        assertTrue(strip.onUp(1L))
        assertTrue(actions.isEmpty())
    }

    @Test
    fun partialNotchDoesNotCarryIntoNextTouch() {
        val strip = engine()
        strip.onDown(1L, 0f)
        strip.onMove(1L, 17f)
        strip.onUp(1L)
        strip.onDown(2L, 0f)
        strip.onMove(2L, 2f)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun onlyFirstPointerScrolls() {
        val strip = engine()
        assertTrue(strip.onDown(1L, 0f))
        assertFalse(strip.onDown(2L, 0f))
        assertEquals(0f, strip.onMove(2L, 90f), 0f)
        assertFalse(strip.onUp(2L))
        assertEquals(36f, strip.onMove(1L, 36f), 0f)
        assertEquals(2, totalVertical())
    }

    @Test
    fun keepsScrollingPastStripEdges() {
        val strip = engine()
        strip.onDown(1L, 100f)
        strip.onMove(1L, -80f)
        assertEquals(-10, totalVertical())
    }
}
