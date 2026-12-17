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
    fun lingeringPreviewKeepsLabelCapturedAtPress() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key("a"), label = "A")
        tracker.release(0, nowMs = 1000L)
        assertEquals("A", tracker.labelFor("a"))

        tracker.press(1, key("a"), label = "a")
        assertEquals("a", tracker.labelFor("a"))

        tracker.release(1, nowMs = 2000L)
        tracker.expire(2065L)
        assertNull(tracker.labelFor("a"))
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

    @Test
    fun pressingLayerSwitchWhileKeyHeldPrunesOldLayerPreview() {
        val engine = KeyboardEngine(listener = { })
        val tracker = KeypressPreviewTracker()
        val primary = engine.currentRows().flatMap { it.keys }
        val q = primary.first { it.id == "primary_q" }
        val toSymbols = primary.first { it.behavior is KeyBehavior.SwitchLayer }

        engine.onPointerDown(0, q)
        tracker.press(0, q)
        engine.onPointerDown(1, toSymbols)
        assertFalse(tracker.press(1, toSymbols))

        val symbolIds = engine.currentRows().flatMap { it.keys }.map { it.id }.toSet()
        assertEquals(KeyboardLayer.SYMBOLS, engine.snapshot.activeLayer)
        assertTrue(tracker.retainKeys(symbolIds))
        assertTrue(tracker.isEmpty)
    }

    @Test
    fun symbolsRowZeroEdgeKeysClampWithinKeyboardAndTop() {
        val rows = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.SYMBOLS)
        val row0 = rows.first()
        val esc = row0.keys.first { it.id == "sym_esc" }
        val rparen = row0.keys.first { it.id == "sym_rparen" }
        val container = PreviewRect(left = 20f, top = 300f, width = 1000f, height = 500f)

        fun bubble(key: KeySpec): PreviewRect {
            var startCol = 0
            for (k in row0.keys) {
                if (k === key) break
                startCol += k.colSpan
            }
            val cell = KeyGridGeometry.cellBounds(
                rowIndex = 0, rowCount = rows.size, startCol = startCol, colSpan = key.colSpan,
                totalCols = row0.totalCols, widthPx = 1000, heightPx = 500,
            )
            val keyBounds = cell.copy(left = cell.left + container.left, top = cell.top + container.top)
            return KeypressPreviewGeometry.bubbleBounds(keyBounds, container, gapPx = 4f, edgeMarginPx = 6f)
        }

        val escBubble = bubble(esc)
        val parenBubble = bubble(rparen)
        assertEquals(container.left + 6f, escBubble.left, 1e-3f)
        assertEquals(container.right - 6f, parenBubble.right, 1e-3f)
        assertTrue(escBubble.bottom <= container.top)
        assertTrue(escBubble.top >= 0f)

        val clampedTop = KeypressPreviewGeometry.bubbleBounds(
            PreviewRect(20f, 10f, 100f, 100f), container, gapPx = 4f, edgeMarginPx = 6f,
        )
        assertEquals(0f, clampedTop.top, 1e-3f)
    }
}

class KeypressPreviewLabelOverrideTest {
    private val key = KeySpec(
        id = "k1",
        label = "1",
        colSpan = 1,
        style = KeyStyle.NUMBER,
        behavior = KeyBehavior.HidKey(0x1E),
        shiftedLabel = "!",
    )

    @org.junit.Test
    fun overrideAppliesOnlyToVisibleKeyAndResetsOnRepressAndExpiry() {
        val tracker = KeypressPreviewTracker(lingerMs = 65)
        org.junit.Assert.assertFalse(tracker.overrideLabel("k1", "!"))

        tracker.press(0, key)
        org.junit.Assert.assertTrue(tracker.overrideLabel("k1", "!"))
        org.junit.Assert.assertEquals("!", tracker.labelFor("k1"))

        tracker.release(0, nowMs = 100)
        org.junit.Assert.assertEquals("!", tracker.labelFor("k1"))

        tracker.press(1, key)
        org.junit.Assert.assertEquals(key.label, tracker.labelFor("k1"))

        tracker.overrideLabel("k1", "!")
        tracker.release(1, nowMs = 200)
        tracker.expire(nowMs = 300)
        org.junit.Assert.assertNull(tracker.labelFor("k1"))
    }

    @org.junit.Test
    fun clearDropsOverrides() {
        val tracker = KeypressPreviewTracker()
        tracker.press(0, key)
        tracker.overrideLabel("k1", "!")
        tracker.clear()
        org.junit.Assert.assertNull(tracker.labelFor("k1"))
    }
}
