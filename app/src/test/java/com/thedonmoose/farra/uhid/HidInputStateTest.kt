package com.thedonmoose.farra.uhid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidInputStateTest {

    @Test
    fun mousePreservesButtonsAcrossMoveAndScrollAndClampsAxes() {
        val mouse = MouseReportState()

        val downLeft = mouse.button(HidDescriptors.BUTTON_LEFT, down = true)
        assertArrayEquals(byteArrayOf(0x01, 0, 0, 0, 0, 0, 0), downLeft)
        assertTrue(mouse.hasActiveInput())

        val downRight = mouse.button(HidDescriptors.BUTTON_RIGHT or 0xE0, down = true)
        assertArrayEquals(byteArrayOf(0x03, 0, 0, 0, 0, 0, 0), downRight)

        val move = mouse.move(dx = 50000, dy = -40000)
        assertArrayEquals(
            byteArrayOf(0x03, 0xFF.toByte(), 0x7F, 0x01, 0x80.toByte(), 0, 0),
            move,
        )

        val scroll = mouse.scroll(vertical = 200, horizontal = -200)
        assertArrayEquals(
            byteArrayOf(0x03, 0, 0, 0, 0, 127, (-127).toByte()),
            scroll,
        )

        val upLeft = mouse.button(HidDescriptors.BUTTON_LEFT, down = false)
        assertArrayEquals(byteArrayOf(0x02, 0, 0, 0, 0, 0, 0), upLeft)

        val released = mouse.releaseAll()
        assertArrayEquals(ByteArray(HidDescriptors.MOUSE_REPORT_SIZE), released)
        assertFalse(mouse.hasActiveInput())
    }

    @Test
    fun keyboardMapsModifiersAnd6KroRolloverAndCompactsOnRelease() {
        val keyboard = KeyboardReportState()

        val modDown = keyboard.key(HidDescriptors.KEY_LEFT_CTRL, down = true)!!
        assertArrayEquals(byteArrayOf(0x01, 0, 0, 0, 0, 0, 0, 0), modDown)
        assertTrue(keyboard.hasActiveInput())

        val secondModDown = keyboard.key(HidDescriptors.KEY_RIGHT_GUI, down = true)!!
        assertArrayEquals(byteArrayOf(0x81.toByte(), 0, 0, 0, 0, 0, 0, 0), secondModDown)

        for (usage in 0x04..0x09) {
            keyboard.key(usage, down = true)
        }
        val duplicate = keyboard.key(0x05, down = true)!!
        val overflow = keyboard.key(0x0A, down = true)!!
        val expectedSix = byteArrayOf(0x81.toByte(), 0, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09)
        assertArrayEquals(expectedSix, duplicate)
        assertArrayEquals(expectedSix, overflow)

        val afterRelease = keyboard.key(0x05, down = false)!!
        assertArrayEquals(
            byteArrayOf(0x81.toByte(), 0, 0x04, 0x06, 0x07, 0x08, 0x09, 0x00),
            afterRelease,
        )

        val modUp = keyboard.key(HidDescriptors.KEY_LEFT_CTRL, down = false)!!
        assertArrayEquals(
            byteArrayOf(0x80.toByte(), 0, 0x04, 0x06, 0x07, 0x08, 0x09, 0x00),
            modUp,
        )

        val cleared = keyboard.releaseAll()
        assertArrayEquals(ByteArray(HidDescriptors.KEYBOARD_REPORT_SIZE), cleared)
        assertFalse(keyboard.hasActiveInput())
    }

    @Test
    fun keyboardIgnoresInvalidUsageCodesCleanly() {
        val keyboard = KeyboardReportState()
        assertNull(keyboard.key(0x00, down = true))
        assertNull(keyboard.key(0x03, down = true))
        assertNull(keyboard.key(0xE8, down = true))
        assertNull(keyboard.key(-1, down = false))
        assertFalse(keyboard.hasActiveInput())
    }
}
