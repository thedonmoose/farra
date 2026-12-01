package com.thedonmoose.farra.uhid

data class HidKeyStroke(
    val usageCode: Int,
    val shift: Boolean = false,
)

object AsciiHidMapper {
    private val shiftedDigits = mapOf(
        '!' to 0x1E,
        '@' to 0x1F,
        '#' to 0x20,
        '$' to 0x21,
        '%' to 0x22,
        '^' to 0x23,
        '&' to 0x24,
        '*' to 0x25,
        '(' to 0x26,
        ')' to 0x27,
    )

    private val punctuation = mapOf(
        '-' to HidKeyStroke(0x2D),
        '_' to HidKeyStroke(0x2D, shift = true),
        '=' to HidKeyStroke(0x2E),
        '+' to HidKeyStroke(0x2E, shift = true),
        '[' to HidKeyStroke(0x2F),
        '{' to HidKeyStroke(0x2F, shift = true),
        ']' to HidKeyStroke(0x30),
        '}' to HidKeyStroke(0x30, shift = true),
        '\\' to HidKeyStroke(0x31),
        '|' to HidKeyStroke(0x31, shift = true),
        ';' to HidKeyStroke(0x33),
        ':' to HidKeyStroke(0x33, shift = true),
        '\'' to HidKeyStroke(0x34),
        '"' to HidKeyStroke(0x34, shift = true),
        '`' to HidKeyStroke(0x35),
        '~' to HidKeyStroke(0x35, shift = true),
        ',' to HidKeyStroke(0x36),
        '<' to HidKeyStroke(0x36, shift = true),
        '.' to HidKeyStroke(0x37),
        '>' to HidKeyStroke(0x37, shift = true),
        '/' to HidKeyStroke(0x38),
        '?' to HidKeyStroke(0x38, shift = true),
    )

    fun mapChar(ch: Char): HidKeyStroke? = when (ch) {
        in 'a'..'z' -> HidKeyStroke(HidDescriptors.KEY_A + (ch - 'a'))
        in 'A'..'Z' -> HidKeyStroke(HidDescriptors.KEY_A + (ch - 'A'), shift = true)
        in '1'..'9' -> HidKeyStroke(0x1E + (ch - '1'))
        '0' -> HidKeyStroke(0x27)
        ' ' -> HidKeyStroke(HidDescriptors.KEY_SPACE)
        '\n' -> HidKeyStroke(HidDescriptors.KEY_ENTER)
        '\t' -> HidKeyStroke(HidDescriptors.KEY_TAB)
        '\b' -> HidKeyStroke(HidDescriptors.KEY_BACKSPACE)
        else -> shiftedDigits[ch]?.let { HidKeyStroke(it, shift = true) } ?: punctuation[ch]
    }

    fun mapText(text: String): List<HidKeyStroke> = text.mapNotNull(::mapChar)
}
