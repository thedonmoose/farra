package com.thedonmoose.farra.uhid

data class HidKeyStroke(
    val usageCode: Int,
    val shift: Boolean = false,
)

object AsciiHidMapper {
    private val shiftedDigits = mapOf(
        '!' to HidDescriptors.KEY_1,
        '@' to HidDescriptors.KEY_2,
        '#' to HidDescriptors.KEY_3,
        '$' to HidDescriptors.KEY_4,
        '%' to HidDescriptors.KEY_5,
        '^' to HidDescriptors.KEY_6,
        '&' to HidDescriptors.KEY_7,
        '*' to HidDescriptors.KEY_8,
        '(' to HidDescriptors.KEY_9,
        ')' to HidDescriptors.KEY_0,
    )

    private val punctuation = mapOf(
        '-' to HidKeyStroke(HidDescriptors.KEY_MINUS),
        '_' to HidKeyStroke(HidDescriptors.KEY_MINUS, shift = true),
        '=' to HidKeyStroke(HidDescriptors.KEY_EQUAL),
        '+' to HidKeyStroke(HidDescriptors.KEY_EQUAL, shift = true),
        '[' to HidKeyStroke(HidDescriptors.KEY_LEFT_BRACKET),
        '{' to HidKeyStroke(HidDescriptors.KEY_LEFT_BRACKET, shift = true),
        ']' to HidKeyStroke(HidDescriptors.KEY_RIGHT_BRACKET),
        '}' to HidKeyStroke(HidDescriptors.KEY_RIGHT_BRACKET, shift = true),
        '\\' to HidKeyStroke(HidDescriptors.KEY_BACKSLASH),
        '|' to HidKeyStroke(HidDescriptors.KEY_BACKSLASH, shift = true),
        ';' to HidKeyStroke(HidDescriptors.KEY_SEMICOLON),
        ':' to HidKeyStroke(HidDescriptors.KEY_SEMICOLON, shift = true),
        '\'' to HidKeyStroke(HidDescriptors.KEY_APOSTROPHE),
        '"' to HidKeyStroke(HidDescriptors.KEY_APOSTROPHE, shift = true),
        '`' to HidKeyStroke(HidDescriptors.KEY_GRAVE),
        '~' to HidKeyStroke(HidDescriptors.KEY_GRAVE, shift = true),
        ',' to HidKeyStroke(HidDescriptors.KEY_COMMA),
        '<' to HidKeyStroke(HidDescriptors.KEY_COMMA, shift = true),
        '.' to HidKeyStroke(HidDescriptors.KEY_DOT),
        '>' to HidKeyStroke(HidDescriptors.KEY_DOT, shift = true),
        '/' to HidKeyStroke(HidDescriptors.KEY_SLASH),
        '?' to HidKeyStroke(HidDescriptors.KEY_SLASH, shift = true),
    )

    fun mapChar(ch: Char): HidKeyStroke? = when (ch) {
        in 'a'..'z' -> HidKeyStroke(HidDescriptors.KEY_A + (ch - 'a'))
        in 'A'..'Z' -> HidKeyStroke(HidDescriptors.KEY_A + (ch - 'A'), shift = true)
        in '1'..'9' -> HidKeyStroke(HidDescriptors.KEY_1 + (ch - '1'))
        '0' -> HidKeyStroke(HidDescriptors.KEY_0)
        ' ' -> HidKeyStroke(HidDescriptors.KEY_SPACE)
        '\n' -> HidKeyStroke(HidDescriptors.KEY_ENTER)
        '\t' -> HidKeyStroke(HidDescriptors.KEY_TAB)
        '\b' -> HidKeyStroke(HidDescriptors.KEY_BACKSPACE)
        else -> shiftedDigits[ch]?.let { HidKeyStroke(it, shift = true) } ?: punctuation[ch]
    }

    fun mapText(text: String): List<HidKeyStroke> = text.mapNotNull(::mapChar)
}
