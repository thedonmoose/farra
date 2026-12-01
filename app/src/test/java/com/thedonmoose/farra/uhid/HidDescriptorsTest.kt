package com.thedonmoose.farra.uhid

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HidDescriptorsTest {

    @Test
    fun mouseDescriptorIsValidAndMatches7ByteReport() {
        val desc = HidDescriptors.MOUSE_REPORT_DESCRIPTOR
        assertTrue(desc.size in 1..UhidProtocol.HID_MAX_DESCRIPTOR_SIZE)

        val parsed = parseDescriptor(desc)
        assertEquals(0, parsed.collectionDepth)
        assertEquals(HidDescriptors.MOUSE_REPORT_SIZE * 8, parsed.inputBits)
        assertEquals(0, parsed.outputBits)
        assertTrue(parsed.usages.contains(0x02))
        assertTrue(parsed.usages.contains(0x30))
        assertTrue(parsed.usages.contains(0x31))
        assertTrue(parsed.usages.contains(0x38))
        assertTrue(parsed.usages.contains(0x0238))
    }

    @Test
    fun keyboardDescriptorIsValidMatches8ByteReportAndEncodesUnsignedLogicalMax() {
        val desc = HidDescriptors.KEYBOARD_REPORT_DESCRIPTOR
        assertTrue(desc.size in 1..UhidProtocol.HID_MAX_DESCRIPTOR_SIZE)

        val parsed = parseDescriptor(desc)
        assertEquals(0, parsed.collectionDepth)
        assertEquals(HidDescriptors.KEYBOARD_REPORT_SIZE * 8, parsed.inputBits)
        assertEquals(8, parsed.outputBits)
        assertTrue(parsed.usages.contains(0x06))
        assertTrue(parsed.logicalMaxima.contains(0xE7))
    }

    private data class ParsedDescriptor(
        val collectionDepth: Int,
        val inputBits: Int,
        val outputBits: Int,
        val usages: List<Int>,
        val logicalMaxima: List<Int>,
    )

    private fun parseDescriptor(bytes: ByteArray): ParsedDescriptor {
        var i = 0
        var depth = 0
        var reportSize = 0
        var reportCount = 0
        var inputBits = 0
        var outputBits = 0
        val usages = mutableListOf<Int>()
        val logicalMaxima = mutableListOf<Int>()

        while (i < bytes.size) {
            val prefix = bytes[i++].toInt() and 0xFF
            val sizeCode = prefix and 0x03
            val dataLen = if (sizeCode == 3) 4 else sizeCode
            val type = (prefix shr 2) and 0x03
            val tag = (prefix shr 4) and 0x0F

            var unsignedVal = 0
            for (b in 0 until dataLen) {
                unsignedVal = unsignedVal or ((bytes[i++].toInt() and 0xFF) shl (8 * b))
            }
            val signedVal = when (dataLen) {
                1 -> unsignedVal.toByte().toInt()
                2 -> unsignedVal.toShort().toInt()
                else -> unsignedVal
            }

            when (type) {
                0 -> when (tag) {
                    0x08 -> inputBits += reportSize * reportCount
                    0x09 -> outputBits += reportSize * reportCount
                    0x0A -> depth++
                    0x0C -> depth--
                }
                1 -> when (tag) {
                    0x02 -> logicalMaxima += signedVal
                    0x07 -> reportSize = unsignedVal
                    0x09 -> reportCount = unsignedVal
                }
                2 -> when (tag) {
                    0x00 -> usages += unsignedVal
                }
            }
        }

        return ParsedDescriptor(
            collectionDepth = depth,
            inputBits = inputBits,
            outputBits = outputBits,
            usages = usages,
            logicalMaxima = logicalMaxima,
        )
    }
}
