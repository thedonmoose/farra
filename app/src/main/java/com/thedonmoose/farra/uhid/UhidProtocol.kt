package com.thedonmoose.farra.uhid

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal data class UhidDeviceConfig(
    val name: String,
    val phys: String,
    val uniq: String,
    val bus: Int = UhidProtocol.BUS_VIRTUAL,
    val vendor: Int,
    val product: Int,
    val version: Int = 1,
    val country: Int = 0,
)

internal object UhidProtocol {
    const val UHID_DESTROY = 1
    const val UHID_START = 2
    const val UHID_STOP = 3
    const val UHID_OPEN = 4
    const val UHID_CLOSE = 5
    const val UHID_OUTPUT = 6
    const val UHID_CREATE2 = 11
    const val UHID_INPUT2 = 12

    const val BUS_VIRTUAL = 0x06
    const val HID_MAX_DESCRIPTOR_SIZE = 4096
    const val UHID_DATA_MAX = 4096

    const val NAME_MAX_BYTES = 128
    const val PHYS_MAX_BYTES = 64
    const val UNIQ_MAX_BYTES = 64

    const val CREATE2_HEADER_SIZE = 280
    const val INPUT2_HEADER_SIZE = 6
    const val DESTROY_EVENT_SIZE = 4
    // sizeof(struct uhid_event) in /usr/include/linux/uhid.h (4 + 4372).
    const val UHID_EVENT_SIZE = 4376

    const val VENDOR_ID = 0x18D1
    const val MOUSE_PRODUCT_ID = 0x4E11
    const val KEYBOARD_PRODUCT_ID = 0x4E12

    val MOUSE_CONFIG = UhidDeviceConfig(
        name = "Farra Virtual Mouse",
        phys = "farra/uhid/mouse",
        uniq = "farra-virtual-mouse-0",
        vendor = VENDOR_ID,
        product = MOUSE_PRODUCT_ID,
    )

    val KEYBOARD_CONFIG = UhidDeviceConfig(
        name = "Farra Virtual Keyboard",
        phys = "farra/uhid/keyboard",
        uniq = "farra-virtual-keyboard-0",
        vendor = VENDOR_ID,
        product = KEYBOARD_PRODUCT_ID,
    )

    // Linux UHID zero-extends short writes to sizeof(struct uhid_event).
    fun encodeCreate2(config: UhidDeviceConfig, reportDescriptor: ByteArray): ByteArray {
        require(reportDescriptor.size in 1..HID_MAX_DESCRIPTOR_SIZE) {
            "Report descriptor size must be in 1..$HID_MAX_DESCRIPTOR_SIZE, got ${reportDescriptor.size}"
        }
        require(config.bus in 0..0xFFFF) {
            "Bus ID must fit in uint16, got ${config.bus}"
        }

        val buffer = ByteBuffer.allocate(CREATE2_HEADER_SIZE + reportDescriptor.size)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(UHID_CREATE2)
        putFixedCString(buffer, config.name, NAME_MAX_BYTES)
        putFixedCString(buffer, config.phys, PHYS_MAX_BYTES)
        putFixedCString(buffer, config.uniq, UNIQ_MAX_BYTES)
        buffer.putShort(reportDescriptor.size.toShort())
        buffer.putShort(config.bus.toShort())
        buffer.putInt(config.vendor)
        buffer.putInt(config.product)
        buffer.putInt(config.version)
        buffer.putInt(config.country)
        buffer.put(reportDescriptor)
        return buffer.array()
    }

    fun encodeInput2(report: ByteArray): ByteArray {
        require(report.size in 1..UHID_DATA_MAX) {
            "HID input report size must be in 1..$UHID_DATA_MAX, got ${report.size}"
        }

        val buffer = ByteBuffer.allocate(INPUT2_HEADER_SIZE + report.size)
            .order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(UHID_INPUT2)
        buffer.putShort(report.size.toShort())
        buffer.put(report)
        return buffer.array()
    }

    fun encodeDestroy(): ByteArray =
        ByteBuffer.allocate(DESTROY_EVENT_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(UHID_DESTROY)
            .array()

    private fun putFixedCString(buffer: ByteBuffer, value: String, fieldSize: Int) {
        val startPos = buffer.position()
        val bytes = value.toByteArray(Charsets.UTF_8)
        var copyLen = minOf(bytes.size, fieldSize - 1)
        if (bytes.size > copyLen) {
            while (copyLen > 0 && (bytes[copyLen].toInt() and 0xC0) == 0x80) {
                copyLen--
            }
        }
        buffer.put(bytes, 0, copyLen)
        buffer.position(startPos + fieldSize)
    }
}
