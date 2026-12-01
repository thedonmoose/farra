package com.thedonmoose.farra.uhid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AsciiHidMapperTest {

    @Test
    fun mapsLowercaseLettersWithoutShift() {
        val strokes = AsciiHidMapper.mapText("az")
        assertEquals(
            listOf(
                HidKeyStroke(HidDescriptors.KEY_A, shift = false),
                HidKeyStroke(0x1D, shift = false),
            ),
            strokes,
        )
        for ((index, ch) in ('a'..'z').withIndex()) {
            val stroke = AsciiHidMapper.mapChar(ch)
            assertEquals(HidKeyStroke(HidDescriptors.KEY_A + index, shift = false), stroke)
        }
    }

    @Test
    fun mapsUppercaseLettersWithShift() {
        for ((index, ch) in ('A'..'Z').withIndex()) {
            val stroke = AsciiHidMapper.mapChar(ch)
            assertEquals(HidKeyStroke(HidDescriptors.KEY_A + index, shift = true), stroke)
        }
    }

    @Test
    fun mapsDigitsAndShiftedDigits() {
        val digits = "1234567890"
        val expectedCodes = listOf(0x1E, 0x1F, 0x20, 0x21, 0x22, 0x23, 0x24, 0x25, 0x26, 0x27)
        assertEquals(
            expectedCodes.map { HidKeyStroke(it, shift = false) },
            AsciiHidMapper.mapText(digits),
        )

        val shifted = "!@#$%^&*()"
        assertEquals(
            expectedCodes.map { HidKeyStroke(it, shift = true) },
            AsciiHidMapper.mapText(shifted),
        )
    }

    @Test
    fun mapsWhitespaceAndControlCharacters() {
        assertEquals(HidKeyStroke(HidDescriptors.KEY_SPACE, shift = false), AsciiHidMapper.mapChar(' '))
        assertEquals(HidKeyStroke(HidDescriptors.KEY_ENTER, shift = false), AsciiHidMapper.mapChar('\n'))
        assertEquals(HidKeyStroke(HidDescriptors.KEY_TAB, shift = false), AsciiHidMapper.mapChar('\t'))
        assertEquals(HidKeyStroke(HidDescriptors.KEY_BACKSPACE, shift = false), AsciiHidMapper.mapChar('\b'))
    }

    @Test
    fun mapsAllUsQwertyPunctuationAndSymbols() {
        val unshifted = "-=[]\\;'`,./"
        val shifted = "_+{}|:\"~<>?"
        val expectedCodes = listOf(0x2D, 0x2E, 0x2F, 0x30, 0x31, 0x33, 0x34, 0x35, 0x36, 0x37, 0x38)

        assertEquals(
            expectedCodes.map { HidKeyStroke(it, shift = false) },
            AsciiHidMapper.mapText(unshifted),
        )
        assertEquals(
            expectedCodes.map { HidKeyStroke(it, shift = true) },
            AsciiHidMapper.mapText(shifted),
        )
    }

    @Test
    fun coversEveryPrintableAsciiCharacter() {
        for (code in 0x20..0x7E) {
            val ch = code.toChar()
            val stroke = AsciiHidMapper.mapChar(ch)
            assertTrue("Expected mapping for '$ch' ($code)", stroke != null)
            assertTrue(stroke!!.usageCode in HidDescriptors.KEY_CODE_MIN..HidDescriptors.KEY_CODE_MAX)
        }
    }

    @Test
    fun skipsUnsupportedCharactersCleanly() {
        assertNull(AsciiHidMapper.mapChar('\r'))
        assertNull(AsciiHidMapper.mapChar('\u0000'))
        assertNull(AsciiHidMapper.mapChar('é'))
        assertNull(AsciiHidMapper.mapChar('€'))
        assertNull(AsciiHidMapper.mapChar('中'))

        val strokes = AsciiHidMapper.mapText("hi 🚀!\n")
        assertEquals(
            listOf(
                HidKeyStroke(0x0B, shift = false),
                HidKeyStroke(0x0C, shift = false),
                HidKeyStroke(HidDescriptors.KEY_SPACE, shift = false),
                HidKeyStroke(0x1E, shift = true),
                HidKeyStroke(HidDescriptors.KEY_ENTER, shift = false),
            ),
            strokes,
        )
        assertFalse(strokes.any { it.usageCode == 0 })
    }
}
