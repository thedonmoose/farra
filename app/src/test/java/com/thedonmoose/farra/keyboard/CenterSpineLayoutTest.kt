package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.SplitThumbPadPosition
import com.thedonmoose.farra.ui.buildPlacedKeys
import com.thedonmoose.farra.ui.hitTestKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CenterSpineLayoutTest {

    private val split = KeyboardLayouts.SPLIT_THUMB_HANDHELD
    private val spine = KeyboardLayouts.SPLIT_THUMB_CENTER_SPINE

    private fun PreviewRect.overlaps(other: PreviewRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    private fun placedBounds(layer: KeyboardLayer, widthPx: Int, heightPx: Int): Map<KeySpec, PreviewRect> {
        val rows = spine.layers.getValue(layer)
        return buildPlacedKeys(rows).associate { placed ->
            placed.key to KeyGridGeometry.cellBounds(
                rowIndex = placed.rowIndex,
                rowCount = rows.size,
                startCol = placed.startCol,
                colSpan = placed.key.colSpan,
                totalCols = rows[placed.rowIndex].totalCols,
                widthPx = widthPx,
                heightPx = heightPx,
            )
        }
    }

    @Test
    fun centerSpineAppliesOnlyToSplitThumb() {
        for (position in SplitThumbPadPosition.entries) {
            assertSame(
                KeyboardLayouts.THUMB_FIRST_HYBRID,
                KeyboardLayouts.forSettings(KeyboardLayoutId.THUMB_FIRST_HYBRID, position),
            )
            assertSame(
                KeyboardLayouts.MECHANICAL_65,
                KeyboardLayouts.forSettings(KeyboardLayoutId.MECHANICAL_65, position),
            )
        }
        val id = KeyboardLayoutId.SPLIT_THUMB_HANDHELD
        assertSame(split, KeyboardLayouts.forSettings(id, SplitThumbPadPosition.TOP))
        assertSame(spine, KeyboardLayouts.forSettings(id, SplitThumbPadPosition.CENTER))
    }

    @Test
    fun onlyTheFunctionRowDiffersFromSplitThumb() {
        assertEquals(split.layers[KeyboardLayer.PRIMARY], spine.layers[KeyboardLayer.PRIMARY])

        val splitSymbols = split.layers.getValue(KeyboardLayer.SYMBOLS)
        val spineSymbols = spine.layers.getValue(KeyboardLayer.SYMBOLS)
        assertEquals(splitSymbols.drop(1), spineSymbols.drop(1))
        assertEquals(
            splitSymbols.first().keys.map { it.id to it.behavior },
            spineSymbols.first().keys.map { it.id to it.behavior },
        )
    }

    @Test
    fun padAndButtonsNeverOverlapKeysOrEachOther() {
        for ((widthPx, heightPx) in listOf(1195 to 927, 1194 to 926, 780 to 601, 401 to 333)) {
            val bounds = CenterSpineGeometry.bounds(widthPx, heightPx)
            val controls = listOf(bounds.pad, bounds.leftButton, bounds.rightButton)
            for (layer in KeyboardLayer.entries) {
                for ((key, keyBounds) in placedBounds(layer, widthPx, heightPx)) {
                    controls.forEach { control ->
                        assertFalse("${key.id} at ${widthPx}x$heightPx", control.overlaps(keyBounds))
                    }
                }
            }
            assertFalse(bounds.pad.overlaps(bounds.leftButton))
            assertFalse(bounds.pad.overlaps(bounds.rightButton))
            assertFalse(bounds.leftButton.overlaps(bounds.rightButton))
        }
    }

    @Test
    fun buttonsFlankUpArrowWithoutGaps() {
        val bounds = CenterSpineGeometry.bounds(1195, 927)
        for (layer in KeyboardLayer.entries) {
            val up = placedBounds(layer, 1195, 927).entries.single { it.key.label == "↑" }.value
            assertEquals(up.left, bounds.leftButton.right, 0f)
            assertEquals(up.right, bounds.rightButton.left, 0f)
            assertEquals(up.top, bounds.leftButton.top, 0f)
            assertEquals(up.bottom, bounds.rightButton.bottom, 0f)
        }
    }

    @Test
    fun matchesSpecSizesOnThor() {
        val scale = 10
        val bounds = CenterSpineGeometry.bounds(518 * scale, 402 * scale)
        val capInsets = 3f
        assertEquals(116.5f, bounds.pad.width / scale - capInsets, 0.1f)
        assertEquals(238.2f, bounds.pad.height / scale - capInsets, 0.1f)

        val q = placedBounds(KeyboardLayer.PRIMARY, 518 * scale, 402 * scale).entries.single { it.key.label == "q" }.value
        assertEquals(36.8f, q.width / scale - capInsets, 0.1f)
        assertEquals(77.4f, q.height / scale - capInsets, 0.1f)
    }

    @Test
    fun keyGridIgnoresTouchesInsideTheSpine() {
        val bounds = CenterSpineGeometry.bounds(1195, 927)
        for (layer in KeyboardLayer.entries) {
            for (control in listOf(bounds.pad, bounds.leftButton, bounds.rightButton)) {
                for (x in listOf(control.left + 1f, control.right - 1f)) {
                    for (y in listOf(control.top + 1f, control.bottom - 1f)) {
                        assertNull(hitTestKey(x, y, 1195f, 927f, spine.layers.getValue(layer)))
                    }
                }
            }
        }
    }
}
