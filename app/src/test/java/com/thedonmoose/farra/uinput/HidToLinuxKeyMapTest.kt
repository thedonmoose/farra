package com.thedonmoose.farra.uinput

import com.thedonmoose.farra.uhid.AsciiHidMapper
import com.thedonmoose.farra.uhid.HidDescriptors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidToLinuxKeyMapTest {

    @Test
    fun mapsAllPrintableAsciiAndControlCharactersFromAsciiHidMapper() {
        val chars = (0x20..0x7E).map { it.toChar() } + listOf('\n', '\t', '\b')
        for (ch in chars) {
            val stroke = AsciiHidMapper.mapChar(ch)
            assertNotNull("Missing ASCII HID mapping for '$ch'", stroke)
            val linuxCode = HidToLinuxKeyMap.toLinuxKeyCode(stroke!!.usageCode)
            assertNotNull("Missing Linux key mapping for usage 0x${stroke.usageCode.toString(16)}", linuxCode)
            assertTrue(linuxCode!! > 0)
        }
        assertNotNull(HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_SHIFT))
    }

    @Test
    fun mapsKeyDescriptorAndModifierConstantsToExpectedLinuxCodes() {
        assertEquals(30, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_A))
        assertEquals(28, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_ENTER))
        assertEquals(1, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_ESCAPE))
        assertEquals(14, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_BACKSPACE))
        assertEquals(15, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_TAB))
        assertEquals(57, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_SPACE))

        assertEquals(106, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_RIGHT_ARROW))
        assertEquals(105, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_ARROW))
        assertEquals(108, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_DOWN_ARROW))
        assertEquals(103, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_UP_ARROW))

        assertEquals(29, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_CTRL))
        assertEquals(42, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_SHIFT))
        assertEquals(56, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_ALT))
        assertEquals(125, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_LEFT_GUI))
        assertEquals(97, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_RIGHT_CTRL))
        assertEquals(54, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_RIGHT_SHIFT))
        assertEquals(100, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_RIGHT_ALT))
        assertEquals(126, HidToLinuxKeyMap.toLinuxKeyCode(HidDescriptors.KEY_RIGHT_GUI))
    }

    @Test
    fun mapsNavigationAndFunctionKeys() {
        val fKeys = (0x3A..0x43).map { HidToLinuxKeyMap.toLinuxKeyCode(it) }
        assertEquals((59..68).toList(), fKeys)
        assertEquals(87, HidToLinuxKeyMap.toLinuxKeyCode(0x44))
        assertEquals(88, HidToLinuxKeyMap.toLinuxKeyCode(0x45))

        assertEquals(110, HidToLinuxKeyMap.toLinuxKeyCode(0x49))
        assertEquals(102, HidToLinuxKeyMap.toLinuxKeyCode(0x4A))
        assertEquals(104, HidToLinuxKeyMap.toLinuxKeyCode(0x4B))
        assertEquals(111, HidToLinuxKeyMap.toLinuxKeyCode(0x4C))
        assertEquals(107, HidToLinuxKeyMap.toLinuxKeyCode(0x4D))
        assertEquals(109, HidToLinuxKeyMap.toLinuxKeyCode(0x4E))
    }

    @Test
    fun allLinuxKeyCodesIsDistinctSortedAndIncludesModifiers() {
        val codes = HidToLinuxKeyMap.allLinuxKeyCodes()
        assertEquals(codes.toList().distinct().sorted(), codes.toList())
        assertTrue(codes.contains(30))
        assertTrue(codes.contains(29))
        assertTrue(codes.contains(126))
    }

    @Test
    fun unmappedAndOutOfRangeUsageCodesReturnNull() {
        assertNull(HidToLinuxKeyMap.toLinuxKeyCode(0x00))
        assertNull(HidToLinuxKeyMap.toLinuxKeyCode(0x03))
        assertNull(HidToLinuxKeyMap.toLinuxKeyCode(0xE8))
        assertNull(HidToLinuxKeyMap.toLinuxKeyCode(0xFF))
    }
}
