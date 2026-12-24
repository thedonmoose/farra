package com.thedonmoose.farra.restore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingPillGeometryTest {
    private val metrics = PullTabMetrics.fromDensity(density = 1f, touchSlop = 8f)
    private val rail = TabRail(left = 0, top = 0, right = 496, bottom = 432)

    private fun onScreen(rect: TabRect, windowX: Int) = rect.left + windowX until rect.right + windowX

    @Test
    fun metricsScaleWithDensity() {
        val dense = PullTabMetrics.fromDensity(density = 2.5f, touchSlop = 20f)
        assertEquals(30, dense.tabWidth)
        assertEquals(160, dense.tabHeight)
        assertEquals(70, dense.touchWidth)
        assertEquals(200, dense.touchHeight)
        assertEquals(180f, dense.pullThreshold, 0f)
    }

    @Test
    fun restingTabIsFlushWithItsEdge() {
        val rightX = rail.dockedWindowX(DockSide.RIGHT, 0f, metrics)
        val leftX = rail.dockedWindowX(DockSide.LEFT, 0f, metrics)
        assertEquals(484 until 496, onScreen(metrics.tabRect(DockSide.RIGHT), rightX))
        assertEquals(0 until 12, onScreen(metrics.tabRect(DockSide.LEFT), leftX))
        assertEquals(64, metrics.tabRect(DockSide.RIGHT).height)
    }

    @Test
    fun dockingRespectsSideInsets() {
        val inset = TabRail(left = 30, top = 0, right = 466, bottom = 432)
        assertEquals(
            30 until 42,
            onScreen(metrics.tabRect(DockSide.LEFT), inset.dockedWindowX(DockSide.LEFT, 0f, metrics)),
        )
        assertEquals(
            454 until 466,
            onScreen(metrics.tabRect(DockSide.RIGHT), inset.dockedWindowX(DockSide.RIGHT, 0f, metrics)),
        )
    }

    @Test
    fun drawerIsOffScreenAtRestAndTrailsTheTabInward() {
        for (side in DockSide.entries) {
            val rest = onScreen(metrics.drawerRect(side), rail.dockedWindowX(side, 0f, metrics))
            assertTrue(rest.none { it in 0 until 496 })
            val open = onScreen(
                metrics.drawerRect(side),
                rail.dockedWindowX(side, metrics.drawerReach.toFloat(), metrics),
            )
            assertTrue(open.all { it in 0 until 496 })
        }
    }

    @Test
    fun extensionMovesTheWindowInwardOnBothSides() {
        assertEquals(-40, rail.dockedWindowX(DockSide.RIGHT, 40f, metrics) - rail.dockedWindowX(DockSide.RIGHT, 0f, metrics))
        assertEquals(40, rail.dockedWindowX(DockSide.LEFT, 40f, metrics) - rail.dockedWindowX(DockSide.LEFT, 0f, metrics))
    }

    @Test
    fun verticalClampKeepsTheTouchAreaInsideInsetsAndMargin() {
        val inset = rail.copy(top = 24, bottom = 400)
        assertEquals(32, inset.clampY(-500, metrics))
        assertEquals(312, inset.clampY(5000, metrics))
        assertEquals(200, inset.clampY(200, metrics))
    }

    @Test
    fun verticalClampDegradesSafelyOnTinyDisplays() {
        val tiny = TabRail(left = 0, top = 0, right = 50, bottom = 20)
        assertEquals(8, tiny.clampY(300, metrics))
        assertEquals(0f, tiny.fractionFor(300, metrics), 0f)
    }

    @Test
    fun yFractionRoundTripsAndReappliesToOtherDisplays() {
        assertEquals(180, rail.yFor(rail.fractionFor(180, metrics), metrics))
        val taller = rail.copy(bottom = 1000)
        assertEquals(taller.maxY(metrics), taller.yFor(1f, metrics))
        assertEquals(taller.minY(metrics), taller.yFor(-3f, metrics))
    }

    @Test
    fun defaultPlacementIsRightEdgeSeventyPercentDown() {
        assertEquals(PillPlacement(DockSide.RIGHT, 0.7f), PillPlacement())
    }

    @Test
    fun pullFollowsTheFingerThenResistsPastTheDetent() {
        assertEquals(0f, pullExtension(-20f, metrics), 0f)
        assertEquals(50f, pullExtension(50f, metrics), 0f)
        assertEquals(72f, pullExtension(72f, metrics), 0f)
        assertEquals(76f, pullExtension(92f, metrics), 1e-3f)
        assertEquals(84f, pullExtension(400f, metrics), 0f)
    }

    @Test
    fun carriedTabSticksToTheEdgeThenCentersOnTheFinger() {
        val docked = rail.dockedWindowX(DockSide.RIGHT, 0f, metrics)
        assertEquals(docked, rail.carriedWindowX(DockSide.RIGHT, 450f, metrics))
        for ((side, x) in listOf(DockSide.RIGHT to 250f, DockSide.LEFT to 250f)) {
            val tab = onScreen(metrics.tabRect(side), rail.carriedWindowX(side, x, metrics))
            assertEquals(244 until 256, tab)
        }
    }

    @Test
    fun carriedTabNeverLeavesTheDisplay() {
        for (side in DockSide.entries) {
            for (x in listOf(-200f, 0f, 3f, 493f, 496f, 900f)) {
                val tab = onScreen(metrics.tabRect(side), rail.carriedWindowX(side, x, metrics))
                assertTrue("$side at $x was $tab", tab.first >= 0 && tab.last < 496)
            }
        }
    }

    @Test
    fun carriedPositionIsContinuous() {
        for (side in DockSide.entries) {
            val positions = (0..496).map { rail.carriedWindowX(side, it.toFloat(), metrics) }
            assertTrue(positions.zipWithNext().all { (a, b) -> b - a in 0..3 })
        }
    }

    @Test
    fun peekKeysMirrorPerSideWithRestoreNearestTheEdge() {
        for (side in DockSide.entries) {
            val windowX = rail.dockedWindowX(side, metrics.drawerReach.toFloat(), metrics)
            val restore = onScreen(metrics.peekKeyRect(side, PeekKey.RESTORE), windowX)
            val quit = onScreen(metrics.peekKeyRect(side, PeekKey.QUIT), windowX)
            if (side == DockSide.RIGHT) {
                assertEquals(430 until 490, restore)
                assertEquals(388 until 424, quit)
            } else {
                assertEquals(6 until 66, restore)
                assertEquals(72 until 108, quit)
            }
        }
    }

    @Test
    fun peekHitTestSeparatesQuitRestoreAndTab() {
        for (side in DockSide.entries) {
            for (key in PeekKey.entries) {
                val rect = metrics.peekKeyRect(side, key)
                assertEquals(key, metrics.peekKeyAt(side, (rect.left + rect.right) / 2f, (rect.top + rect.bottom) / 2f))
                assertNull(metrics.peekKeyAt(side, (rect.left + rect.right) / 2f, 1f))
            }
            val tab = metrics.tabRect(side)
            assertNull(metrics.peekKeyAt(side, (tab.left + tab.right) / 2f, 40f))
        }
    }

    @Test
    fun gapBetweenPeekKeysResolvesToRestoreNotQuit() {
        val quit = metrics.peekKeyRect(DockSide.RIGHT, PeekKey.QUIT)
        assertEquals(PeekKey.QUIT, metrics.peekKeyAt(DockSide.RIGHT, quit.right - 1f, 40f))
        assertEquals(PeekKey.RESTORE, metrics.peekKeyAt(DockSide.RIGHT, quit.right + 1f, 40f))
    }

    @Test
    fun exclusionRectCoversTheRestingTouchAreaOnly() {
        assertEquals(
            TabRect(0, 0, 28, 80),
            rail.visibleRect(rail.dockedWindowX(DockSide.RIGHT, 0f, metrics), metrics),
        )
        assertEquals(
            TabRect(114, 0, 142, 80),
            rail.visibleRect(rail.dockedWindowX(DockSide.LEFT, 0f, metrics), metrics),
        )
    }

    @Test
    fun exclusionRectGrowsWithTheDrawerAndStaysUnderThePerEdgeLimit() {
        for (side in DockSide.entries) {
            val open = rail.visibleRect(rail.dockedWindowX(side, metrics.drawerReach.toFloat(), metrics), metrics)
            assertEquals(142, open?.width)
            assertTrue(requireNotNull(open).height <= 200)
        }
    }

    @Test
    fun exclusionRectIsAbsentWhenTheWindowIsOffScreen() {
        assertNull(rail.visibleRect(496, metrics))
        assertNull(rail.visibleRect(-142, metrics))
    }

    @Test
    fun visibleRectExcludesTheDrawerParkedInsideSideInsets() {
        val inset = TabRail(left = 40, top = 0, right = 456, bottom = 432, displayWidth = 496)
        assertTrue(inset.hasSideInsets)
        assertFalse(rail.hasSideInsets)
        for (side in DockSide.entries) {
            for (extension in listOf(0f, 50f, metrics.drawerReach.toFloat())) {
                val windowX = inset.dockedWindowX(side, extension, metrics)
                val visible = onScreen(requireNotNull(inset.visibleRect(windowX, metrics)), windowX)
                assertTrue(visible.first >= 40 && visible.last < 456)
                assertEquals(28 + extension.toInt(), visible.count())
            }
        }
    }
}
