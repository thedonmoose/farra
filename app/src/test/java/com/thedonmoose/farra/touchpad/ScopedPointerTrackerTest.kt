package com.thedonmoose.farra.touchpad

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScopedPointerTrackerTest {

    private data class Frame(val action: FrameAction, val ids: List<Int>, val timeMs: Long, val actionId: Int?)

    private object NoOpScheduler : LongPressScheduler {
        override fun schedule(delayMs: Long, action: () -> Unit) = Unit
        override fun cancel() = Unit
    }

    private val frames = mutableListOf<Frame>()
    private val tracker = ScopedPointerTracker { action, pointers, timeMs, actionId ->
        frames += Frame(action, pointers.map { it.id }, timeMs, actionId)
    }

    @Test
    fun framesDescribeOnlyTheScopedPointers() {
        tracker.onDown(PointerSample(7, 0f, 0f), 10L)
        tracker.onDown(PointerSample(9, 5f, 5f), 20L)
        tracker.onMove(listOf(PointerSample(7, 1f, 1f), PointerSample(9, 6f, 6f)), 30L)
        tracker.onUp(PointerSample(7, 1f, 1f), 40L)
        tracker.onUp(PointerSample(9, 6f, 6f), 50L)

        assertEquals(
            listOf(
                Frame(FrameAction.DOWN, listOf(7), 10L, 7),
                Frame(FrameAction.POINTER_DOWN, listOf(7, 9), 20L, 9),
                Frame(FrameAction.MOVE, listOf(7, 9), 30L, null),
                Frame(FrameAction.POINTER_UP, listOf(7, 9), 40L, 7),
                Frame(FrameAction.UP, listOf(9), 50L, 9),
            ),
            frames,
        )
        assertTrue(tracker.pointers.isEmpty())
    }

    @Test
    fun ignoresStationaryAndUnknownPointers() {
        tracker.onDown(PointerSample(1, 0f, 0f), 0L)
        frames.clear()

        tracker.onMove(listOf(PointerSample(1, 0f, 0f), PointerSample(4, 9f, 9f)), 5L)
        tracker.onUp(PointerSample(4, 9f, 9f), 6L)
        tracker.onDown(PointerSample(1, 3f, 3f), 7L)

        assertTrue(frames.isEmpty())
    }

    @Test
    fun clearDropsPointersWithoutEmittingFrames() {
        tracker.onDown(PointerSample(1, 0f, 0f), 0L)
        frames.clear()

        tracker.clear()
        tracker.onMove(listOf(PointerSample(1, 40f, 0f)), 10L)
        tracker.onUp(PointerSample(1, 40f, 0f), 20L)

        assertTrue(frames.isEmpty())
    }

    @Test
    fun engineKeepsTwoFingerScrollAndRightClickTap() {
        val actions = mutableListOf<TouchpadAction>()
        val engine = TouchpadGestureEngine(
            config = TouchpadConfig(),
            scheduler = NoOpScheduler,
            listener = TouchpadActionListener { actions += it },
        )
        val scoped = ScopedPointerTracker(engine::onFrame)

        scoped.onDown(PointerSample(3, 0f, 0f), 0L)
        scoped.onDown(PointerSample(5, 50f, 0f), 10L)
        scoped.onMove(listOf(PointerSample(3, 0f, 96f), PointerSample(5, 50f, 96f)), 60L)
        assertEquals(listOf(TouchpadAction.Scroll(vertical = 2, horizontal = 0)), actions)
        scoped.onUp(PointerSample(3, 0f, 96f), 70L)
        scoped.onUp(PointerSample(5, 50f, 96f), 80L)
        actions.clear()

        scoped.onDown(PointerSample(6, 0f, 0f), 1_000L)
        scoped.onDown(PointerSample(8, 50f, 0f), 1_010L)
        scoped.onUp(PointerSample(6, 0f, 0f), 1_080L)
        scoped.onUp(PointerSample(8, 50f, 0f), 1_100L)
        assertEquals(listOf(TouchpadAction.TapClick(HidDescriptors.BUTTON_RIGHT)), actions)
    }
}
