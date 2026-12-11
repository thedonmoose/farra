package com.thedonmoose.farra.keyboard

enum class KeyboardLayer {
    PRIMARY,
    SYMBOLS,
}

enum class KeyStyle {
    STANDARD,
    NUMBER,
    MODIFIER,
    NAV,
    PILL,
    ENTER,
    SPACE,
    SPACER,
}

sealed interface KeyBehavior {
    data class HidKey(
        val usageCode: Int,
        val requiresShift: Boolean = false,
    ) : KeyBehavior

    data class SwitchLayer(
        val targetLayer: KeyboardLayer,
    ) : KeyBehavior

    data object Spacer : KeyBehavior
}

data class KeySpec(
    val id: String,
    val label: String,
    val colSpan: Int,
    val style: KeyStyle,
    val behavior: KeyBehavior,
    val hint: String? = null,
) {
    init {
        require(id.isNotBlank()) { "KeySpec id must not be blank" }
        require(colSpan > 0) { "KeySpec colSpan must be positive: $colSpan" }
    }
}

data class KeyRow(
    val totalCols: Int,
    val keys: List<KeySpec>,
) {
    init {
        require(totalCols > 0) { "KeyRow totalCols must be positive: $totalCols" }
        val spanSum = keys.sumOf { it.colSpan }
        require(spanSum == totalCols) {
            "KeyRow colSpan sum ($spanSum) must equal totalCols ($totalCols)"
        }
    }
}

data class KeyboardLayout(
    val id: String,
    val name: String,
    val layers: Map<KeyboardLayer, List<KeyRow>>,
) {
    init {
        require(KeyboardLayer.PRIMARY in layers && KeyboardLayer.SYMBOLS in layers) {
            "KeyboardLayout must define both PRIMARY and SYMBOLS layers"
        }
    }
}

sealed interface KeyboardAction {
    data class KeyDown(val usageCode: Int) : KeyboardAction

    data class KeyUp(val usageCode: Int) : KeyboardAction
}

fun interface KeyboardActionListener {
    fun onAction(action: KeyboardAction)
}

data class KeyboardUiSnapshot(
    val activeLayer: KeyboardLayer = KeyboardLayer.PRIMARY,
    val pressedKeyIds: Set<String> = emptySet(),
    val latchedUsages: Set<Int> = emptySet(),
)
