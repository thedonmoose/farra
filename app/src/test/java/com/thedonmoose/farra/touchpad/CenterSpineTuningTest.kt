package com.thedonmoose.farra.touchpad

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CenterSpineTuningTest {

    private class FakeScheduler : LongPressScheduler {
        var pending: (() -> Unit)? = null

        override fun schedule(delayMs: Long, action: () -> Unit) {
            pending = action
        }

        override fun cancel() {
            pending = null
        }
    }

    private val scheduler = FakeScheduler()
    private val actions = mutableListOf<TouchpadAction>()
    private val leftClick = TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT)
    private val rightClick = TouchpadAction.TapClick(HidDescriptors.BUTTON_RIGHT)

    private fun engine(tuning: PadTuning = PadTuning.CENTER_SPINE) = TouchpadGestureEngine(
        config = TouchpadConfig.fromDensity(density = 1f, tuning = tuning),
        scheduler = scheduler,
        listener = TouchpadActionListener { actions += it },
    ).apply { surfaceWidthPx = 120f }

    private fun TouchpadGestureEngine.frame(action: FrameAction, timeMs: Long, vararg pointers: PointerSample) =
        onFrame(action, pointers.toList(), timeMs)

    private fun TouchpadGestureEngine.tap(x: Float, atMs: Long) {
        frame(FrameAction.DOWN, atMs, PointerSample(0, x, 60f))
        frame(FrameAction.UP, atMs + 40L, PointerSample(0, x, 60f))
    }

    @Test
    fun boostsHorizontalTravelOnly() {
        val base = TouchpadConfig.fromDensity(density = 1f)
        val boosted = TouchpadConfig.fromDensity(density = 1f, tuning = PadTuning.CENTER_SPINE)

        val before = PointerAcceleration.scale(10f, 10f, 16L, base)
        val after = PointerAcceleration.scale(10f, 10f, 16L, boosted)

        assertEquals(before.dx * PadTuning.CENTER_SPINE_HORIZONTAL_MULTIPLIER, after.dx, 1e-4f)
        assertEquals(before.dy, after.dy, 0f)
    }

    @Test
    fun defaultTuningMatchesUntunedConfig() {
        assertEquals(
            TouchpadConfig.fromDensity(density = 2f),
            TouchpadConfig.fromDensity(density = 2f, tuning = PadTuning.DEFAULT),
        )
        assertEquals(1f, TouchpadConfig().horizontalMultiplier, 0f)
        assertEquals(0L, TouchpadConfig().typingCooldownMs)
        assertEquals(0f, TouchpadConfig().edgeTapInsetPx, 0f)
    }

    @Test
    fun tapDuringCooldownIsIgnoredAndLaterTapClicks() {
        val pad = engine()
        pad.onTyping(1_000L)
        pad.tap(x = 60f, atMs = 1_149L)
        assertTrue(actions.isEmpty())

        pad.tap(x = 60f, atMs = 1_300L)
        assertEquals(listOf(leftClick), actions)

        actions.clear()
        pad.onTyping(2_000L)
        pad.tap(x = 60f, atMs = 2_150L)
        assertEquals(listOf(leftClick), actions)
    }

    @Test
    fun keyPressDuringTouchCancelsTapAndLongPress() {
        val pad = engine()
        pad.frame(FrameAction.DOWN, 1_000L, PointerSample(0, 60f, 60f))
        pad.onTyping(1_020L)
        assertNull(scheduler.pending)
        pad.frame(FrameAction.UP, 1_200L, PointerSample(0, 60f, 60f))
        assertTrue(actions.isEmpty())
    }

    @Test
    fun grazeDuringCooldownNeitherMovesNorDrags() {
        val pad = engine()
        pad.onTyping(1_000L)
        pad.frame(FrameAction.DOWN, 1_010L, PointerSample(0, 20f, 60f))
        assertNull(scheduler.pending)
        pad.frame(FrameAction.MOVE, 1_100L, PointerSample(0, 90f, 60f))
        pad.frame(FrameAction.UP, 1_120L, PointerSample(0, 90f, 60f))
        assertTrue(actions.isEmpty())
    }

    @Test
    fun glideStartedInCooldownResumesWithoutJump() {
        val pad = engine()
        pad.onTyping(1_000L)
        pad.frame(FrameAction.DOWN, 1_010L, PointerSample(0, 20f, 60f))
        pad.frame(FrameAction.MOVE, 1_140L, PointerSample(0, 80f, 60f))
        pad.frame(FrameAction.MOVE, 1_160L, PointerSample(0, 85f, 60f))
        assertTrue(actions.isEmpty())

        pad.frame(FrameAction.MOVE, 1_240L, PointerSample(0, 91f, 60f))
        val expected = PointerAcceleration.scale(
            dx = 11f,
            dy = 0f,
            dtMs = 100L,
            config = TouchpadConfig.fromDensity(density = 1f, tuning = PadTuning.CENTER_SPINE),
        ).dx.toInt()
        assertEquals(listOf(TouchpadAction.Move(expected, 0)), actions)
    }

    @Test
    fun typingDoesNotInterruptAnActiveGlide() {
        val pad = engine()
        pad.frame(FrameAction.DOWN, 1_000L, PointerSample(0, 20f, 60f))
        pad.frame(FrameAction.MOVE, 1_050L, PointerSample(0, 50f, 60f))
        actions.clear()
        pad.onTyping(1_060L)
        pad.frame(FrameAction.MOVE, 1_070L, PointerSample(0, 70f, 60f))
        assertEquals(1, actions.size)
    }

    @Test
    fun edgeTouchesMoveButDoNotClickOrDrag() {
        val pad = engine()
        for (x in listOf(3f, 117f)) {
            pad.tap(x = x, atMs = 1_000L)
            assertNull(scheduler.pending)
            assertTrue(actions.isEmpty())
        }

        pad.frame(FrameAction.DOWN, 2_000L, PointerSample(0, 3f, 60f))
        pad.frame(FrameAction.MOVE, 2_050L, PointerSample(0, 40f, 60f))
        assertEquals(1, actions.size)
        assertTrue(actions.single() is TouchpadAction.Move)
    }

    @Test
    fun twoFingerTapWorksAtEdgesButNotDuringCooldown() {
        val pad = engine()
        fun twoFingerTap(atMs: Long) {
            val first = PointerSample(0, 3f, 60f)
            val second = PointerSample(1, 117f, 60f)
            pad.frame(FrameAction.DOWN, atMs, first)
            pad.frame(FrameAction.POINTER_DOWN, atMs + 10L, first, second)
            pad.onFrame(FrameAction.POINTER_UP, listOf(first, second), atMs + 60L, 0)
            pad.frame(FrameAction.UP, atMs + 80L, second)
        }

        twoFingerTap(1_000L)
        assertEquals(listOf(rightClick), actions)

        actions.clear()
        pad.onTyping(2_000L)
        twoFingerTap(2_050L)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun twoFingerScrollStillWorks() {
        val pad = engine()
        pad.frame(FrameAction.DOWN, 1_000L, PointerSample(0, 30f, 20f))
        pad.frame(FrameAction.POINTER_DOWN, 1_010L, PointerSample(0, 30f, 20f), PointerSample(1, 90f, 20f))
        pad.frame(FrameAction.MOVE, 1_060L, PointerSample(0, 30f, 56f), PointerSample(1, 90f, 56f))
        assertEquals(listOf(TouchpadAction.Scroll(vertical = 2, horizontal = 0)), actions)
    }

    @Test
    fun defaultTuningIgnoresTypingAndEdges() {
        val pad = engine(PadTuning.DEFAULT)
        pad.onTyping(1_000L)
        pad.tap(x = 1f, atMs = 1_010L)
        assertEquals(listOf(leftClick), actions)
    }
}
