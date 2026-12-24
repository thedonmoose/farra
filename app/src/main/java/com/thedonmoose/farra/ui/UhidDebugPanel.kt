package com.thedonmoose.farra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckWell

private const val MOVE_STEP = 80
private const val SCROLL_STEP = 3
data class UhidDebugCallbacks(
    val onEnsureUhid: () -> Unit,
    val onDestroyUhid: () -> Unit,
    val onReleaseAll: () -> Unit,
    val onMoveCursor: (dx: Int, dy: Int) -> Unit,
    val onSweepCursor: () -> Unit,
    val onClickButton: (buttonMask: Int) -> Unit,
    val onSetLeftButtonHeld: (held: Boolean) -> Unit,
    val onScroll: (vertical: Int, horizontal: Int) -> Unit,
    val onTapKey: (usageCode: Int, shift: Boolean) -> Unit,
    val onTypeText: (String) -> Unit,
)

@Composable
fun UhidDebugPanel(
    uhid: UhidUiState,
    callbacks: UhidDebugCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        UhidDevicesSafetySection(uhid = uhid, callbacks = callbacks)
        VirtualMouseSection(uhid = uhid, callbacks = callbacks)
        VirtualKeyboardSection(uhidReady = uhid.uhidReady, callbacks = callbacks)
        LastActionSection(uhid = uhid)
    }
}

@Composable
private fun UhidDevicesSafetySection(
    uhid: UhidUiState,
    callbacks: UhidDebugCallbacks,
) {
    val colors = FarraTheme.colors
    val badgeColor = when {
        uhid.uhidError != null -> colors.danger
        uhid.uhidReady -> colors.success
        else -> colors.warning
    }
    val badgeText = when {
        uhid.uhidError != null -> uhid.uhidError
        uhid.uhidReady -> "Mouse + Keyboard Active"
        else -> "Inactive"
    }

    DeckPanel(title = "Virtual HID Devices & Safety") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .deckWell()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusLed(color = badgeColor)
            Text(
                text = badgeText,
                style = FarraTheme.typography.value,
                color = badgeColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Create HID",
                enabled = !uhid.uhidReady,
                onClick = callbacks.onEnsureUhid,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Destroy HID",
                enabled = uhid.uhidReady,
                onClick = callbacks.onDestroyUhid,
                modifier = Modifier.weight(1f),
            )
        }

        DeckButton(
            label = if (uhid.heldLeftButton) "Release All (Left Held)" else "Release All",
            onClick = callbacks.onReleaseAll,
            style = DeckButtonStyle.DANGER,
            minHeight = 46.dp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun VirtualMouseSection(
    uhid: UhidUiState,
    callbacks: UhidDebugCallbacks,
) {
    val enabled = uhid.uhidReady

    DeckPanel(title = "Virtual Mouse") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(modifier = Modifier.weight(1f))
            ActionButton(
                label = "Up",
                enabled = enabled,
                onClick = { callbacks.onMoveCursor(0, -MOVE_STEP) },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Left",
                enabled = enabled,
                onClick = { callbacks.onMoveCursor(-MOVE_STEP, 0) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Sweep",
                enabled = enabled,
                onClick = callbacks.onSweepCursor,
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Right",
                enabled = enabled,
                onClick = { callbacks.onMoveCursor(MOVE_STEP, 0) },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(modifier = Modifier.weight(1f))
            ActionButton(
                label = "Down",
                enabled = enabled,
                onClick = { callbacks.onMoveCursor(0, MOVE_STEP) },
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Left",
                enabled = enabled,
                onClick = { callbacks.onClickButton(HidDescriptors.BUTTON_LEFT) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Right",
                enabled = enabled,
                onClick = { callbacks.onClickButton(HidDescriptors.BUTTON_RIGHT) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Middle",
                enabled = enabled,
                onClick = { callbacks.onClickButton(HidDescriptors.BUTTON_MIDDLE) },
                modifier = Modifier.weight(1f),
            )
        }

        DeckButton(
            label = if (uhid.heldLeftButton) "Release Left (Held)" else "Hold Left",
            onClick = { callbacks.onSetLeftButtonHeld(!uhid.heldLeftButton) },
            enabled = enabled,
            style = if (uhid.heldLeftButton) DeckButtonStyle.PRIMARY else DeckButtonStyle.DEFAULT,
            minHeight = 44.dp,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Scroll Up",
                enabled = enabled,
                onClick = { callbacks.onScroll(SCROLL_STEP, 0) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Scroll Down",
                enabled = enabled,
                onClick = { callbacks.onScroll(-SCROLL_STEP, 0) },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Scroll Left",
                enabled = enabled,
                onClick = { callbacks.onScroll(0, -SCROLL_STEP) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Scroll Right",
                enabled = enabled,
                onClick = { callbacks.onScroll(0, SCROLL_STEP) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VirtualKeyboardSection(
    uhidReady: Boolean,
    callbacks: UhidDebugCallbacks,
) {
    DeckPanel(title = "Virtual Keyboard") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Type \"hello\"",
                enabled = uhidReady,
                onClick = { callbacks.onTypeText("hello") },
                modifier = Modifier.weight(1.3f),
            )
            ActionButton(
                label = "Shift+A",
                enabled = uhidReady,
                onClick = { callbacks.onTapKey(HidDescriptors.KEY_A, true) },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ActionButton(
                label = "Enter",
                enabled = uhidReady,
                onClick = { callbacks.onTapKey(HidDescriptors.KEY_ENTER, false) },
                modifier = Modifier.weight(1f),
            )
            ActionButton(
                label = "Backspace",
                enabled = uhidReady,
                onClick = { callbacks.onTapKey(HidDescriptors.KEY_BACKSPACE, false) },
                modifier = Modifier.weight(1.1f),
            )
            ActionButton(
                label = "Space",
                enabled = uhidReady,
                onClick = { callbacks.onTapKey(HidDescriptors.KEY_SPACE, false) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LastActionSection(uhid: UhidUiState) {
    val isError = uhid.uhidError != null
    val text = uhid.uhidError ?: uhid.lastAction ?: "Idle"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .deckWell()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "LAST ACTION",
            style = FarraTheme.typography.note,
            color = FarraTheme.colors.inkDim,
        )
        Text(
            text = text,
            style = FarraTheme.typography.value,
            color = if (isError) FarraTheme.colors.danger else FarraTheme.colors.success,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DeckButton(
        label = label,
        onClick = onClick,
        enabled = enabled,
        minHeight = 44.dp,
        modifier = modifier,
    )
}
