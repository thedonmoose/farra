package com.thedonmoose.farra.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeypressPreviewTest {

    private fun key(id: String, style: KeyStyle = KeyStyle.STANDARD) = KeySpec(
        id = id,
        label = id,
        colSpan = 2,
        style = style,
        behavior = KeyBehavior.HidKey(usageCode = 4),
    )

    @Test
    fun onlyStandardAndNumberStylesAreEligible() {
        val eligible = KeyStyle.entries.filter { isKeypressPreviewEligible(it) }
        assertEquals(listOf(KeyStyle.STANDARD, KeyStyle.NUMBER), eligible)
    }

    @Test
    fun layoutModifiersAndSpecialKeysAreNotEligible() {
        val layout = KeyboardLayouts.THUMB_FIRST_HYBRID
        val labels = layout.layers.values.flatten().flatMap { it.keys }
            .filter { isKeypressPreviewEligible(it) }
            .map { it.label }
        listOf("⇧", "Ctrl", "Alt", "⌘", "⌫", "Esc", "Tab", "Del", "Home", "End", "space", "↵").forEach {
            assertFalse(it in labels)
        }
        assertTrue("q" in labels)
        assertTrue("1" in labels)
    }

    @Test
    fun bubbleSitsAboveKeyAndIsLarger() {
        val keyRect = PreviewRect(left = 100f, top = 200f, width = 50f, height = 60f)
        val container = PreviewRect(0f, 150f, 400f, 300f)
        val bubble = KeypressPreviewGeometry.bubbleBounds(keyRect, container, gapPx = 4f, edgeMarginPx = 4f)

        assertTrue(bubble.width > keyRect.width)
        assertTrue(bubble.height > keyRect.height)
        assertEquals(keyRect.top - 4f, bubble.bottom, 1e-3f)
        assertEquals(keyRect.left + keyRect.width / 2f, bubble.left + bubble.width / 2f, 1e-3f)
    }

    @Test
    fun bubbleClampsToLeftAndRightEdges() {
        val container = PreviewRect(10f, 150f, 400f, 300f)
        val left = KeypressPreviewGeometry.bubbleBounds(
            PreviewRect(10f, 300f, 20f, 50f), container, gapPx = 4f, edgeMarginPx = 6f,
        )
        val right = KeypressPreviewGeometry.bubbleBounds(
            PreviewRect(390f, 300f, 20f, 50f), container, gapPx = 4f, edgeMarginPx = 6f,
        )

        assertEquals(16f, left.left, 1e-3f)
        assertEquals(404f, right.right, 1e-3f)
    }

    @Test
    fun bubbleTopClampsToZero() {
        val bubble = KeypressPreviewGeometry.bubbleBounds(
            PreviewRect(100f, 10f, 40f, 50f),
            PreviewRect(0f, 0f, 400f, 300f),
            gapPx = 4f,
            edgeMarginPx = 4f,
        )
        assertEquals(0f, bubble.top, 1e-3f)
    }

    @Test
    fun gridCellBoundsMatchRoundedColumnMath() {
        val cell = KeyGridGeometry.cellBounds(
            rowIndex = 1, rowCount = 5, startCol = 3, colSpan = 2, totalCols = 20,
            widthPx = 1000, heightPx = 500,
        )
        assertEquals(PreviewRect(150f, 100f, 100f, 100f), cell)
    }

    @Test
    fun multiTouchShowsAllActiveEligibleKeys() {
        val tracker = KeypressPreviewTracker()
        assertTrue(tracker.press(0, key("a")))
        assertTrue(tracker.press(1, key("s")))
        assertFalse(tracker.press(2, key("shift", KeyStyle.MODIFIER)))
        assertEquals(setOf("a", "s"), tracker.visibleKeyIds)
    }

    @Test
    fun releasedKeyLingersThenExpires() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key("a"))
        tracker.release(0, nowMs = 1000L)

        assertEquals(setOf("a"), tracker.visibleKeyIds)
        assertEquals(1065L, tracker.nextDeadlineMs())
        assertFalse(tracker.expire(1064L))
        assertEquals(setOf("a"), tracker.visibleKeyIds)
        assertTrue(tracker.expire(1065L))
        assertTrue(tracker.isEmpty)
        assertNull(tracker.nextDeadlineMs())
    }

    @Test
    fun repressDuringLingerCancelsPendingDismissal() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key("a"))
        tracker.release(0, 1000L)
        tracker.press(1, key("a"))

        assertNull(tracker.nextDeadlineMs())
        assertFalse(tracker.expire(5000L))
        assertEquals(setOf("a"), tracker.visibleKeyIds)
    }

    @Test
    fun releasingOnePointerOfSharedKeyDoesNotLinger() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key("a"))
        tracker.press(1, key("a"))
        tracker.release(0, 1000L)

        assertNull(tracker.nextDeadlineMs())
        assertEquals(setOf("a"), tracker.visibleKeyIds)
    }

    @Test
    fun layerSwitchDropsKeysMissingFromNewLayer() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key("primary_q"))
        tracker.press(1, key("shared"))
        tracker.release(1, 1000L)
        tracker.press(2, key("primary_w"))
        tracker.release(2, 1000L)

        assertTrue(tracker.retainKeys(setOf("shared", "sym_1")))
        assertEquals(setOf("shared"), tracker.visibleKeyIds)
        assertFalse(tracker.retainKeys(setOf("shared")))
    }

    @Test
    fun clearDropsActiveAndLingeringPreviews() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key("a"))
        tracker.press(1, key("s"))
        tracker.release(1, 1000L)
        tracker.clear()

        assertTrue(tracker.isEmpty)
        assertNull(tracker.nextDeadlineMs())
    }

    @Test
    fun lingerDurationIsSixtyFiveMillis() {
        assertEquals(65L, KEYPRESS_PREVIEW_LINGER_MS)
    }
}
