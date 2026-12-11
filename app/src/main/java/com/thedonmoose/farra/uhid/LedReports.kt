package com.thedonmoose.farra.uhid

import java.nio.ByteBuffer
import java.nio.ByteOrder

typealias CapsLockListener = (Boolean) -> Unit

internal object LedReports {
    const val EV_LED = 0x11
    const val LED_CAPSL = 0x01
    const val HID_LED_CAPS_LOCK_MASK = 0x02

    private const val UHID_OUTPUT_REPORT_TYPE = 1
    private const val OUTPUT_DATA_OFFSET = 4
    private const val OUTPUT_SIZE_OFFSET = OUTPUT_DATA_OFFSET + UhidProtocol.UHID_DATA_MAX
    private const val OUTPUT_RTYPE_OFFSET = OUTPUT_SIZE_OFFSET + 2

    fun capsLockFromEvdev(events: IntArray, count: Int): Boolean? {
        var result: Boolean? = null
        for (i in 0 until count) {
            val base = i * 3
            if (base + 2 >= events.size) break
            if (events[base] == EV_LED && events[base + 1] == LED_CAPSL) {
                result = events[base + 2] != 0
            }
        }
        return result
    }

    fun capsLockFromHidLedByte(ledByte: Int): Boolean = (ledByte and HID_LED_CAPS_LOCK_MASK) != 0

    fun capsLockFromUhidOutput(event: ByteArray, length: Int): Boolean? {
        if (length < OUTPUT_RTYPE_OFFSET + 1) return null
        val buffer = ByteBuffer.wrap(event, 0, length).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.getInt(0) != UhidProtocol.UHID_OUTPUT) return null
        if ((event[OUTPUT_RTYPE_OFFSET].toInt() and 0xFF) != UHID_OUTPUT_REPORT_TYPE) return null
        val size = buffer.getShort(OUTPUT_SIZE_OFFSET).toInt() and 0xFFFF
        if (size < 1) return null
        return capsLockFromHidLedByte(event[OUTPUT_DATA_OFFSET].toInt() and 0xFF)
    }
}
