package com.thedonmoose.farra.uhid

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UhidProtocolTest {

    @Test
    fun encodeCreate2EncodesLittleEndianLayoutAndDescriptor() {
        val descriptor = byteArrayOf(0x05, 0x01, 0x09, 0x02, 0xC0.toByte())
        val config = UhidDeviceConfig(
            name = "Farra Test Mouse",
            phys = "farra/test/mouse",
            uniq = "uniq-123",
            bus = UhidProtocol.BUS_VIRTUAL,
            vendor = 0x18D1,
            product = 0x4E11,
            version = 0x01020304,
            country = 33,
        )

        val packet = UhidProtocol.encodeCreate2(config, descriptor)
        assertEquals(UhidProtocol.CREATE2_HEADER_SIZE + descriptor.size, packet.size)

        val buf = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(UhidProtocol.UHID_CREATE2, buf.getInt(0))
        assertEquals("Farra Test Mouse", readCString(packet, offset = 4, maxLen = 128))
        assertEquals("farra/test/mouse", readCString(packet, offset = 132, maxLen = 64))
        assertEquals("uniq-123", readCString(packet, offset = 196, maxLen = 64))
        assertEquals(descriptor.size, buf.getShort(260).toInt() and 0xFFFF)
        assertEquals(UhidProtocol.BUS_VIRTUAL, buf.getShort(262).toInt() and 0xFFFF)
        assertEquals(0x18D1, buf.getInt(264))
        assertEquals(0x4E11, buf.getInt(268))
        assertEquals(0x01020304, buf.getInt(272))
        assertEquals(33, buf.getInt(276))
        assertArrayEquals(descriptor, packet.copyOfRange(280, packet.size))
    }

    @Test
    fun encodeCreate2TruncatesLongStringsWithValidUtf8AndNullTerminator() {
        val longAscii = "a".repeat(200)
        val utf8Boundary = "x".repeat(61) + "😀"
        val config = UhidDeviceConfig(
            name = longAscii,
            phys = utf8Boundary,
            uniq = "u".repeat(80),
            vendor = 1,
            product = 2,
        )

        val packet = UhidProtocol.encodeCreate2(config, byteArrayOf(0x05, 0x01))

        val nameBytes = packet.copyOfRange(4, 4 + 128)
        assertEquals(0.toByte(), nameBytes[127])
        assertEquals("a".repeat(127), readCString(packet, 4, 128))

        val physBytes = packet.copyOfRange(132, 132 + 64)
        assertEquals(0.toByte(), physBytes[63])
        assertEquals("x".repeat(61), readCString(packet, 132, 64))

        val uniqBytes = packet.copyOfRange(196, 196 + 64)
        assertEquals(0.toByte(), uniqBytes[63])
        assertEquals("u".repeat(63), readCString(packet, 196, 64))
    }

    @Test
    fun encodeInput2EncodesHeaderAndPayload() {
        val report = byteArrayOf(0x01, 0x7F, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0x02, 0xFE.toByte())
        val packet = UhidProtocol.encodeInput2(report)

        assertEquals(UhidProtocol.INPUT2_HEADER_SIZE + report.size, packet.size)
        val buf = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(UhidProtocol.UHID_INPUT2, buf.getInt(0))
        assertEquals(report.size, buf.getShort(4).toInt() and 0xFFFF)
        assertArrayEquals(report, packet.copyOfRange(6, packet.size))
    }

    @Test
    fun encodeDestroyEncodesTypeOnly() {
        val packet = UhidProtocol.encodeDestroy()
        assertEquals(4, packet.size)
        val buf = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(UhidProtocol.UHID_DESTROY, buf.getInt(0))
    }

    @Test
    fun rejectInvalidCreate2AndInput2Sizes() {
        val cfg = UhidProtocol.MOUSE_CONFIG
        assertThrows(IllegalArgumentException::class.java) {
            UhidProtocol.encodeCreate2(cfg, ByteArray(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhidProtocol.encodeCreate2(cfg, ByteArray(UhidProtocol.HID_MAX_DESCRIPTOR_SIZE + 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhidProtocol.encodeCreate2(cfg.copy(bus = 0x10000), byteArrayOf(0x01))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhidProtocol.encodeInput2(ByteArray(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UhidProtocol.encodeInput2(ByteArray(UhidProtocol.UHID_DATA_MAX + 1))
        }
    }

    private fun readCString(bytes: ByteArray, offset: Int, maxLen: Int): String {
        var len = 0
        while (len < maxLen && bytes[offset + len] != 0.toByte()) {
            len++
        }
        return String(bytes, offset, len, Charsets.UTF_8)
    }
}
