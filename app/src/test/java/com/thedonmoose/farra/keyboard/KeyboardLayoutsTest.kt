package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.uinput.HidToLinuxKeyMap
import java.util.Locale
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
    fun allLayoutsHaveFiveValidRowsUniqueIdsAndMappedLinuxKeys() {
        val allLayouts = KeyboardLayoutId.entries.map { KeyboardLayouts.forId(it) }
        assertEquals(3, allLayouts.size)
        assertEquals(allLayouts.size, allLayouts.map { it.id }.toSet().size)

        val allIdsAcrossLayouts = mutableSetOf<String>()
        for (layout in allLayouts) {
            for (layer in KeyboardLayer.entries) {
                val rows = layout.layers.getValue(layer)
                assertEquals("Expected 5 rows in ${layout.id}/$layer", 5, rows.size)
                val keys = rows.flatMap { it.keys }
                assertEquals(
                    "Duplicate key IDs in ${layout.id}/$layer",
                    keys.size,
                    keys.map { it.id }.toSet().size,
                )
                for (key in keys) {
                    assertTrue("Duplicate key ID across layouts: ${key.id}", allIdsAcrossLayouts.add(key.id))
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
                        val linuxCode = HidToLinuxKeyMap.toLinuxKeyCode(behavior.usageCode)
                        assertNotNull(
                            "Missing HidToLinuxKeyMap entry for ${key.id}",
                            linuxCode,
                        )
                        assertTrue("Expected positive Linux keycode for ${key.id}", linuxCode!! > 0)
                    }
                }
                val expectedTarget = if (layer == KeyboardLayer.PRIMARY) {
                    KeyboardLayer.SYMBOLS
                } else {
                    KeyboardLayer.PRIMARY
                }
                assertTrue(
                    "Missing layer switch to $expectedTarget in ${layout.id}/$layer",
                    keys.any { (it.behavior as? KeyBehavior.SwitchLayer)?.targetLayer == expectedTarget },
                )
            }
        }
    }

    @Test
    fun allLayoutsReachEveryUsSymbolAndSetShiftedLabelsOnBaseKeys() {
        val requiredSymbols = setOf(
            "`", "~", "!", "@", "#", "$", "%", "^", "&", "*", "(", ")",
            "-", "_", "=", "+", "[", "]", "{", "}", "\\", "|",
            ";", ":", "'", "\"", ",", "<", ".", ">", "/", "?",
        )
        val baseKeyExpectedShift = mapOf(
            "1" to "!", "2" to "@", "3" to "#", "4" to "$", "5" to "%",
            "6" to "^", "7" to "&", "8" to "*", "9" to "(", "0" to ")",
            "`" to "~", "-" to "_", "=" to "+", "[" to "{", "]" to "}",
            "\\" to "|", ";" to ":", "'" to "\"", "," to "<", "." to ">", "/" to "?",
        )
        for (layoutId in KeyboardLayoutId.entries) {
            val layout = KeyboardLayouts.forId(layoutId)
            val allKeys = layout.layers.values.flatten().flatMap { it.keys }
            val reachable = mutableSetOf<String>()
            for (key in allKeys) {
                val behavior = key.behavior as? KeyBehavior.HidKey ?: continue
                if (key.label.length == 1 && key.label[0].isLetter()) {
                    assertTrue("${key.id} letter must have isLetter", key.isLetter)
                    assertEquals(key.label.uppercase(Locale.ROOT), key.shiftedLabel)
                } else if (!behavior.requiresShift && key.label in baseKeyExpectedShift) {
                    assertEquals(
                        "Expected shiftedLabel for ${key.id}",
                        baseKeyExpectedShift.getValue(key.label),
                        key.shiftedLabel,
                    )
                    assertTrue(
                        "Expected supportsLongPressSecondary for ${key.id}",
                        key.supportsLongPressSecondary,
                    )
                }
                reachable.add(key.label)
                if (key.supportsLongPressSecondary) {
                    reachable.add(key.shiftedLabel!!)
                }
            }
            val missing = requiredSymbols - reachable
            assertTrue("Layout ${layout.id} missing symbols: $missing", missing.isEmpty())
        }
    }

    @Test
    fun mechanical65HasTwentySixColsPixelLockedArrowsAndFunctionRow() {
        val layout = KeyboardLayouts.MECHANICAL_65
        for (layer in KeyboardLayer.entries) {
            val rows = layout.layers.getValue(layer)
            for ((index, row) in rows.withIndex()) {
                assertEquals("M65 row $index in $layer must have 26 cols", 26, row.totalCols)
                assertEquals(26, row.keys.sumOf { it.colSpan })
            }
            assertInvertedT(rows, expectedUpSpan = 22 until 24)
        }

        val primaryKeys = layout.layers.getValue(KeyboardLayer.PRIMARY).flatMap { it.keys }
        assertEquals(
            mapOf("-" to "_", "=" to "+", ";" to ":", "," to "<", "." to ">", "/" to "?"),
            primaryKeys.filter { it.label in setOf("-", "=", ";", ",", ".", "/") }
                .associate { it.label to it.shiftedLabel },
        )

        val symRows = layout.layers.getValue(KeyboardLayer.SYMBOLS)
        val fKeys = symRows[0].keys.dropLast(1)
        assertEquals((1..12).map { "F$it" }, fKeys.map { it.label })
        assertTrue(fKeys.all { it.style == KeyStyle.MODIFIER })
        assertEquals("Del", symRows[0].keys.last().label)

        val symLabels = symRows.flatMap { it.keys }.map { it.label }.toSet()
        assertTrue(symLabels.containsAll(setOf("Home", "End", "PgU", "PgD", "Del")))
    }

    @Test
    fun splitThumbHasOpenCenterGapOnEveryRowAndCenteredInvertedT() {
        val layout = KeyboardLayouts.SPLIT_THUMB_HANDHELD
        val primaryRows = layout.layers.getValue(KeyboardLayer.PRIMARY)
        primaryRows.forEach { assertEquals(26, it.totalCols) }
        for (rowIndex in 0..2) {
            val gap = placeRow(primaryRows[rowIndex]).single { it.key.behavior is KeyBehavior.Spacer }
            assertEquals(KeyStyle.SPACER, gap.key.style)
            assertEquals(10 until 16, gap.spanRange)
        }
        assertInvertedT(primaryRows, expectedUpSpan = 12 until 14)

        val symRows = layout.layers.getValue(KeyboardLayer.SYMBOLS)
        assertEquals(156, symRows[0].totalCols)
        val fRowPlaced = placeRow(symRows[0])
        val fGap = fRowPlaced.single { it.key.behavior is KeyBehavior.Spacer }
        assertEquals(60 until 96, fGap.spanRange)
        assertEquals((1..6).map { "F$it" }, fRowPlaced.filter { it.endColExclusive <= 60 }.map { it.key.label })
        assertEquals((7..12).map { "F$it" }, fRowPlaced.filter { it.startCol >= 96 }.map { it.key.label })
        assertTrue(fRowPlaced.filter { it.key.behavior !is KeyBehavior.Spacer }.all { it.key.style == KeyStyle.MODIFIER })

        for (rowIndex in 1..2) {
            assertEquals(26, symRows[rowIndex].totalCols)
            val gap = placeRow(symRows[rowIndex]).single { it.key.behavior is KeyBehavior.Spacer }
            assertEquals(KeyStyle.SPACER, gap.key.style)
            assertEquals(10 until 16, gap.spanRange)
        }
        assertInvertedT(symRows, expectedUpSpan = 12 until 14)

        for (layer in KeyboardLayer.entries) {
            val r4 = placeRow(layout.layers.getValue(layer)[3])
            val spacers = r4.filter { it.key.behavior is KeyBehavior.Spacer }
            assertEquals(listOf(10 until 12, 14 until 16), spacers.map { it.spanRange })
        }

        val symLabels = symRows.flatMap { it.keys }.map { it.label }.toSet()
        assertTrue(symLabels.containsAll(setOf("Esc", "Tab", "Del", "⌘", "Home", "End", "PgU", "PgD")))
    }

    private fun assertInvertedT(rows: List<KeyRow>, expectedUpSpan: IntRange) {
        val r4 = placeRow(rows[3])
        val r5 = placeRow(rows[4])
        val up = findByUsage(r4, HidDescriptors.KEY_UP)
        val left = findByUsage(r5, HidDescriptors.KEY_LEFT)
        val down = findByUsage(r5, HidDescriptors.KEY_DOWN)
        val right = findByUsage(r5, HidDescriptors.KEY_RIGHT)

        assertEquals(expectedUpSpan, up.spanRange)
        assertEquals(expectedUpSpan, down.spanRange)
        assertEquals(down.startCol, left.endColExclusive)
        assertEquals(down.endColExclusive, right.startCol)

        val upBounds = KeyGridGeometry.cellBounds(3, rows.size, up.startCol, up.key.colSpan, rows[3].totalCols, 1240, 626)
        val downBounds = KeyGridGeometry.cellBounds(4, rows.size, down.startCol, down.key.colSpan, rows[4].totalCols, 1240, 626)
        assertEquals(upBounds.left, downBounds.left, 0f)
        assertEquals(upBounds.right, downBounds.right, 0f)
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

    @Test
    fun enterStyleMarksExactlyTheEnterKeys() {
        for (id in KeyboardLayoutId.entries) {
            for ((layer, rows) in KeyboardLayouts.forId(id).layers) {
                val keys = rows.flatMap { it.keys }
                val enterKeys = keys.filter {
                    (it.behavior as? KeyBehavior.HidKey)?.usageCode == HidDescriptors.KEY_ENTER
                }
                assertEquals("$id $layer", 1, enterKeys.size)
                assertEquals("$id $layer", enterKeys, keys.filter { it.style == KeyStyle.ENTER })
            }
        }
    }
}
