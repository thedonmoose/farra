package com.thedonmoose.farra.uhid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class LedReportsTest {

    @Test
    fun hidLedByteCapsBitIsBitOne() {
        assertTrue(LedReports.capsLockFromHidLedByte(0x02))
        assertTrue(LedReports.capsLockFromHidLedByte(0x03))
        assertFalse(LedReports.capsLockFromHidLedByte(0x01))
        assertFalse(LedReports.capsLockFromHidLedByte(0x04))
        assertFalse(LedReports.capsLockFromHidLedByte(0x00))
    }

    @Test
    fun evdevDecodesLastCapsEventAndIgnoresOthers() {
        val events = intArrayOf(
            LedReports.EV_LED, LedReports.LED_CAPSL, 1,
            0x00, 0, 0,
            LedReports.EV_LED, 0, 1,
        )
        assertEquals(true, LedReports.capsLockFromEvdev(events, 3))
        assertNull(LedReports.capsLockFromEvdev(events, 0))
        assertNull(LedReports.capsLockFromEvdev(intArrayOf(LedReports.EV_LED, 0, 1), 1))
    }

    @Test
    fun evdevLastCapsEventWins() {
        val events = intArrayOf(
            LedReports.EV_LED, LedReports.LED_CAPSL, 1,
            LedReports.EV_LED, LedReports.LED_CAPSL, 0,
        )
        assertEquals(false, LedReports.capsLockFromEvdev(events, 2))
    }

    @Test
    fun evdevCountBeyondArrayIsClamped() {
        val events = intArrayOf(LedReports.EV_LED, LedReports.LED_CAPSL, 1)
        assertEquals(true, LedReports.capsLockFromEvdev(events, 5))
    }

    @Test
    fun uhidOutputReportDecodesCapsBit() {
        assertEquals(true, LedReports.capsLockFromUhidOutput(outputEvent(0x02), UhidProtocol.UHID_EVENT_SIZE))
        assertEquals(false, LedReports.capsLockFromUhidOutput(outputEvent(0x01), UhidProtocol.UHID_EVENT_SIZE))
    }

    @Test
    fun uhidNonOutputOrMalformedEventsAreIgnored() {
        assertNull(LedReports.capsLockFromUhidOutput(outputEvent(0x02, type = UhidProtocol.UHID_OPEN), UhidProtocol.UHID_EVENT_SIZE))
        assertNull(LedReports.capsLockFromUhidOutput(outputEvent(0x02, rtype = 0), UhidProtocol.UHID_EVENT_SIZE))
        assertNull(LedReports.capsLockFromUhidOutput(outputEvent(0x02, size = 0), UhidProtocol.UHID_EVENT_SIZE))
        assertNull(LedReports.capsLockFromUhidOutput(outputEvent(0x02), 8))
    }

    private fun outputEvent(
        led: Int,
        type: Int = UhidProtocol.UHID_OUTPUT,
        rtype: Int = 1,
        size: Int = 1,
    ): ByteArray {
        val bytes = ByteArray(UhidProtocol.UHID_EVENT_SIZE)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(0, type)
        bytes[4] = led.toByte()
        buffer.putShort(4 + UhidProtocol.UHID_DATA_MAX, size.toShort())
        bytes[4 + UhidProtocol.UHID_DATA_MAX + 2] = rtype.toByte()
        return bytes
    }
}
