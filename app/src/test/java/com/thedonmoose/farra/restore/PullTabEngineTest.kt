package com.thedonmoose.farra.restore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PullTabEngineTest {
    private val metrics = PullTabMetrics.fromDensity(density = 1f, touchSlop = 8f)
    private val rail = TabRail(left = 0, top = 0, right = 496, bottom = 432)
    private val restY = 200

    private fun engine(side: DockSide = DockSide.RIGHT) =
        PullTabEngine(metrics, rail, PillPlacement(side, rail.fractionFor(restY, metrics)))

    private fun edgeX(side: DockSide, inward: Float) =
        if (side == DockSide.RIGHT) 490f - inward else 6f + inward

    private fun PullTabEngine.pull(side: DockSide, inward: Float, durationMs: Long): PullTabAction? {
        val steps = 10
        onDown(edgeX(side, 0f), 240f, 0)
        for (step in 1..steps) onMove(edgeX(side, inward * step / steps), 240f, durationMs * step / steps)
        return onUp(edgeX(side, inward), 240f, durationMs)
    }

    private fun PullTabEngine.tap(x: Float, y: Float, timeMs: Long): PullTabAction? {
        onDown(x, y, timeMs)
        return onUp(x, y, timeMs + 40)
    }

    private fun PullTabEngine.keyCenter(key: PeekKey): Pair<Float, Float> {
        val rect = metrics.peekKeyRect(side, key)
        return windowX + (rect.left + rect.right) / 2f to windowY + (rect.top + rect.bottom) / 2f
    }

    @Test
    fun startsDockedAtItsPlacement() {
        for (side in DockSide.entries) {
            val engine = engine(side)
            assertEquals(PullTabPhase.REST, engine.phase)
            assertEquals(restY, engine.windowY)
            assertEquals(rail.dockedWindowX(side, 0f, metrics), engine.windowX)
        }
    }

    @Test
    fun slowPullPastThresholdRestoresFromEitherEdge() {
        for (side in DockSide.entries) {
            val engine = engine(side)
            assertEquals(PullTabAction.RESTORE, engine.pull(side, inward = 74f, durationMs = 1500))
            assertEquals(PullTabPhase.REST, engine.phase)
            assertEquals(side, engine.side)
        }
    }

    @Test
    fun slowPullShortOfThresholdSpringsBack() {
        for (side in DockSide.entries) {
            val engine = engine(side)
            assertNull(engine.pull(side, inward = 70f, durationMs = 1500))
            assertEquals(PullTabPhase.REST, engine.phase)
            assertEquals(rail.dockedWindowX(side, 0f, metrics), engine.windowX)
        }
    }

    @Test
    fun armingFollowsTheDetentInBothDirections() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(440f, 240f, 200)
        assertEquals(PullTabPhase.PULL, engine.phase)
        assertFalse(engine.armed)
        assertEquals(rail.dockedWindowX(DockSide.RIGHT, 50f, metrics), engine.windowX)
        engine.onMove(410f, 240f, 400)
        assertTrue(engine.armed)
        engine.onMove(450f, 240f, 600)
        assertFalse(engine.armed)
        assertNull(engine.onUp(450f, 240f, 900))
    }

    @Test
    fun shortInwardFlickRestores() {
        for (side in DockSide.entries) {
            assertEquals(PullTabAction.RESTORE, engine(side).pull(side, inward = 40f, durationMs = 50))
        }
    }

    @Test
    fun flickBelowMinimumDistanceDoesNotRestore() {
        assertNull(engine().pull(DockSide.RIGHT, inward = 20f, durationMs = 15))
    }

    @Test
    fun pauseBeforeReleaseIsNotAFlick() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(470f, 240f, 20)
        engine.onMove(440f, 240f, 40)
        assertNull(engine.onUp(440f, 240f, 400))
    }

    @Test
    fun liftOffJitterAfterAPausedPullIsNotAFlick() {
        for (side in DockSide.entries) {
            val engine = engine(side)
            engine.onDown(edgeX(side, 0f), 240f, 0)
            engine.onMove(edgeX(side, 30f), 240f, 300)
            engine.onMove(edgeX(side, 50f), 240f, 600)
            engine.onMove(edgeX(side, 50f), 240f, 900)
            assertNull(engine.onUp(edgeX(side, 52f), 240f, 901))
        }
    }

    @Test
    fun outwardFlickDoesNotRestore() {
        val engine = engine()
        engine.onDown(470f, 240f, 0)
        engine.onMove(420f, 240f, 200)
        engine.onMove(440f, 240f, 220)
        assertNull(engine.onUp(444f, 240f, 225))
    }

    @Test
    fun fastSwipeAcrossTheCenterStillRestores() {
        val engine = engine()
        assertEquals(PullTabAction.RESTORE, engine.pull(DockSide.RIGHT, inward = 320f, durationMs = 180))
        assertEquals(DockSide.RIGHT, engine.side)
    }

    @Test
    fun strayTapPeeksWithoutActing() {
        val engine = engine()
        assertNull(engine.tap(490f, 240f, 1_000))
        assertEquals(PullTabPhase.PEEK, engine.phase)
        assertEquals(rail.dockedWindowX(DockSide.RIGHT, 114f, metrics), engine.windowX)
        assertEquals(1_040L + 3_000L, engine.peekDeadlineMs)
    }

    @Test
    fun jitterWithinSlopIsStillATap() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(486f, 245f, 20)
        engine.onUp(486f, 245f, 40)
        assertEquals(PullTabPhase.PEEK, engine.phase)
    }

    @Test
    fun outwardDragIsNeitherTapNorPull() {
        val engine = engine()
        engine.onDown(470f, 240f, 0)
        engine.onMove(492f, 240f, 40)
        assertNull(engine.onUp(492f, 240f, 60))
        assertEquals(PullTabPhase.REST, engine.phase)
    }

    @Test
    fun peekRetractsAfterThreeSeconds() {
        val engine = engine()
        engine.tap(490f, 240f, 0)
        engine.onTimeout(3_039)
        assertEquals(PullTabPhase.PEEK, engine.phase)
        engine.onTimeout(3_040)
        assertEquals(PullTabPhase.REST, engine.phase)
        assertNull(engine.peekDeadlineMs)
        assertEquals(rail.dockedWindowX(DockSide.RIGHT, 0f, metrics), engine.windowX)
    }

    @Test
    fun touchingThePeekCancelsTheRetractTimer() {
        val engine = engine()
        engine.tap(490f, 240f, 0)
        val (x, y) = engine.keyCenter(PeekKey.RESTORE)
        engine.onDown(x, y, 2_900)
        assertNull(engine.peekDeadlineMs)
        engine.onTimeout(10_000)
        assertEquals(PullTabPhase.PEEK_PRESS, engine.phase)
        assertEquals(PeekKey.RESTORE, engine.pressedKey)
    }

    @Test
    fun outsideTouchRetractsThePeekOnly() {
        val engine = engine()
        engine.onOutsideTouch()
        assertEquals(PullTabPhase.REST, engine.phase)
        engine.tap(490f, 240f, 0)
        engine.onOutsideTouch()
        assertEquals(PullTabPhase.REST, engine.phase)
        engine.onDown(490f, 240f, 100)
        engine.onOutsideTouch()
        assertEquals(PullTabPhase.PRESS, engine.phase)
    }

    @Test
    fun peekKeysFireTheirOwnActionOnBothSides() {
        for (side in DockSide.entries) {
            for ((key, action) in listOf(
                PeekKey.RESTORE to PullTabAction.RESTORE,
                PeekKey.QUIT to PullTabAction.QUIT,
            )) {
                val engine = engine(side)
                engine.tap(edgeX(side, 0f), 240f, 0)
                val (x, y) = engine.keyCenter(key)
                assertEquals(action, engine.tap(x, y, 500))
                assertEquals(PullTabPhase.REST, engine.phase)
            }
        }
    }

    @Test
    fun secondTapOnTheRestingSpotRestoresAndNeverQuits() {
        for (side in DockSide.entries) {
            for (inward in listOf(-5.5f, 0f, 10f, 21f)) {
                val engine = engine(side)
                engine.tap(edgeX(side, inward), 240f, 0)
                assertEquals(PullTabAction.RESTORE, engine.tap(edgeX(side, inward), 240f, 60))
            }
        }
    }

    @Test
    fun slidingOntoQuitFromAnotherKeyDoesNotQuit() {
        val engine = engine()
        engine.tap(490f, 240f, 0)
        val (restoreX, y) = engine.keyCenter(PeekKey.RESTORE)
        val (quitX, _) = engine.keyCenter(PeekKey.QUIT)
        engine.onDown(restoreX, y, 500)
        engine.onMove(quitX, y, 550)
        assertNull(engine.pressedKey)
        assertNull(engine.onUp(quitX, y, 600))
        assertEquals(PullTabPhase.REST, engine.phase)
    }

    @Test
    fun tappingThePeekedTabRetracts() {
        val engine = engine()
        engine.tap(490f, 240f, 0)
        val tab = metrics.tabRect(DockSide.RIGHT)
        assertNull(engine.tap(engine.windowX + tab.left + 6f, 240f, 500))
        assertEquals(PullTabPhase.REST, engine.phase)
    }

    @Test
    fun verticalDragRepositionsAlongTheRail() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(488f, 180f, 100)
        assertEquals(PullTabPhase.CARRY, engine.phase)
        assertEquals(rail.dockedWindowX(DockSide.RIGHT, 0f, metrics), engine.windowX)
        assertNull(engine.onUp(488f, 140f, 200))
        assertEquals(restY - 100, engine.windowY)
        assertEquals(DockSide.RIGHT, engine.side)
    }

    @Test
    fun verticalDragClampsToTheRail() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(490f, -900f, 100)
        assertEquals(rail.minY(metrics), engine.windowY)
        engine.onMove(490f, 2_000f, 200)
        engine.onUp(490f, 2_000f, 220)
        assertEquals(rail.maxY(metrics), engine.windowY)
        assertEquals(1f, engine.placement.yFraction, 0f)
    }

    @Test
    fun carryPastCenterFlipsSidesAndBackAgain() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(480f, 200f, 100)
        engine.onMove(300f, 180f, 300)
        assertNull(engine.onUp(200f, 180f, 500))
        assertEquals(DockSide.LEFT, engine.side)
        assertEquals(rail.dockedWindowX(DockSide.LEFT, 0f, metrics), engine.windowX)

        engine.onDown(6f, 180f, 1_000)
        engine.onMove(8f, 220f, 1_100)
        assertNull(engine.onUp(300f, 220f, 1_400))
        assertEquals(DockSide.RIGHT, engine.side)
    }

    @Test
    fun carryReleasedShortOfCenterReturnsToItsEdge() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(480f, 200f, 100)
        assertNull(engine.onUp(260f, 200f, 500))
        assertEquals(DockSide.RIGHT, engine.side)
    }

    @Test
    fun deliberateHorizontalDragPastCenterFlipsInsteadOfRestoring() {
        for (side in DockSide.entries) {
            val engine = engine(side)
            assertNull(engine.pull(side, inward = 400f, durationMs = 700))
            assertEquals(DockSide.entries.first { it != side }, engine.side)
        }
    }

    @Test
    fun placementRestoresTheSameDockOnReattach() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(480f, 200f, 100)
        engine.onUp(20f, 150f, 500)
        val reattached = PullTabEngine(metrics, rail, engine.placement)
        assertEquals(DockSide.LEFT, reattached.side)
        assertEquals(engine.windowY, reattached.windowY)
        assertEquals(engine.windowX, reattached.windowX)
    }

    @Test
    fun cancelNeverActsAndReturnsToRest() {
        val engine = engine()
        engine.onDown(490f, 240f, 0)
        engine.onMove(400f, 240f, 100)
        assertTrue(engine.armed)
        engine.onCancel()
        assertEquals(PullTabPhase.REST, engine.phase)
        assertFalse(engine.armed)
        assertEquals(rail.dockedWindowX(DockSide.RIGHT, 0f, metrics), engine.windowX)
    }
}
