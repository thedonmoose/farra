package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.uinput.HidToLinuxKeyMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutsTest {
    private data class PlacedKey(
        val key: KeySpec,
        val startCol: Int,
        val endColExclusive: Int,
    ) {
        val spanRange: IntRange
            get() = startCol until endColExclusive
    }

    private fun placeRow(row: KeyRow): List<PlacedKey> {
        var col = 0
        return row.keys.map { key ->
            val start = col
            val end = col + key.colSpan
            col = end
            PlacedKey(key, start, end)
        }
    }

    private fun findByUsage(placed: List<PlacedKey>, usageCode: Int): PlacedKey =
        placed.first { (it.key.behavior as? KeyBehavior.HidKey)?.usageCode == usageCode }

    private fun findByLabel(placed: List<PlacedKey>, label: String): PlacedKey =
        placed.first { it.key.label == label }

    @Test
    fun thumbFirstHybridHasFiveTwentyColumnRowsPerLayer() {
        val layout = KeyboardLayouts.THUMB_FIRST_HYBRID
        for (layer in KeyboardLayer.entries) {
            val rows = layout.layers.getValue(layer)
            assertEquals("Expected 5 rows in $layer", 5, rows.size)
            for ((index, row) in rows.withIndex()) {
                assertEquals("Row $index in $layer must have 20 cols", 20, row.totalCols)
                assertEquals(20, row.keys.sumOf { it.colSpan })
            }
        }
    }

    @Test
    fun thumbFirstHybridHasUniqueIdsAndValidHidUsages() {
        val layout = KeyboardLayouts.THUMB_FIRST_HYBRID
        for (layer in KeyboardLayer.entries) {
            val keys = layout.layers.getValue(layer).flatMap { it.keys }
            val uniqueIds = keys.map { it.id }.toSet()
            assertEquals("Duplicate key IDs found in $layer", keys.size, uniqueIds.size)

            for (key in keys) {
                val behavior = key.behavior
                if (behavior is KeyBehavior.HidKey) {
                    val validRegular =
                        behavior.usageCode in HidDescriptors.KEY_CODE_MIN..HidDescriptors.KEY_CODE_MAX
                    val validModifier =
                        behavior.usageCode in HidDescriptors.KEY_MODIFIER_MIN..HidDescriptors.KEY_MODIFIER_MAX
                    assertTrue(
                        "Invalid HID usage 0x${behavior.usageCode.toString(16)} for ${key.id}",
                        validRegular || validModifier,
                    )
                }
            }
        }
    }

    @Test
    fun everyHidKeyInThumbFirstHybridMapsInHidToLinuxKeyMap() {
        val layout = KeyboardLayouts.THUMB_FIRST_HYBRID
        val hidKeys = layout.layers.values
            .flatten()
            .flatMap { it.keys }
            .mapNotNull { key ->
                (key.behavior as? KeyBehavior.HidKey)?.let { key.id to it }
            }

        assertTrue(hidKeys.isNotEmpty())
        for ((keyId, behavior) in hidKeys) {
            val linuxCode = HidToLinuxKeyMap.toLinuxKeyCode(behavior.usageCode)
            assertNotNull(
                "Missing HidToLinuxKeyMap entry for $keyId (usage=0x${behavior.usageCode.toString(16)})",
                linuxCode,
            )
            assertTrue("Expected positive Linux keycode for $keyId", linuxCode!! > 0)
        }
        assertNotNull(HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_SHIFT))
    }

    @Test
    fun symbolsLayerHasPixelLockedInvertedTArrows() {
        val symRows = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.SYMBOLS)
        val r4 = placeRow(symRows[3])
        val r5 = placeRow(symRows[4])

        val up = findByUsage(r4, HidDescriptors.KEY_UP)
        val left = findByUsage(r5, HidDescriptors.KEY_LEFT)
        val down = findByUsage(r5, HidDescriptors.KEY_DOWN)
        val right = findByUsage(r5, HidDescriptors.KEY_RIGHT)

        assertEquals(13 until 15, up.spanRange)
        assertEquals(13 until 15, down.spanRange)
        assertEquals(up.startCol, down.startCol)
        assertEquals(up.endColExclusive, down.endColExclusive)
        assertEquals(down.startCol, left.endColExclusive)
        assertEquals(down.endColExclusive, right.startCol)
    }

    @Test
    fun symbolsLayerKeyPositionsMatchSpec() {
        val symRows = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.SYMBOLS)
        val r1 = placeRow(symRows[0])
        val r2 = placeRow(symRows[1])
        val r3 = placeRow(symRows[2])
        val r4 = placeRow(symRows[3])
        val r5 = placeRow(symRows[4])

        assertEquals(0 until 2, findByLabel(r1, "Esc").spanRange)
        assertEquals(0 until 2, findByLabel(r2, "Tab").spanRange)
        assertEquals(0 until 2, findByLabel(r3, ">").spanRange)
        assertEquals(3 until 5, findByLabel(r4, "Ctrl").spanRange)
        assertEquals(3 until 5, findByLabel(r5, "⌘").spanRange)

        val alt = findByLabel(r4, "Alt")
        val up = findByLabel(r4, "↑")
        val question = findByLabel(r4, "?")
        val backspace = findByLabel(r4, "⌫")

        assertEquals(up.startCol, alt.endColExclusive)
        assertEquals(up.endColExclusive, question.startCol)
        assertEquals(question.endColExclusive, backspace.startCol)
    }

    @Test
    fun symbolsLayerShiftedCharactersUseCorrectBaseUsages() {
        val symKeys = KeyboardLayouts.THUMB_FIRST_HYBRID.layers
            .getValue(KeyboardLayer.SYMBOLS)
            .flatMap { it.keys }
            .associateBy { it.label }

        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_2, requiresShift = true), symKeys.getValue("@").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_1, requiresShift = true), symKeys.getValue("!").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_DOT, requiresShift = true), symKeys.getValue(">").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_SLASH, requiresShift = true), symKeys.getValue("?").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_MINUS, requiresShift = true), symKeys.getValue("_").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_EQUAL, requiresShift = true), symKeys.getValue("+").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_GRAVE, requiresShift = true), symKeys.getValue("~").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_LEFT_BRACKET, requiresShift = true), symKeys.getValue("{").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_RIGHT_BRACKET, requiresShift = true), symKeys.getValue("}").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_BACKSLASH, requiresShift = true), symKeys.getValue("|").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_SEMICOLON, requiresShift = true), symKeys.getValue(":").behavior)
        assertEquals(KeyBehavior.HidKey(HidDescriptors.KEY_APOSTROPHE, requiresShift = true), symKeys.getValue("\"").behavior)
    }

    @Test
    fun primaryLayerNumberRowAndHomeRowSpacersMatchSpec() {
        val primaryRows = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.PRIMARY)
        val r1 = primaryRows[0].keys
        assertEquals(listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")"), r1.map { it.shiftedLabel })
        assertTrue(r1.all { it.style == KeyStyle.NUMBER })

        val r3 = placeRow(primaryRows[2])
        assertEquals(KeyStyle.SPACER, r3.first().key.style)
        assertEquals(KeyBehavior.Spacer, r3.first().key.behavior)
        assertEquals(0 until 1, r3.first().spanRange)
        assertEquals(KeyStyle.SPACER, r3.last().key.style)
        assertEquals(KeyBehavior.Spacer, r3.last().key.behavior)
        assertEquals(19 until 20, r3.last().spanRange)
    }

    @Test
    fun modelValidationRejectsInvalidSpecs() {
        assertThrows(IllegalArgumentException::class.java) {
            KeySpec(
                id = " ",
                label = "a",
                colSpan = 2,
                style = KeyStyle.STANDARD,
                behavior = KeyBehavior.HidKey(HidDescriptors.KEY_A),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            KeySpec(
                id = "a",
                label = "a",
                colSpan = 0,
                style = KeyStyle.STANDARD,
                behavior = KeyBehavior.HidKey(HidDescriptors.KEY_A),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            KeyRow(
                totalCols = 4,
                keys = listOf(
                    KeySpec("a", "a", 2, KeyStyle.STANDARD, KeyBehavior.HidKey(HidDescriptors.KEY_A)),
                ),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            KeyboardLayout(
                id = "incomplete",
                name = "Incomplete",
                layers = mapOf(
                    KeyboardLayer.PRIMARY to listOf(
                        KeyRow(
                            totalCols = 2,
                            keys = listOf(
                                KeySpec("a", "a", 2, KeyStyle.STANDARD, KeyBehavior.HidKey(HidDescriptors.KEY_A)),
                            ),
                        ),
                    ),
                ),
            )
        }
    }
}
