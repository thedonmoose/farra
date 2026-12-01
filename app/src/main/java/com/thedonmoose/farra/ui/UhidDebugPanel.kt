package com.thedonmoose.farra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.shizuku.UhidUiState
import com.thedonmoose.farra.uhid.HidDescriptors

private const val MOVE_STEP = 80
private const val SCROLL_STEP = 3
private val ActiveBadgeColor = Color(0xFF4ADE80)
private val InactiveBadgeColor = Color(0xFFFBBF24)
private val ErrorBadgeColor = Color(0xFFF87171)
private val ReleaseButtonColor = Color(0xFFDC2626)
private val HeldButtonColor = Color(0xFFF59E0B)
private val CompactButtonPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)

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
        verticalArrangement = Arrangement.spacedBy(12.dp),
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
    val badgeColor = when {
        uhid.uhidError != null -> ErrorBadgeColor
        uhid.uhidReady -> ActiveBadgeColor
        else -> InactiveBadgeColor
    }
    val badgeText = when {
        uhid.uhidError != null -> uhid.uhidError
        uhid.uhidReady -> "Mouse + Keyboard Active"
        else -> "Inactive"
    }

    SectionCard(title = "Virtual HID Devices & Safety") {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = badgeColor.copy(alpha = 0.14f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                )
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = badgeColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledTonalButton(
                onClick = callbacks.onEnsureUhid,
                enabled = !uhid.uhidReady,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp),
            ) {
                Text("Create HID", maxLines = 1)
            }
            OutlinedButton(
                onClick = callbacks.onDestroyUhid,
                enabled = uhid.uhidReady,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp),
            ) {
                Text("Destroy HID", maxLines = 1)
            }
        }

        Button(
            onClick = callbacks.onReleaseAll,
            colors = ButtonDefaults.buttonColors(
                containerColor = ReleaseButtonColor,
                contentColor = Color.White,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp),
        ) {
            Text(
                text = if (uhid.heldLeftButton) "Release All (Left Held)" else "Release All",
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun VirtualMouseSection(
    uhid: UhidUiState,
    callbacks: UhidDebugCallbacks,
) {
    val enabled = uhid.uhidReady

    SectionCard(title = "Virtual Mouse") {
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
            FilledTonalButton(
                onClick = callbacks.onSweepCursor,
                enabled = enabled,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp),
            ) {
                Text("Sweep", maxLines = 1)
            }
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

        if (uhid.heldLeftButton) {
            Button(
                onClick = { callbacks.onSetLeftButtonHeld(false) },
                enabled = enabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HeldButtonColor,
                    contentColor = Color.Black,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text("Release Left (Held)", fontWeight = FontWeight.SemiBold)
            }
        } else {
            OutlinedButton(
                onClick = { callbacks.onSetLeftButtonHeld(true) },
                enabled = enabled,
                contentPadding = CompactButtonPadding,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
            ) {
                Text("Hold Left")
            }
        }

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
    var textInput by rememberSaveable { mutableStateOf("") }

    fun sendCustomText() {
        if (!uhidReady || textInput.isEmpty()) return
        callbacks.onTypeText(textInput)
        textInput = ""
    }

    SectionCard(title = "Virtual Keyboard") {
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = textInput,
                onValueChange = { textInput = it },
                enabled = uhidReady,
                singleLine = true,
                placeholder = { Text("ASCII text") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { sendCustomText() }),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { sendCustomText() },
                enabled = uhidReady && textInput.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.heightIn(min = 52.dp),
            ) {
                Text("Send")
            }
        }
    }
}

@Composable
private fun LastActionSection(uhid: UhidUiState) {
    val isError = uhid.uhidError != null
    val text = uhid.uhidError ?: uhid.lastAction ?: "Idle"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Last Action:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = if (isError) ErrorBadgeColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = CompactButtonPadding,
        modifier = modifier.heightIn(min = 44.dp),
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
