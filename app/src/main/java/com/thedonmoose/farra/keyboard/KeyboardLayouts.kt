package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors
import java.util.Locale

object KeyboardLayouts {
    private const val HYBRID_COLS = 20

    val THUMB_FIRST_HYBRID: KeyboardLayout = KeyboardLayout(
        id = "thumb_first_hybrid",
        name = "Thumb-First Hybrid",
        layers = mapOf(
            KeyboardLayer.PRIMARY to listOf(
                row(
                    hidKey("primary_1", "1", HidDescriptors.KEY_1, style = KeyStyle.NUMBER, shiftedLabel = "!"),
                    hidKey("primary_2", "2", HidDescriptors.KEY_2, style = KeyStyle.NUMBER, shiftedLabel = "@"),
                    hidKey("primary_3", "3", HidDescriptors.KEY_3, style = KeyStyle.NUMBER, shiftedLabel = "#"),
                    hidKey("primary_4", "4", HidDescriptors.KEY_4, style = KeyStyle.NUMBER, shiftedLabel = "$"),
                    hidKey("primary_5", "5", HidDescriptors.KEY_5, style = KeyStyle.NUMBER, shiftedLabel = "%"),
                    hidKey("primary_6", "6", HidDescriptors.KEY_6, style = KeyStyle.NUMBER, shiftedLabel = "^"),
                    hidKey("primary_7", "7", HidDescriptors.KEY_7, style = KeyStyle.NUMBER, shiftedLabel = "&"),
                    hidKey("primary_8", "8", HidDescriptors.KEY_8, style = KeyStyle.NUMBER, shiftedLabel = "*"),
                    hidKey("primary_9", "9", HidDescriptors.KEY_9, style = KeyStyle.NUMBER, shiftedLabel = "("),
                    hidKey("primary_0", "0", HidDescriptors.KEY_0, style = KeyStyle.NUMBER, shiftedLabel = ")"),
                ),
                row(
                    letter("q", HidDescriptors.KEY_Q),
                    letter("w", HidDescriptors.KEY_W),
                    letter("e", HidDescriptors.KEY_E),
                    letter("r", HidDescriptors.KEY_R),
                    letter("t", HidDescriptors.KEY_T),
                    letter("y", HidDescriptors.KEY_Y),
                    letter("u", HidDescriptors.KEY_U),
                    letter("i", HidDescriptors.KEY_I),
                    letter("o", HidDescriptors.KEY_O),
                    letter("p", HidDescriptors.KEY_P),
                ),
                row(
                    spacer("primary_spacer_left", 1),
                    letter("a", HidDescriptors.KEY_A),
                    letter("s", HidDescriptors.KEY_S),
                    letter("d", HidDescriptors.KEY_D),
                    letter("f", HidDescriptors.KEY_F),
                    letter("g", HidDescriptors.KEY_G),
                    letter("h", HidDescriptors.KEY_H),
                    letter("j", HidDescriptors.KEY_J),
                    letter("k", HidDescriptors.KEY_K),
                    letter("l", HidDescriptors.KEY_L),
                    spacer("primary_spacer_right", 1),
                ),
                row(
                    hidKey("primary_shift", "⇧", HidDescriptors.KEY_LEFT_SHIFT, colSpan = 3, style = KeyStyle.MODIFIER),
                    letter("z", HidDescriptors.KEY_Z),
                    letter("x", HidDescriptors.KEY_X),
                    letter("c", HidDescriptors.KEY_C),
                    letter("v", HidDescriptors.KEY_V),
                    letter("b", HidDescriptors.KEY_B),
                    letter("n", HidDescriptors.KEY_N),
                    letter("m", HidDescriptors.KEY_M),
                    hidKey("primary_backspace", "⌫", HidDescriptors.KEY_BACKSPACE, colSpan = 3, style = KeyStyle.MODIFIER),
                ),
                row(
                    KeySpec(
                        id = "primary_symbols",
                        label = "!#1",
                        colSpan = 3,
                        style = KeyStyle.PILL,
                        behavior = KeyBehavior.SwitchLayer(KeyboardLayer.SYMBOLS),
                    ),
                    hidKey("primary_ctrl", "Ctrl", HidDescriptors.KEY_LEFT_CTRL, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("primary_comma", ",", HidDescriptors.KEY_COMMA, colSpan = 2, shiftedLabel = "<"),
                    hidKey("primary_space", "space", HidDescriptors.KEY_SPACE, colSpan = 8, style = KeyStyle.SPACE),
                    hidKey("primary_dot", ".", HidDescriptors.KEY_DOT, colSpan = 2, shiftedLabel = ">"),
                    hidKey("primary_enter", "↵", HidDescriptors.KEY_ENTER, colSpan = 3, style = KeyStyle.ENTER),
                ),
            ),
            KeyboardLayer.SYMBOLS to listOf(
                row(
                    hidKey("sym_esc", "Esc", HidDescriptors.KEY_ESC, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_at", "@", HidDescriptors.KEY_2, requiresShift = true),
                    hidKey("sym_hash", "#", HidDescriptors.KEY_3, requiresShift = true),
                    hidKey("sym_dollar", "$", HidDescriptors.KEY_4, requiresShift = true),
                    hidKey("sym_percent", "%", HidDescriptors.KEY_5, requiresShift = true),
                    hidKey("sym_caret", "^", HidDescriptors.KEY_6, requiresShift = true),
                    hidKey("sym_amp", "&", HidDescriptors.KEY_7, requiresShift = true),
                    hidKey("sym_star", "*", HidDescriptors.KEY_8, requiresShift = true),
                    hidKey("sym_lparen", "(", HidDescriptors.KEY_9, requiresShift = true),
                    hidKey("sym_rparen", ")", HidDescriptors.KEY_0, requiresShift = true),
                ),
                row(
                    hidKey("sym_tab", "Tab", HidDescriptors.KEY_TAB, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_bang", "!", HidDescriptors.KEY_1, requiresShift = true),
                    hidKey("sym_minus", "-", HidDescriptors.KEY_MINUS, shiftedLabel = "_"),
                    hidKey("sym_underscore", "_", HidDescriptors.KEY_MINUS, requiresShift = true),
                    hidKey("sym_equal", "=", HidDescriptors.KEY_EQUAL, shiftedLabel = "+"),
                    hidKey("sym_plus", "+", HidDescriptors.KEY_EQUAL, requiresShift = true),
                    hidKey("sym_lbracket", "[", HidDescriptors.KEY_LEFT_BRACKET, shiftedLabel = "{"),
                    hidKey("sym_rbracket", "]", HidDescriptors.KEY_RIGHT_BRACKET, shiftedLabel = "}"),
                    hidKey("sym_slash", "/", HidDescriptors.KEY_SLASH, shiftedLabel = "?"),
                    hidKey("sym_backslash", "\\", HidDescriptors.KEY_BACKSLASH, shiftedLabel = "|"),
                ),
                row(
                    hidKey("sym_gt", ">", HidDescriptors.KEY_DOT, requiresShift = true),
                    hidKey("sym_grave", "`", HidDescriptors.KEY_GRAVE, shiftedLabel = "~"),
                    hidKey("sym_tilde", "~", HidDescriptors.KEY_GRAVE, requiresShift = true),
                    hidKey("sym_lbrace", "{", HidDescriptors.KEY_LEFT_BRACKET, requiresShift = true),
                    hidKey("sym_rbrace", "}", HidDescriptors.KEY_RIGHT_BRACKET, requiresShift = true),
                    hidKey("sym_pipe", "|", HidDescriptors.KEY_BACKSLASH, requiresShift = true),
                    hidKey("sym_colon", ":", HidDescriptors.KEY_SEMICOLON, requiresShift = true),
                    hidKey("sym_dquote", "\"", HidDescriptors.KEY_APOSTROPHE, requiresShift = true),
                    hidKey("sym_semicolon", ";", HidDescriptors.KEY_SEMICOLON, shiftedLabel = ":"),
                    hidKey("sym_squote", "'", HidDescriptors.KEY_APOSTROPHE, shiftedLabel = "\""),
                ),
                row(
                    hidKey("sym_shift", "⇧", HidDescriptors.KEY_LEFT_SHIFT, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("sym_ctrl", "Ctrl", HidDescriptors.KEY_LEFT_CTRL, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_del", "Del", HidDescriptors.KEY_DELETE, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_home", "Home", HidDescriptors.KEY_HOME, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_end", "End", HidDescriptors.KEY_END, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_alt", "Alt", HidDescriptors.KEY_LEFT_ALT, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_up", "↑", HidDescriptors.KEY_UP, colSpan = 2, style = KeyStyle.NAV),
                    hidKey("sym_question", "?", HidDescriptors.KEY_SLASH, requiresShift = true),
                    hidKey("sym_backspace", "⌫", HidDescriptors.KEY_BACKSPACE, colSpan = 3, style = KeyStyle.MODIFIER),
                ),
                row(
                    KeySpec(
                        id = "sym_abc",
                        label = "ABC",
                        colSpan = 3,
                        style = KeyStyle.PILL,
                        behavior = KeyBehavior.SwitchLayer(KeyboardLayer.PRIMARY),
                    ),
                    hidKey("sym_gui", "⌘", HidDescriptors.KEY_LEFT_GUI, colSpan = 2, style = KeyStyle.MODIFIER),
                    hidKey("sym_space", "space", HidDescriptors.KEY_SPACE, colSpan = 6, style = KeyStyle.SPACE),
                    hidKey("sym_left", "←", HidDescriptors.KEY_LEFT, colSpan = 2, style = KeyStyle.NAV),
                    hidKey("sym_down", "↓", HidDescriptors.KEY_DOWN, colSpan = 2, style = KeyStyle.NAV),
                    hidKey("sym_right", "→", HidDescriptors.KEY_RIGHT, colSpan = 2, style = KeyStyle.NAV),
                    hidKey("sym_enter", "↵", HidDescriptors.KEY_ENTER, colSpan = 3, style = KeyStyle.ENTER),
                ),
            ),
        ),
    )

    private fun row(vararg keys: KeySpec): KeyRow = KeyRow(totalCols = HYBRID_COLS, keys = keys.toList())

    private fun letter(char: String, usageCode: Int): KeySpec =
        hidKey("primary_$char", char, usageCode, shiftedLabel = char.uppercase(Locale.ROOT))

    private fun hidKey(
        id: String,
        label: String,
        usageCode: Int,
        colSpan: Int = 2,
        style: KeyStyle = KeyStyle.STANDARD,
        requiresShift: Boolean = false,
        shiftedLabel: String? = null,
    ): KeySpec = KeySpec(
        id = id,
        label = label,
        colSpan = colSpan,
        style = style,
        behavior = KeyBehavior.HidKey(usageCode = usageCode, requiresShift = requiresShift),
        shiftedLabel = shiftedLabel,
    )

    private fun spacer(id: String, colSpan: Int): KeySpec = KeySpec(
        id = id,
        label = "",
        colSpan = colSpan,
        style = KeyStyle.SPACER,
        behavior = KeyBehavior.Spacer,
    )
}
