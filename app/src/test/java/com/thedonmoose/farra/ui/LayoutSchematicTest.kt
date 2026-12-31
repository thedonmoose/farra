package com.thedonmoose.farra.ui

import com.thedonmoose.farra.settings.KeyboardLayoutId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutSchematicTest {

    @Test
    fun unsplitLayoutsPutAFullWidthPadAboveEveryKey() {
        for (layout in listOf(KeyboardLayoutId.THUMB_FIRST_HYBRID, KeyboardLayoutId.MECHANICAL_65)) {
            val pad = shapes(layout, SchematicRole.PAD).single().bounds
            assertTrue(pad.width > pad.height * 3)
            for (shape in keyShapes(layout)) assertTrue(shape.bounds.top > pad.bottom)
        }
    }

    @Test
    fun splitThumbPutsAnUprightPadBetweenTheHalvesWithNoTopStrip() {
        val layout = KeyboardLayoutId.SPLIT_THUMB_HANDHELD
        val pad = shapes(layout, SchematicRole.PAD).single().bounds
        assertTrue(pad.height > pad.width)
        for (shape in shapes(layout, SchematicRole.KEY)) {
            assertTrue(shape.bounds.right < pad.left || shape.bounds.left > pad.right)
        }
        assertTrue(shapes(layout, SchematicRole.KEY).minOf { it.bounds.top } < pad.center.y)
    }

    @Test
    fun splitThumbFlanksUpWithClicksAboveAnInvertedT() {
        val layout = KeyboardLayoutId.SPLIT_THUMB_HANDHELD
        val (up, left, down, right) = shapes(layout, SchematicRole.ARROW).map { it.bounds }
        val (leftClick, rightClick) = shapes(layout, SchematicRole.CLICK).map { it.bounds }

        assertEquals(down.center.x, up.center.x, 0.01f)
        assertTrue(left.center.x < down.center.x && down.center.x < right.center.x)
        assertTrue(up.bottom < down.top)
        assertTrue(leftClick.right < up.left && up.right < rightClick.left)
    }

    @Test
    fun onlyMechAndSplitThumbHaveArrows() {
        assertEquals(0, shapes(KeyboardLayoutId.THUMB_FIRST_HYBRID, SchematicRole.ARROW).size)
        assertEquals(4, shapes(KeyboardLayoutId.MECHANICAL_65, SchematicRole.ARROW).size)
        assertEquals(4, shapes(KeyboardLayoutId.SPLIT_THUMB_HANDHELD, SchematicRole.ARROW).size)
    }

    @Test
    fun everyLayoutHasOneEnterAndStaysInsideTheScreen() {
        for (layout in KeyboardLayoutId.entries) {
            val screen = shapes(layout, SchematicRole.SCREEN).single().bounds
            assertEquals(1, shapes(layout, SchematicRole.ENTER).size)
            for (shape in layoutSchematic(layout)) {
                assertTrue(shape.bounds.left >= screen.left && shape.bounds.right <= screen.right)
                assertTrue(shape.bounds.top >= screen.top && shape.bounds.bottom <= screen.bottom)
            }
        }
    }

    private fun shapes(layout: KeyboardLayoutId, role: SchematicRole) =
        layoutSchematic(layout).filter { it.role == role }

    private fun keyShapes(layout: KeyboardLayoutId) =
        layoutSchematic(layout).filter { it.role != SchematicRole.SCREEN && it.role != SchematicRole.PAD }
}
