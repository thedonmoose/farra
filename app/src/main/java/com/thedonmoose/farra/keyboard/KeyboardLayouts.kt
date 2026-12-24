package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.SplitThumbPadPosition
import com.thedonmoose.farra.uhid.HidDescriptors
import java.util.Locale

object KeyboardLayouts {
    private const val HYBRID_COLS = 20
    private const val WIDE_COLS = 26
    private const val SPLIT_F_ROW_COLS = 30
    private const val SPLIT_GAP_COLS = 6
    private const val SPINE_F_KEY_COLS = 10
    private const val SPINE_F_ROW_GAP_COLS = 36
    private const val SPINE_F_ROW_COLS = 156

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

    val MECHANICAL_65: KeyboardLayout = KeyboardLayout(
        id = "mechanical_65",
        name = "65% Mechanical Deck",
        layers = mapOf(
            KeyboardLayer.PRIMARY to listOf(
                row(
                    WIDE_COLS,
                    hidKey("m65_primary_esc", "Esc", HidDescriptors.KEY_ESC, style = KeyStyle.MODIFIER),
                    hidKey("m65_primary_1", "1", HidDescriptors.KEY_1, style = KeyStyle.NUMBER, shiftedLabel = "!"),
                    hidKey("m65_primary_2", "2", HidDescriptors.KEY_2, style = KeyStyle.NUMBER, shiftedLabel = "@"),
                    hidKey("m65_primary_3", "3", HidDescriptors.KEY_3, style = KeyStyle.NUMBER, shiftedLabel = "#"),
                    hidKey("m65_primary_4", "4", HidDescriptors.KEY_4, style = KeyStyle.NUMBER, shiftedLabel = "$"),
                    hidKey("m65_primary_5", "5", HidDescriptors.KEY_5, style = KeyStyle.NUMBER, shiftedLabel = "%"),
                    hidKey("m65_primary_6", "6", HidDescriptors.KEY_6, style = KeyStyle.NUMBER, shiftedLabel = "^"),
                    hidKey("m65_primary_7", "7", HidDescriptors.KEY_7, style = KeyStyle.NUMBER, shiftedLabel = "&"),
                    hidKey("m65_primary_8", "8", HidDescriptors.KEY_8, style = KeyStyle.NUMBER, shiftedLabel = "*"),
                    hidKey("m65_primary_9", "9", HidDescriptors.KEY_9, style = KeyStyle.NUMBER, shiftedLabel = "("),
                    hidKey("m65_primary_0", "0", HidDescriptors.KEY_0, style = KeyStyle.NUMBER, shiftedLabel = ")"),
                    hidKey("m65_primary_minus", "-", HidDescriptors.KEY_MINUS, style = KeyStyle.NUMBER, shiftedLabel = "_"),
                    hidKey("m65_primary_backspace", "⌫", HidDescriptors.KEY_BACKSPACE, style = KeyStyle.MODIFIER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("m65_primary_tab", "Tab", HidDescriptors.KEY_TAB, colSpan = 3, style = KeyStyle.MODIFIER),
                    letter("q", HidDescriptors.KEY_Q, idPrefix = "m65_primary"),
                    letter("w", HidDescriptors.KEY_W, idPrefix = "m65_primary"),
                    letter("e", HidDescriptors.KEY_E, idPrefix = "m65_primary"),
                    letter("r", HidDescriptors.KEY_R, idPrefix = "m65_primary"),
                    letter("t", HidDescriptors.KEY_T, idPrefix = "m65_primary"),
                    letter("y", HidDescriptors.KEY_Y, idPrefix = "m65_primary"),
                    letter("u", HidDescriptors.KEY_U, idPrefix = "m65_primary"),
                    letter("i", HidDescriptors.KEY_I, idPrefix = "m65_primary"),
                    letter("o", HidDescriptors.KEY_O, idPrefix = "m65_primary"),
                    letter("p", HidDescriptors.KEY_P, idPrefix = "m65_primary"),
                    hidKey("m65_primary_equal", "=", HidDescriptors.KEY_EQUAL, colSpan = 3, style = KeyStyle.NUMBER, shiftedLabel = "+"),
                ),
                row(
                    WIDE_COLS,
                    hidKey("m65_primary_ctrl", "Ctrl", HidDescriptors.KEY_LEFT_CTRL, colSpan = 3, style = KeyStyle.MODIFIER),
                    letter("a", HidDescriptors.KEY_A, idPrefix = "m65_primary"),
                    letter("s", HidDescriptors.KEY_S, idPrefix = "m65_primary"),
                    letter("d", HidDescriptors.KEY_D, idPrefix = "m65_primary"),
                    letter("f", HidDescriptors.KEY_F, idPrefix = "m65_primary"),
                    letter("g", HidDescriptors.KEY_G, idPrefix = "m65_primary"),
                    letter("h", HidDescriptors.KEY_H, idPrefix = "m65_primary"),
                    letter("j", HidDescriptors.KEY_J, idPrefix = "m65_primary"),
                    letter("k", HidDescriptors.KEY_K, idPrefix = "m65_primary"),
                    letter("l", HidDescriptors.KEY_L, idPrefix = "m65_primary"),
                    hidKey("m65_primary_semicolon", ";", HidDescriptors.KEY_SEMICOLON, shiftedLabel = ":"),
                    hidKey("m65_primary_enter", "↵", HidDescriptors.KEY_ENTER, colSpan = 3, style = KeyStyle.ENTER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("m65_primary_shift", "⇧", HidDescriptors.KEY_LEFT_SHIFT, colSpan = 4, style = KeyStyle.MODIFIER),
                    letter("z", HidDescriptors.KEY_Z, idPrefix = "m65_primary"),
                    letter("x", HidDescriptors.KEY_X, idPrefix = "m65_primary"),
                    letter("c", HidDescriptors.KEY_C, idPrefix = "m65_primary"),
                    letter("v", HidDescriptors.KEY_V, idPrefix = "m65_primary"),
                    letter("b", HidDescriptors.KEY_B, idPrefix = "m65_primary"),
                    letter("n", HidDescriptors.KEY_N, idPrefix = "m65_primary"),
                    letter("m", HidDescriptors.KEY_M, idPrefix = "m65_primary"),
                    hidKey("m65_primary_comma", ",", HidDescriptors.KEY_COMMA, shiftedLabel = "<"),
                    hidKey("m65_primary_dot", ".", HidDescriptors.KEY_DOT, shiftedLabel = ">"),
                    hidKey("m65_primary_up", "↑", HidDescriptors.KEY_UP, style = KeyStyle.NAV),
                    hidKey("m65_primary_slash", "/", HidDescriptors.KEY_SLASH, shiftedLabel = "?"),
                ),
                row(
                    WIDE_COLS,
                    KeySpec(
                        id = "m65_primary_symbols",
                        label = "Sym",
                        colSpan = 3,
                        style = KeyStyle.PILL,
                        behavior = KeyBehavior.SwitchLayer(KeyboardLayer.SYMBOLS),
                    ),
                    hidKey("m65_primary_alt", "Alt", HidDescriptors.KEY_LEFT_ALT, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_primary_gui", "⌘", HidDescriptors.KEY_LEFT_GUI, style = KeyStyle.MODIFIER),
                    hidKey("m65_primary_space", "space", HidDescriptors.KEY_SPACE, colSpan = 12, style = KeyStyle.SPACE),
                    hidKey("m65_primary_left", "←", HidDescriptors.KEY_LEFT, style = KeyStyle.NAV),
                    hidKey("m65_primary_down", "↓", HidDescriptors.KEY_DOWN, style = KeyStyle.NAV),
                    hidKey("m65_primary_right", "→", HidDescriptors.KEY_RIGHT, style = KeyStyle.NAV),
                ),
            ),
            KeyboardLayer.SYMBOLS to listOf(
                row(
                    WIDE_COLS,
                    hidKey("m65_sym_f1", "F1", HidDescriptors.KEY_F1, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f2", "F2", HidDescriptors.KEY_F2, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f3", "F3", HidDescriptors.KEY_F3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f4", "F4", HidDescriptors.KEY_F4, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f5", "F5", HidDescriptors.KEY_F5, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f6", "F6", HidDescriptors.KEY_F6, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f7", "F7", HidDescriptors.KEY_F7, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f8", "F8", HidDescriptors.KEY_F8, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f9", "F9", HidDescriptors.KEY_F9, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f10", "F10", HidDescriptors.KEY_F10, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f11", "F11", HidDescriptors.KEY_F11, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_f12", "F12", HidDescriptors.KEY_F12, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_del", "Del", HidDescriptors.KEY_DELETE, style = KeyStyle.MODIFIER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("m65_sym_grave", "`", HidDescriptors.KEY_GRAVE, shiftedLabel = "~"),
                    hidKey("m65_sym_bang", "!", HidDescriptors.KEY_1, requiresShift = true),
                    hidKey("m65_sym_at", "@", HidDescriptors.KEY_2, requiresShift = true),
                    hidKey("m65_sym_hash", "#", HidDescriptors.KEY_3, requiresShift = true),
                    hidKey("m65_sym_dollar", "$", HidDescriptors.KEY_4, requiresShift = true),
                    hidKey("m65_sym_percent", "%", HidDescriptors.KEY_5, requiresShift = true),
                    hidKey("m65_sym_caret", "^", HidDescriptors.KEY_6, requiresShift = true),
                    hidKey("m65_sym_amp", "&", HidDescriptors.KEY_7, requiresShift = true),
                    hidKey("m65_sym_star", "*", HidDescriptors.KEY_8, requiresShift = true),
                    hidKey("m65_sym_lparen", "(", HidDescriptors.KEY_9, requiresShift = true),
                    hidKey("m65_sym_rparen", ")", HidDescriptors.KEY_0, requiresShift = true),
                    hidKey("m65_sym_underscore", "_", HidDescriptors.KEY_MINUS, requiresShift = true),
                    hidKey("m65_sym_plus", "+", HidDescriptors.KEY_EQUAL, requiresShift = true),
                ),
                row(
                    WIDE_COLS,
                    hidKey("m65_sym_ctrl", "Ctrl", HidDescriptors.KEY_LEFT_CTRL, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_tilde", "~", HidDescriptors.KEY_GRAVE, requiresShift = true),
                    hidKey("m65_sym_lbracket", "[", HidDescriptors.KEY_LEFT_BRACKET, shiftedLabel = "{"),
                    hidKey("m65_sym_rbracket", "]", HidDescriptors.KEY_RIGHT_BRACKET, shiftedLabel = "}"),
                    hidKey("m65_sym_lbrace", "{", HidDescriptors.KEY_LEFT_BRACKET, requiresShift = true),
                    hidKey("m65_sym_rbrace", "}", HidDescriptors.KEY_RIGHT_BRACKET, requiresShift = true),
                    hidKey("m65_sym_backslash", "\\", HidDescriptors.KEY_BACKSLASH, shiftedLabel = "|"),
                    hidKey("m65_sym_pipe", "|", HidDescriptors.KEY_BACKSLASH, requiresShift = true),
                    hidKey("m65_sym_colon", ":", HidDescriptors.KEY_SEMICOLON, requiresShift = true),
                    hidKey("m65_sym_dquote", "\"", HidDescriptors.KEY_APOSTROPHE, requiresShift = true),
                    hidKey("m65_sym_squote", "'", HidDescriptors.KEY_APOSTROPHE, shiftedLabel = "\""),
                    hidKey("m65_sym_enter", "↵", HidDescriptors.KEY_ENTER, colSpan = 3, style = KeyStyle.ENTER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("m65_sym_shift", "⇧", HidDescriptors.KEY_LEFT_SHIFT, colSpan = 4, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_lt", "<", HidDescriptors.KEY_COMMA, requiresShift = true),
                    hidKey("m65_sym_gt", ">", HidDescriptors.KEY_DOT, requiresShift = true),
                    hidKey("m65_sym_question", "?", HidDescriptors.KEY_SLASH, requiresShift = true),
                    hidKey("m65_sym_home", "Home", HidDescriptors.KEY_HOME, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_end", "End", HidDescriptors.KEY_END, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_pgup", "PgU", HidDescriptors.KEY_PAGE_UP, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_pgdn", "PgD", HidDescriptors.KEY_PAGE_DOWN, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_up", "↑", HidDescriptors.KEY_UP, style = KeyStyle.NAV),
                    hidKey("m65_sym_backspace", "⌫", HidDescriptors.KEY_BACKSPACE, style = KeyStyle.MODIFIER),
                ),
                row(
                    WIDE_COLS,
                    KeySpec(
                        id = "m65_sym_abc",
                        label = "ABC",
                        colSpan = 3,
                        style = KeyStyle.PILL,
                        behavior = KeyBehavior.SwitchLayer(KeyboardLayer.PRIMARY),
                    ),
                    hidKey("m65_sym_alt", "Alt", HidDescriptors.KEY_LEFT_ALT, colSpan = 3, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_gui", "⌘", HidDescriptors.KEY_LEFT_GUI, style = KeyStyle.MODIFIER),
                    hidKey("m65_sym_space", "space", HidDescriptors.KEY_SPACE, colSpan = 12, style = KeyStyle.SPACE),
                    hidKey("m65_sym_left", "←", HidDescriptors.KEY_LEFT, style = KeyStyle.NAV),
                    hidKey("m65_sym_down", "↓", HidDescriptors.KEY_DOWN, style = KeyStyle.NAV),
                    hidKey("m65_sym_right", "→", HidDescriptors.KEY_RIGHT, style = KeyStyle.NAV),
                ),
            ),
        ),
    )

    val SPLIT_THUMB_HANDHELD: KeyboardLayout = KeyboardLayout(
        id = "split_thumb_handheld",
        name = "Split-Thumb Handheld",
        layers = mapOf(
            KeyboardLayer.PRIMARY to listOf(
                row(
                    WIDE_COLS,
                    hidKey("split_primary_1", "1", HidDescriptors.KEY_1, style = KeyStyle.NUMBER, shiftedLabel = "!"),
                    hidKey("split_primary_2", "2", HidDescriptors.KEY_2, style = KeyStyle.NUMBER, shiftedLabel = "@"),
                    hidKey("split_primary_3", "3", HidDescriptors.KEY_3, style = KeyStyle.NUMBER, shiftedLabel = "#"),
                    hidKey("split_primary_4", "4", HidDescriptors.KEY_4, style = KeyStyle.NUMBER, shiftedLabel = "$"),
                    hidKey("split_primary_5", "5", HidDescriptors.KEY_5, style = KeyStyle.NUMBER, shiftedLabel = "%"),
                    spacer("split_primary_gap_1", SPLIT_GAP_COLS),
                    hidKey("split_primary_6", "6", HidDescriptors.KEY_6, style = KeyStyle.NUMBER, shiftedLabel = "^"),
                    hidKey("split_primary_7", "7", HidDescriptors.KEY_7, style = KeyStyle.NUMBER, shiftedLabel = "&"),
                    hidKey("split_primary_8", "8", HidDescriptors.KEY_8, style = KeyStyle.NUMBER, shiftedLabel = "*"),
                    hidKey("split_primary_9", "9", HidDescriptors.KEY_9, style = KeyStyle.NUMBER, shiftedLabel = "("),
                    hidKey("split_primary_0", "0", HidDescriptors.KEY_0, style = KeyStyle.NUMBER, shiftedLabel = ")"),
                ),
                row(
                    WIDE_COLS,
                    letter("q", HidDescriptors.KEY_Q, idPrefix = "split_primary"),
                    letter("w", HidDescriptors.KEY_W, idPrefix = "split_primary"),
                    letter("e", HidDescriptors.KEY_E, idPrefix = "split_primary"),
                    letter("r", HidDescriptors.KEY_R, idPrefix = "split_primary"),
                    letter("t", HidDescriptors.KEY_T, idPrefix = "split_primary"),
                    spacer("split_primary_gap_2", SPLIT_GAP_COLS),
                    letter("y", HidDescriptors.KEY_Y, idPrefix = "split_primary"),
                    letter("u", HidDescriptors.KEY_U, idPrefix = "split_primary"),
                    letter("i", HidDescriptors.KEY_I, idPrefix = "split_primary"),
                    letter("o", HidDescriptors.KEY_O, idPrefix = "split_primary"),
                    letter("p", HidDescriptors.KEY_P, idPrefix = "split_primary"),
                ),
                row(
                    WIDE_COLS,
                    letter("a", HidDescriptors.KEY_A, idPrefix = "split_primary"),
                    letter("s", HidDescriptors.KEY_S, idPrefix = "split_primary"),
                    letter("d", HidDescriptors.KEY_D, idPrefix = "split_primary"),
                    letter("f", HidDescriptors.KEY_F, idPrefix = "split_primary"),
                    letter("g", HidDescriptors.KEY_G, idPrefix = "split_primary"),
                    spacer("split_primary_gap_3", SPLIT_GAP_COLS),
                    letter("h", HidDescriptors.KEY_H, idPrefix = "split_primary"),
                    letter("j", HidDescriptors.KEY_J, idPrefix = "split_primary"),
                    letter("k", HidDescriptors.KEY_K, idPrefix = "split_primary"),
                    letter("l", HidDescriptors.KEY_L, idPrefix = "split_primary"),
                    hidKey("split_primary_backspace", "⌫", HidDescriptors.KEY_BACKSPACE, style = KeyStyle.MODIFIER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("split_primary_shift", "⇧", HidDescriptors.KEY_LEFT_SHIFT, style = KeyStyle.MODIFIER),
                    letter("z", HidDescriptors.KEY_Z, idPrefix = "split_primary"),
                    letter("x", HidDescriptors.KEY_X, idPrefix = "split_primary"),
                    letter("c", HidDescriptors.KEY_C, idPrefix = "split_primary"),
                    letter("v", HidDescriptors.KEY_V, idPrefix = "split_primary"),
                    spacer("split_primary_gap_4l", 2),
                    hidKey("split_primary_up", "↑", HidDescriptors.KEY_UP, style = KeyStyle.NAV),
                    spacer("split_primary_gap_4r", 2),
                    letter("b", HidDescriptors.KEY_B, idPrefix = "split_primary"),
                    letter("n", HidDescriptors.KEY_N, idPrefix = "split_primary"),
                    letter("m", HidDescriptors.KEY_M, idPrefix = "split_primary"),
                    hidKey("split_primary_comma", ",", HidDescriptors.KEY_COMMA, shiftedLabel = "<"),
                    hidKey("split_primary_dot", ".", HidDescriptors.KEY_DOT, shiftedLabel = ">"),
                ),
                row(
                    WIDE_COLS,
                    KeySpec(
                        id = "split_primary_symbols",
                        label = "!#1",
                        colSpan = 3,
                        style = KeyStyle.PILL,
                        behavior = KeyBehavior.SwitchLayer(KeyboardLayer.SYMBOLS),
                    ),
                    hidKey("split_primary_ctrl", "Ctrl", HidDescriptors.KEY_LEFT_CTRL, style = KeyStyle.MODIFIER),
                    hidKey("split_primary_space_left", "space", HidDescriptors.KEY_SPACE, colSpan = 5, style = KeyStyle.SPACE),
                    hidKey("split_primary_left", "←", HidDescriptors.KEY_LEFT, style = KeyStyle.NAV),
                    hidKey("split_primary_down", "↓", HidDescriptors.KEY_DOWN, style = KeyStyle.NAV),
                    hidKey("split_primary_right", "→", HidDescriptors.KEY_RIGHT, style = KeyStyle.NAV),
                    hidKey("split_primary_space_right", "space", HidDescriptors.KEY_SPACE, colSpan = 5, style = KeyStyle.SPACE),
                    hidKey("split_primary_alt", "Alt", HidDescriptors.KEY_LEFT_ALT, style = KeyStyle.MODIFIER),
                    hidKey("split_primary_enter", "↵", HidDescriptors.KEY_ENTER, colSpan = 3, style = KeyStyle.ENTER),
                ),
            ),
            KeyboardLayer.SYMBOLS to listOf(
                row(
                    SPLIT_F_ROW_COLS,
                    hidKey("split_sym_f1", "F1", HidDescriptors.KEY_F1, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f2", "F2", HidDescriptors.KEY_F2, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f3", "F3", HidDescriptors.KEY_F3, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f4", "F4", HidDescriptors.KEY_F4, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f5", "F5", HidDescriptors.KEY_F5, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f6", "F6", HidDescriptors.KEY_F6, style = KeyStyle.MODIFIER),
                    spacer("split_sym_gap_1", SPLIT_GAP_COLS),
                    hidKey("split_sym_f7", "F7", HidDescriptors.KEY_F7, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f8", "F8", HidDescriptors.KEY_F8, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f9", "F9", HidDescriptors.KEY_F9, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f10", "F10", HidDescriptors.KEY_F10, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f11", "F11", HidDescriptors.KEY_F11, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_f12", "F12", HidDescriptors.KEY_F12, style = KeyStyle.MODIFIER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("split_sym_esc", "Esc", HidDescriptors.KEY_ESC, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_home", "Home", HidDescriptors.KEY_HOME, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_end", "End", HidDescriptors.KEY_END, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_pgup", "PgU", HidDescriptors.KEY_PAGE_UP, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_pgdn", "PgD", HidDescriptors.KEY_PAGE_DOWN, style = KeyStyle.MODIFIER),
                    spacer("split_sym_gap_2", SPLIT_GAP_COLS),
                    hidKey("split_sym_minus", "-", HidDescriptors.KEY_MINUS, shiftedLabel = "_"),
                    hidKey("split_sym_equal", "=", HidDescriptors.KEY_EQUAL, shiftedLabel = "+"),
                    hidKey("split_sym_lbracket", "[", HidDescriptors.KEY_LEFT_BRACKET, shiftedLabel = "{"),
                    hidKey("split_sym_rbracket", "]", HidDescriptors.KEY_RIGHT_BRACKET, shiftedLabel = "}"),
                    hidKey("split_sym_backslash", "\\", HidDescriptors.KEY_BACKSLASH, shiftedLabel = "|"),
                ),
                row(
                    WIDE_COLS,
                    hidKey("split_sym_tab", "Tab", HidDescriptors.KEY_TAB, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_del", "Del", HidDescriptors.KEY_DELETE, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_gui", "⌘", HidDescriptors.KEY_LEFT_GUI, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_grave", "`", HidDescriptors.KEY_GRAVE, shiftedLabel = "~"),
                    hidKey("split_sym_slash", "/", HidDescriptors.KEY_SLASH, shiftedLabel = "?"),
                    spacer("split_sym_gap_3", SPLIT_GAP_COLS),
                    hidKey("split_sym_semicolon", ";", HidDescriptors.KEY_SEMICOLON, shiftedLabel = ":"),
                    hidKey("split_sym_squote", "'", HidDescriptors.KEY_APOSTROPHE, shiftedLabel = "\""),
                    hidKey("split_sym_comma", ",", HidDescriptors.KEY_COMMA, shiftedLabel = "<"),
                    hidKey("split_sym_dot", ".", HidDescriptors.KEY_DOT, shiftedLabel = ">"),
                    hidKey("split_sym_backspace", "⌫", HidDescriptors.KEY_BACKSPACE, style = KeyStyle.MODIFIER),
                ),
                row(
                    WIDE_COLS,
                    hidKey("split_sym_shift", "⇧", HidDescriptors.KEY_LEFT_SHIFT, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_bang", "!", HidDescriptors.KEY_1, requiresShift = true),
                    hidKey("split_sym_at", "@", HidDescriptors.KEY_2, requiresShift = true),
                    hidKey("split_sym_underscore", "_", HidDescriptors.KEY_MINUS, requiresShift = true),
                    hidKey("split_sym_plus", "+", HidDescriptors.KEY_EQUAL, requiresShift = true),
                    spacer("split_sym_gap_4l", 2),
                    hidKey("split_sym_up", "↑", HidDescriptors.KEY_UP, style = KeyStyle.NAV),
                    spacer("split_sym_gap_4r", 2),
                    hidKey("split_sym_lbrace", "{", HidDescriptors.KEY_LEFT_BRACKET, requiresShift = true),
                    hidKey("split_sym_rbrace", "}", HidDescriptors.KEY_RIGHT_BRACKET, requiresShift = true),
                    hidKey("split_sym_lparen", "(", HidDescriptors.KEY_9, requiresShift = true),
                    hidKey("split_sym_rparen", ")", HidDescriptors.KEY_0, requiresShift = true),
                    hidKey("split_sym_question", "?", HidDescriptors.KEY_SLASH, requiresShift = true),
                ),
                row(
                    WIDE_COLS,
                    KeySpec(
                        id = "split_sym_abc",
                        label = "ABC",
                        colSpan = 3,
                        style = KeyStyle.PILL,
                        behavior = KeyBehavior.SwitchLayer(KeyboardLayer.PRIMARY),
                    ),
                    hidKey("split_sym_ctrl", "Ctrl", HidDescriptors.KEY_LEFT_CTRL, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_space_left", "space", HidDescriptors.KEY_SPACE, colSpan = 5, style = KeyStyle.SPACE),
                    hidKey("split_sym_left", "←", HidDescriptors.KEY_LEFT, style = KeyStyle.NAV),
                    hidKey("split_sym_down", "↓", HidDescriptors.KEY_DOWN, style = KeyStyle.NAV),
                    hidKey("split_sym_right", "→", HidDescriptors.KEY_RIGHT, style = KeyStyle.NAV),
                    hidKey("split_sym_space_right", "space", HidDescriptors.KEY_SPACE, colSpan = 5, style = KeyStyle.SPACE),
                    hidKey("split_sym_alt", "Alt", HidDescriptors.KEY_LEFT_ALT, style = KeyStyle.MODIFIER),
                    hidKey("split_sym_enter", "↵", HidDescriptors.KEY_ENTER, colSpan = 3, style = KeyStyle.ENTER),
                ),
            ),
        ),
    )

    val SPLIT_THUMB_CENTER_SPINE: KeyboardLayout = SPLIT_THUMB_HANDHELD.let { base ->
        val symbols = base.layers.getValue(KeyboardLayer.SYMBOLS)
        base.copy(
            id = "split_thumb_center_spine",
            layers = base.layers + (
                KeyboardLayer.SYMBOLS to listOf(spineFunctionRow(symbols.first())) + symbols.drop(1)
                ),
        )
    }

    fun forSettings(id: KeyboardLayoutId, splitThumbPadPosition: SplitThumbPadPosition): KeyboardLayout =
        if (usesCenterSpine(id, splitThumbPadPosition)) SPLIT_THUMB_CENTER_SPINE else forId(id)

    fun usesCenterSpine(id: KeyboardLayoutId, splitThumbPadPosition: SplitThumbPadPosition): Boolean =
        id == KeyboardLayoutId.SPLIT_THUMB_HANDHELD && splitThumbPadPosition == SplitThumbPadPosition.CENTER

    fun forId(id: KeyboardLayoutId): KeyboardLayout = when (id) {
        KeyboardLayoutId.THUMB_FIRST_HYBRID -> THUMB_FIRST_HYBRID
        KeyboardLayoutId.MECHANICAL_65 -> MECHANICAL_65
        KeyboardLayoutId.SPLIT_THUMB_HANDHELD -> SPLIT_THUMB_HANDHELD
    }

    private fun spineFunctionRow(row: KeyRow): KeyRow = KeyRow(
        totalCols = SPINE_F_ROW_COLS,
        keys = row.keys.map { key ->
            key.copy(colSpan = if (key.style == KeyStyle.SPACER) SPINE_F_ROW_GAP_COLS else SPINE_F_KEY_COLS)
        },
    )

    private fun row(vararg keys: KeySpec): KeyRow = row(HYBRID_COLS, *keys)

    private fun row(totalCols: Int, vararg keys: KeySpec): KeyRow =
        KeyRow(totalCols = totalCols, keys = keys.toList())

    private fun letter(char: String, usageCode: Int, idPrefix: String = "primary"): KeySpec =
        hidKey("${idPrefix}_$char", char, usageCode, shiftedLabel = char.uppercase(Locale.ROOT))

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
