package com.thedonmoose.farra.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class KeyLabelsTest {
    private val allKeys = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.values
        .flatMap { rows -> rows.flatMap { it.keys } }
    private fun key(id: String) = allKeys.first { it.id == id }

    @Test
    fun letterUppercaseIffShiftXorCaps() {
        val a = key("primary_a")
        assertEquals("a", resolveKeyLabel(a, shiftActive = false, capsLockOn = false).label)
        assertEquals("A", resolveKeyLabel(a, shiftActive = true, capsLockOn = false).label)
        assertEquals("A", resolveKeyLabel(a, shiftActive = false, capsLockOn = true).label)
        assertEquals("a", resolveKeyLabel(a, shiftActive = true, capsLockOn = true).label)
    }

    @Test
    fun lettersNeverHaveHints() {
        for (shift in listOf(false, true)) for (caps in listOf(false, true)) {
            assertNull(resolveKeyLabel(key("primary_q"), shift, caps).hint)
        }
    }

    @Test
    fun digitsFollowShiftOnlyAndInvertHint() {
        val one = key("primary_1")
        assertEquals(ResolvedKeyLabel("1", "!"), resolveKeyLabel(one, false, false))
        assertEquals(ResolvedKeyLabel("!", "1"), resolveKeyLabel(one, true, false))
        assertEquals(ResolvedKeyLabel("1", "!"), resolveKeyLabel(one, false, true))
        assertEquals(ResolvedKeyLabel("!", "1"), resolveKeyLabel(one, true, true))
    }

    @Test
    fun punctuationFollowsShiftOnly() {
        val comma = key("primary_comma")
        assertEquals(ResolvedKeyLabel(",", "<"), resolveKeyLabel(comma, false, true))
        assertEquals(ResolvedKeyLabel("<", ","), resolveKeyLabel(comma, true, true))
        assertEquals(ResolvedKeyLabel(">", "."), resolveKeyLabel(key("primary_dot"), true))
    }

    @Test
    fun keysWithoutShiftedValueAreUnchanged() {
        for (id in listOf("primary_space", "primary_shift", "sym_at", "sym_tab")) {
            val k = key(id)
            assertEquals(ResolvedKeyLabel(k.label, null), resolveKeyLabel(k, true, true))
        }
    }

    @Test
    fun symbolsShiftedLabelsMatchShiftedKeysOnSameUsage() {
        val symbols = KeyboardLayouts.THUMB_FIRST_HYBRID.layers.getValue(KeyboardLayer.SYMBOLS)
            .flatMap { it.keys }
        val withShifted = symbols.filter { it.shiftedLabel != null }
        assertEquals(9, withShifted.size)
        for (base in withShifted) {
            val usage = (base.behavior as KeyBehavior.HidKey).usageCode
            val match = symbols.firstOrNull {
                val b = it.behavior as? KeyBehavior.HidKey
                b != null && b.usageCode == usage && b.requiresShift
            }
            assertEquals("shifted key for ${base.id}", base.shiftedLabel, match?.label)
        }
    }

    @Test
    fun shiftedLabelsOnlyOnUnshiftedHidKeys() {
        for (k in allKeys.filter { it.shiftedLabel != null }) {
            val b = k.behavior as KeyBehavior.HidKey
            assertTrue(k.id, !b.requiresShift)
        }
    }

    @Test
    fun letterShiftedLabelIsUppercase() {
        val letters = allKeys.filter { it.isLetter }
        assertEquals(26, letters.size)
        letters.forEach { assertEquals(it.label.uppercase(Locale.ROOT), it.shiftedLabel) }
        assertEquals("I", key("primary_i").shiftedLabel)
    }
}
