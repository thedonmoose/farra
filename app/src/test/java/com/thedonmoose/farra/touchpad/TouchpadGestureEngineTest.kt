package com.thedonmoose.farra.touchpad

import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadGestureEngineTest {

    private class FakeLongPressScheduler : LongPressScheduler {
        var pendingDelayMs: Long? = null
            private set
        var cancelCount: Int = 0
            private set
        private var pendingAction: (() -> Unit)? = null
        private var lastScheduledAction: (() -> Unit)? = null

        override fun schedule(delayMs: Long, action: () -> Unit) {
            pendingDelayMs = delayMs
            pendingAction = action
            lastScheduledAction = action
        }

        override fun cancel() {
            cancelCount++
            pendingDelayMs = null
            pendingAction = null
        }

        fun fireScheduled() {
            val action = pendingAction ?: return
            pendingDelayMs = null
            pendingAction = null
            action()
        }

        fun fireLastScheduledEvenIfCancelled() {
            lastScheduledAction?.invoke()
        }
    }

    private fun createEngine(
        config: TouchpadConfig = TouchpadConfig(),
    ): Triple<TouchpadGestureEngine, FakeLongPressScheduler, MutableList<TouchpadAction>> {
        val scheduler = FakeLongPressScheduler()
        val actions = mutableListOf<TouchpadAction>()
        val engine = TouchpadGestureEngine(
            config = config,
            scheduler = scheduler,
            listener = TouchpadActionListener { actions.add(it) },
        )
        return Triple(engine, scheduler, actions)
    }

    @Test
    fun singleFingerMoveAppliesAccelerationAndSubPixelCarry() {
        val config = TouchpadConfig(
            pointerBaseSensitivity = 1.0f,
            accelMinMultiplier = 0.75f,
            accelMaxMultiplier = 2.4f,
            accelLowVelocityPxPerSec = 500f,
            accelHighVelocityPxPerSec = 2800f,
            tapSlopPx = 24f,
        )
        val (engine, scheduler, actions) = createEngine(config)

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        assertEquals(config.longPressTimeoutMs, scheduler.pendingDelayMs)

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 140f, 100f)), 100L)
        assertEquals(null, scheduler.pendingDelayMs)
        assertEquals(listOf(TouchpadAction.Move(30, 0)), actions)

        actions.clear()
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 140.8f, 100f)), 200L)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 141.6f, 100f)), 300L)
        assertEquals(listOf(TouchpadAction.Move(1, 0)), actions)

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 241.6f, 100f)), 310L)
        assertEquals(listOf(TouchpadAction.Move(1, 0), TouchpadAction.Move(240, 0)), actions)
    }

    @Test
    fun singleFingerTapToClickFiresImmediatelyOnUpWithinSlopAndTimeout() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 1000L)
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 106f, 108f)), 1050L)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 106f, 108f)), 1180L)
        assertEquals(listOf(TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT)), actions)
        assertEquals(null, scheduler.pendingDelayMs)
    }

    @Test
    fun singleFingerTapRejectedWhenMovedBeyondSlopOrTimedOut() {
        val (engine, _, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 130f, 100f)), 50L)
        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 130f, 100f)), 100L)
        assertTrue(actions.none { it is TouchpadAction.TapClick })

        actions.clear()
        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 500L)
        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 102f, 102f)), 760L)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun longPressAndDragEmitsStartMoveEndWithoutExtraTap() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 200f, 200f)), 0L)
        assertEquals(500L, scheduler.pendingDelayMs)
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 205f, 204f)), 100L)
        assertEquals(500L, scheduler.pendingDelayMs)
        assertFalse(engine.isDragging)

        scheduler.fireScheduled()
        assertTrue(engine.isDragging)
        assertEquals(listOf(TouchpadAction.DragStart), actions)

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 245f, 204f)), 520L)
        assertTrue(actions[1] is TouchpadAction.Move)
        assertTrue((actions[1] as TouchpadAction.Move).dx > 0)

        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 245f, 204f)), 580L)
        assertFalse(engine.isDragging)
        assertEquals(TouchpadAction.DragEnd, actions.last())
        assertTrue(actions.none { it is TouchpadAction.TapClick })
    }

    @Test
    fun longPressCancelledWhenMovingBeyondLongPressSlopWithinTapSlop() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        assertEquals(500L, scheduler.pendingDelayMs)

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 112f, 100f)), 250L)
        assertEquals(null, scheduler.pendingDelayMs)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 102f, 100f)), 400L)
        assertEquals(null, scheduler.pendingDelayMs)

        scheduler.fireScheduled()
        scheduler.fireLastScheduledEvenIfCancelled()
        assertFalse(engine.isDragging)
        assertTrue(actions.none { it is TouchpadAction.DragStart || it is TouchpadAction.DragEnd })
    }

    @Test
    fun quickTapDriftingBetweenLongPressSlopAndTapSlopStillFiresLeftClick() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 1000L)
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 115f, 100f)), 1060L)
        assertEquals(null, scheduler.pendingDelayMs)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 115f, 100f)), 1150L)
        assertEquals(listOf(TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT)), actions)
        assertFalse(engine.isDragging)
    }

    @Test
    fun slowCreepingMoveOverLongPressTimeoutTransitionsToSingleMoveWithoutDragStart() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 106f, 100f)), 180L)
        assertEquals(500L, scheduler.pendingDelayMs)

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 112f, 100f)), 360L)
        assertEquals(null, scheduler.pendingDelayMs)
        assertTrue(actions.isEmpty())

        scheduler.fireLastScheduledEvenIfCancelled()
        assertFalse(engine.isDragging)

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 130f, 100f)), 540L)
        assertFalse(engine.isDragging)
        assertTrue(actions.none { it is TouchpadAction.DragStart || it is TouchpadAction.DragEnd })
        assertTrue(actions.single() is TouchpadAction.Move)

        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 130f, 100f)), 600L)
        assertFalse(engine.isDragging)
        assertTrue(actions.none { it is TouchpadAction.DragStart || it is TouchpadAction.DragEnd })
    }

    @Test
    fun longPressDragDisabledNeverSchedulesOrStartsDrag() {
        val (engine, scheduler, actions) = createEngine(TouchpadConfig(longPressDragEnabled = false))

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 200f, 200f)), 0L)
        assertEquals(null, scheduler.pendingDelayMs)
        assertFalse(engine.isDragging)

        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 200f, 200f)), 100L)
        assertEquals(listOf(TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT)), actions)
    }

    @Test
    fun longPressDragUsesConfiguredTimeout() {
        val config = TouchpadConfig.fromDensity(density = 2f, longPressTimeoutMs = 800L)
        val (engine, scheduler, _) = createEngine(config)

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 200f, 200f)), 0L)
        assertEquals(800L, scheduler.pendingDelayMs)
    }

    @Test
    fun configFromDensitySplitsLongPressSlopAndSetsFiveHundredMsTimeout() {
        val defaultConfig = TouchpadConfig()
        assertEquals(500L, defaultConfig.longPressTimeoutMs)
        assertTrue(defaultConfig.longPressSlopPx < defaultConfig.tapSlopPx)

        val config = TouchpadConfig.fromDensity(3f)
        assertEquals(10.5f, config.longPressSlopPx, 1e-5f)
        assertEquals(30f, config.tapSlopPx, 1e-5f)
        assertTrue(config.longPressSlopPx < config.tapSlopPx)
        assertEquals(500L, config.longPressTimeoutMs)
    }

    @Test
    fun configFromDensityScalesScrollStepByScrollSpeedAndFallsBackWhenInvalid() {
        val normal = TouchpadConfig.fromDensity(density = 2f, scrollSpeed = 1.0f)
        val fast = TouchpadConfig.fromDensity(density = 2f, scrollSpeed = 2.0f)
        val slow = TouchpadConfig.fromDensity(density = 2f, scrollSpeed = 0.5f)
        val zero = TouchpadConfig.fromDensity(density = 2f, scrollSpeed = 0f)
        val negative = TouchpadConfig.fromDensity(density = 2f, scrollSpeed = -1.5f)
        val nan = TouchpadConfig.fromDensity(density = 2f, scrollSpeed = Float.NaN)

        assertEquals(36f, normal.scrollStepPx, 1e-5f)
        assertEquals(18f, fast.scrollStepPx, 1e-5f)
        assertEquals(72f, slow.scrollStepPx, 1e-5f)
        assertEquals(normal.scrollStepPx, zero.scrollStepPx, 1e-5f)
        assertEquals(normal.scrollStepPx, negative.scrollStepPx, 1e-5f)
        assertEquals(normal.scrollStepPx, nan.scrollStepPx, 1e-5f)

        val (fastEngine, _, fastActions) = createEngine(fast)
        fastEngine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        fastEngine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        fastEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 136f), PointerSample(1, 200f, 136f)),
            30L,
        )

        val (slowEngine, _, slowActions) = createEngine(slow)
        slowEngine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        slowEngine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        slowEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 172f), PointerSample(1, 200f, 172f)),
            30L,
        )

        assertEquals(listOf(TouchpadAction.Scroll(vertical = 2, horizontal = 0)), fastActions)
        assertEquals(listOf(TouchpadAction.Scroll(vertical = 1, horizontal = 0)), slowActions)
    }

    @Test
    fun longPressCancelledWhenMovingBeyondSlopBeforeTimeout() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 140f, 100f)), 40L)
        assertEquals(null, scheduler.pendingDelayMs)

        scheduler.fireScheduled()
        assertFalse(engine.isDragging)
        assertTrue(actions.none { it is TouchpadAction.DragStart || it is TouchpadAction.DragEnd })
    }

    @Test
    fun longPressDragSurvivesBriefSecondaryFingerAndEndsOnDragPointerLiftOrCancel() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(1, 100f, 100f)), 0L)
        scheduler.fireScheduled()
        assertTrue(engine.isDragging)

        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(1, 100f, 100f), PointerSample(2, 300f, 300f)),
            520L,
            actionPointerId = 2,
        )
        assertTrue(engine.isDragging)

        engine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(1, 150f, 100f), PointerSample(2, 300f, 300f)),
            540L,
        )
        assertTrue(actions.any { it is TouchpadAction.Move })

        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(1, 150f, 100f), PointerSample(2, 300f, 300f)),
            560L,
            actionPointerId = 2,
        )
        assertTrue(engine.isDragging)
        assertEquals(0, actions.count { it == TouchpadAction.DragEnd })

        engine.cancel()
        engine.cancel()
        assertFalse(engine.isDragging)
        assertEquals(1, actions.count { it == TouchpadAction.DragEnd })
    }

    @Test
    fun longPressDragEndsOnDragPointerUpWhileSecondaryFingerRemains() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(1, 100f, 100f)), 0L)
        scheduler.fireScheduled()
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(1, 100f, 100f), PointerSample(2, 300f, 300f)),
            520L,
            actionPointerId = 2,
        )
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(1, 100f, 100f), PointerSample(2, 300f, 300f)),
            540L,
            actionPointerId = 1,
        )

        assertFalse(engine.isDragging)
        assertEquals(1, actions.count { it == TouchpadAction.DragEnd })

        actions.clear()
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(2, 350f, 300f)), 560L)
        assertTrue(actions.single() is TouchpadAction.Move)
        assertFalse(engine.isDragging)
    }

    @Test
    fun twoFingerScrollRespectsNaturalAndTraditionalDirections() {
        val naturalConfig = TouchpadConfig(
            scrollStepPx = 40f,
            twoFingerSlopPx = 20f,
            naturalScroll = true,
        )
        val (naturalEngine, _, naturalActions) = createEngine(naturalConfig)

        naturalEngine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        naturalEngine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        naturalEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 140f), PointerSample(1, 200f, 140f)),
            30L,
        )
        naturalEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 60f, 140f), PointerSample(1, 160f, 140f)),
            50L,
        )
        naturalEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 60f), PointerSample(1, 200f, 60f)),
            70L,
        )

        assertEquals(
            listOf(
                TouchpadAction.Scroll(vertical = 1, horizontal = 0),
                TouchpadAction.Scroll(vertical = 0, horizontal = 1),
                TouchpadAction.Scroll(vertical = -2, horizontal = -1),
            ),
            naturalActions,
        )

        val traditionalConfig = naturalConfig.copy(naturalScroll = false)
        val (traditionalEngine, _, traditionalActions) = createEngine(traditionalConfig)

        traditionalEngine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        traditionalEngine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        traditionalEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 140f), PointerSample(1, 200f, 140f)),
            30L,
        )
        traditionalEngine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 60f, 140f), PointerSample(1, 160f, 140f)),
            50L,
        )

        assertEquals(
            listOf(
                TouchpadAction.Scroll(vertical = -1, horizontal = 0),
                TouchpadAction.Scroll(vertical = 0, horizontal = -1),
            ),
            traditionalActions,
        )
    }

    @Test
    fun twoFingerTapEmitsRightClickAcrossPointerUpThenUp() {
        val (engine, _, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 180f, 100f)),
            15L,
            actionPointerId = 1,
        )
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 180f, 100f)),
            80L,
            actionPointerId = 1,
        )
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 103f, 102f)), 110L)
        assertEquals(listOf(TouchpadAction.TapClick(HidDescriptors.BUTTON_RIGHT)), actions)
    }

    @Test
    fun twoFingerTapRejectedAfterTimeoutAndMovesToSingleMoveWithoutJumpWhenRemainingFingerMoves() {
        val (engine, _, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            50L,
            actionPointerId = 0,
        )

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(1, 240f, 100f)), 70L)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(1, 260f, 100f)), 90L)
        assertEquals(1, actions.size)
        val move = actions[0] as TouchpadAction.Move
        assertTrue(move.dx in 15..35)
        assertEquals(0, move.dy)

        engine.onFrame(FrameAction.UP, listOf(PointerSample(1, 260f, 100f)), 110L)
        assertTrue(actions.none { it is TouchpadAction.TapClick })

        actions.clear()
        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 500L)
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            510L,
            actionPointerId = 1,
        )
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            800L,
            actionPointerId = 1,
        )
        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 100f, 100f)), 820L)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun twoToOneTransitionAfterScrollSeedsSingleMoveWithZeroJump() {
        val (engine, _, actions) = createEngine(
            TouchpadConfig(scrollStepPx = 40f, twoFingerSlopPx = 20f),
        )

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        engine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 300f), PointerSample(1, 200f, 300f)),
            50L,
        )
        assertEquals(listOf(TouchpadAction.Scroll(vertical = 5, horizontal = 0)), actions)

        actions.clear()
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(0, 100f, 300f), PointerSample(1, 200f, 300f)),
            70L,
            actionPointerId = 1,
        )
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 110f, 300f)), 90L)
        assertEquals(1, actions.size)
        val move = actions[0] as TouchpadAction.Move
        assertTrue(move.dx in 8..16)
        assertEquals(0, move.dy)
    }

    @Test
    fun threeOrMoreFingersIgnoredUntilAllFingersLift() {
        val (engine, scheduler, actions) = createEngine()

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(PointerSample(0, 100f, 100f), PointerSample(1, 200f, 100f)),
            10L,
            actionPointerId = 1,
        )
        engine.onFrame(
            FrameAction.POINTER_DOWN,
            listOf(
                PointerSample(0, 100f, 100f),
                PointerSample(1, 200f, 100f),
                PointerSample(2, 300f, 100f),
            ),
            20L,
            actionPointerId = 2,
        )
        assertEquals(null, scheduler.pendingDelayMs)

        engine.onFrame(
            FrameAction.MOVE,
            listOf(
                PointerSample(0, 100f, 300f),
                PointerSample(1, 200f, 300f),
                PointerSample(2, 300f, 300f),
            ),
            40L,
        )
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(
                PointerSample(0, 100f, 300f),
                PointerSample(1, 200f, 300f),
                PointerSample(2, 300f, 300f),
            ),
            60L,
            actionPointerId = 2,
        )
        engine.onFrame(
            FrameAction.MOVE,
            listOf(PointerSample(0, 100f, 400f), PointerSample(1, 200f, 400f)),
            80L,
        )
        engine.onFrame(
            FrameAction.POINTER_UP,
            listOf(PointerSample(0, 100f, 400f), PointerSample(1, 200f, 400f)),
            100L,
            actionPointerId = 1,
        )
        engine.onFrame(FrameAction.MOVE, listOf(PointerSample(0, 200f, 400f)), 120L)
        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 200f, 400f)), 140L)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 200L)
        engine.onFrame(FrameAction.UP, listOf(PointerSample(0, 100f, 100f)), 250L)
        assertEquals(listOf(TouchpadAction.TapClick(HidDescriptors.BUTTON_LEFT)), actions)
    }

    @Test
    fun cancelResetsStateAndOnlyEmitsDragEndWhenDragging() {
        val (engine, scheduler, actions) = createEngine()

        engine.cancel()
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 0L)
        engine.cancel()
        assertEquals(null, scheduler.pendingDelayMs)
        assertTrue(actions.isEmpty())

        engine.onFrame(FrameAction.DOWN, listOf(PointerSample(0, 100f, 100f)), 100L)
        scheduler.fireScheduled()
        assertTrue(engine.isDragging)

        engine.cancel()
        assertFalse(engine.isDragging)
        assertEquals(listOf(TouchpadAction.DragStart, TouchpadAction.DragEnd), actions)
    }
}
