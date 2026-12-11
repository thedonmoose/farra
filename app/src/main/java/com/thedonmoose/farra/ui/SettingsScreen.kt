package com.thedonmoose.farra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.isPermissionGranted
import com.thedonmoose.farra.shizuku.BackendMode
import java.util.Locale

private val ScreenBackground = Color(0xFF101217)
private val TopBarBackground = Color(0xFF161922)
private val DividerColor = Color(0xFF272D3D)
private val PillBackground = Color(0xFF202636)
private val PillBorder = Color(0xFF323B52)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    loaded: Boolean,
    onBack: () -> Unit,
    onPointerSensitivityChange: (Float) -> Unit,
    onScrollSpeedChange: (Float) -> Unit,
    onNaturalScrollChange: (Boolean) -> Unit,
    onHapticsEnabledChange: (Boolean) -> Unit,
    onKeypressPreviewEnabledChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onBackendModeChange: (BackendMode) -> Unit,
    restorePermissions: RestorePermissions,
    notificationsBlocked: Boolean,
    onSelectRestoreTrigger: (RestoreTrigger) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onResetDefaults: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var showResetDialog by remember { mutableStateOf(false) }
    var pointerSensitivityDraft by remember { mutableFloatStateOf(settings.pointerSensitivity) }
    var scrollSpeedDraft by remember { mutableFloatStateOf(settings.scrollSpeed) }
    val pointerSensitivityInteraction = remember { MutableInteractionSource() }
    val scrollSpeedInteraction = remember { MutableInteractionSource() }
    val pointerSensitivityDragged by pointerSensitivityInteraction.collectIsDraggedAsState()
    val pointerSensitivityPressed by pointerSensitivityInteraction.collectIsPressedAsState()
    val scrollSpeedDragged by scrollSpeedInteraction.collectIsDraggedAsState()
    val scrollSpeedPressed by scrollSpeedInteraction.collectIsPressedAsState()
    val pointerSensitivityInteracting by rememberUpdatedState(
        pointerSensitivityDragged || pointerSensitivityPressed,
    )
    val scrollSpeedInteracting by rememberUpdatedState(scrollSpeedDragged || scrollSpeedPressed)
    LaunchedEffect(settings.pointerSensitivity) {
        if (!pointerSensitivityInteracting) pointerSensitivityDraft = settings.pointerSensitivity
    }
    LaunchedEffect(settings.scrollSpeed) {
        if (!scrollSpeedInteracting) scrollSpeedDraft = settings.scrollSpeed
    }
    val hasChanges = settings != AppSettings()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ScreenBackground,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (showResetDialog) {
                            Modifier.clearAndSetSemantics { hideFromAccessibility() }
                        } else {
                            Modifier
                        },
                    )
                    .systemBarsPadding()
                    .displayCutoutPadding(),
            ) {
                SettingsTopBar(
                    canReset = loaded && hasChanges,
                    onBack = onBack,
                    onRequestReset = { showResetDialog = true },
                )
                HorizontalDivider(thickness = 1.dp, color = DividerColor)

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val useTwoColumns = maxWidth >= 500.dp || (maxWidth >= 480.dp && maxWidth > maxHeight)
                    val outerPadding = if (useTwoColumns) 12.dp else 16.dp
                    val sectionSpacing = if (useTwoColumns) 10.dp else 12.dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(outerPadding),
                        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                    ) {
                        if (useTwoColumns) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(sectionSpacing),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                                ) {
                                    TouchpadSettingsCard(
                                        pointerSensitivity = pointerSensitivityDraft,
                                        scrollSpeed = scrollSpeedDraft,
                                        pointerSensitivityInteractionSource = pointerSensitivityInteraction,
                                        scrollSpeedInteractionSource = scrollSpeedInteraction,
                                        naturalScroll = settings.naturalScroll,
                                        enabled = loaded,
                                        onPointerSensitivityDraftChange = { pointerSensitivityDraft = it },
                                        onPointerSensitivityCommit = {
                                            onPointerSensitivityChange(pointerSensitivityDraft)
                                        },
                                        onScrollSpeedDraftChange = { scrollSpeedDraft = it },
                                        onScrollSpeedCommit = {
                                            onScrollSpeedChange(scrollSpeedDraft)
                                        },
                                        onNaturalScrollChange = onNaturalScrollChange,
                                    )
                                    ConnectionSettingsCard(
                                        selectedMode = settings.backendMode,
                                        enabled = loaded,
                                        onSelectMode = onBackendModeChange,
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                                ) {
                                    FeedbackAndScreenCard(
                                        settings = settings,
                                        enabled = loaded,
                                        onHapticsEnabledChange = onHapticsEnabledChange,
                                        onKeypressPreviewEnabledChange = onKeypressPreviewEnabledChange,
                                        onKeepScreenOnChange = onKeepScreenOnChange,
                                    )
                                    RestoreSettingsCard(
                                        selected = settings.restoreTrigger,
                                        permissions = restorePermissions,
                                        notificationsBlocked = notificationsBlocked,
                                        enabled = loaded,
                                        onSelect = onSelectRestoreTrigger,
                                        onOpenNotificationSettings = onOpenNotificationSettings,
                                    )
                                }
                            }
                        } else {
                            TouchpadSettingsCard(
                                pointerSensitivity = pointerSensitivityDraft,
                                scrollSpeed = scrollSpeedDraft,
                                pointerSensitivityInteractionSource = pointerSensitivityInteraction,
                                scrollSpeedInteractionSource = scrollSpeedInteraction,
                                naturalScroll = settings.naturalScroll,
                                enabled = loaded,
                                onPointerSensitivityDraftChange = { pointerSensitivityDraft = it },
                                onPointerSensitivityCommit = {
                                    onPointerSensitivityChange(pointerSensitivityDraft)
                                },
                                onScrollSpeedDraftChange = { scrollSpeedDraft = it },
                                onScrollSpeedCommit = {
                                    onScrollSpeedChange(scrollSpeedDraft)
                                },
                                onNaturalScrollChange = onNaturalScrollChange,
                            )
                            FeedbackAndScreenCard(
                                settings = settings,
                                enabled = loaded,
                                onHapticsEnabledChange = onHapticsEnabledChange,
                                onKeypressPreviewEnabledChange = onKeypressPreviewEnabledChange,
                                onKeepScreenOnChange = onKeepScreenOnChange,
                            )
                            RestoreSettingsCard(
                                selected = settings.restoreTrigger,
                                permissions = restorePermissions,
                                notificationsBlocked = notificationsBlocked,
                                enabled = loaded,
                                onSelect = onSelectRestoreTrigger,
                                onOpenNotificationSettings = onOpenNotificationSettings,
                            )
                            ConnectionSettingsCard(
                                selectedMode = settings.backendMode,
                                enabled = loaded,
                                onSelectMode = onBackendModeChange,
                            )
                        }
                    }
                }
            }

            if (showResetDialog) {
                BackHandler(enabled = true) { showResetDialog = false }
                ResetConfirmationOverlay(
                    onDismiss = { showResetDialog = false },
                    onConfirm = {
                        showResetDialog = false
                        onResetDefaults()
                    },
                )
            }
        }
    }
}

@Composable
private fun ResetConfirmationOverlay(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scrimInteraction = remember { MutableInteractionSource() }
    val overlayFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        overlayFocusRequester.requestFocus()
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClickLabel = "Dismiss",
                    onClick = onDismiss,
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .displayCutoutPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF1B2230),
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .focusRequester(overlayFocusRequester)
                    .focusable()
                    .semantics {
                        paneTitle = "Reset settings confirmation"
                        dialog()
                        isTraversalGroup = true
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    },
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Reset settings?",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Restore touchpad, feedback, screen, minimize & restore, and backend preferences to their defaults.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel")
                        }
                        TextButton(onClick = onConfirm) {
                            Text("Reset")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTopBar(
    canReset: Boolean,
    onBack: () -> Unit,
    onRequestReset: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(TopBarBackground)
            .padding(horizontal = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .clickable(role = Role.Button, onClick = onBack)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = PillBackground,
                modifier = Modifier.border(1.dp, PillBorder, RoundedCornerShape(999.dp)),
            ) {
                Text(
                    text = "← Back",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFE2E8F0),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        Text(
            text = "Settings",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFF1F5F9),
            modifier = Modifier.align(Alignment.Center),
        )

        TextButton(
            onClick = onRequestReset,
            enabled = canReset,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight(),
        ) {
            Text(
                text = "Reset",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun TouchpadSettingsCard(
    pointerSensitivity: Float,
    scrollSpeed: Float,
    pointerSensitivityInteractionSource: MutableInteractionSource,
    scrollSpeedInteractionSource: MutableInteractionSource,
    naturalScroll: Boolean,
    enabled: Boolean,
    onPointerSensitivityDraftChange: (Float) -> Unit,
    onPointerSensitivityCommit: () -> Unit,
    onScrollSpeedDraftChange: (Float) -> Unit,
    onScrollSpeedCommit: () -> Unit,
    onNaturalScrollChange: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = "Touchpad") {
        SettingsSliderRow(
            label = "Pointer Sensitivity",
            value = pointerSensitivity,
            valueRange = AppSettings.MIN_POINTER_SENSITIVITY..AppSettings.MAX_POINTER_SENSITIVITY,
            onValueChange = onPointerSensitivityDraftChange,
            onValueChangeFinished = onPointerSensitivityCommit,
            interactionSource = pointerSensitivityInteractionSource,
            enabled = enabled,
        )
        SettingsSliderRow(
            label = "Scroll Speed",
            value = scrollSpeed,
            valueRange = AppSettings.MIN_SCROLL_SPEED..AppSettings.MAX_SCROLL_SPEED,
            onValueChange = onScrollSpeedDraftChange,
            onValueChangeFinished = onScrollSpeedCommit,
            interactionSource = scrollSpeedInteractionSource,
            enabled = enabled,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsSwitchRow(
            title = "Natural Scroll",
            subtitle = "Content follows two-finger movement direction",
            checked = naturalScroll,
            onCheckedChange = onNaturalScrollChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun FeedbackAndScreenCard(
    settings: AppSettings,
    enabled: Boolean,
    onHapticsEnabledChange: (Boolean) -> Unit,
    onKeypressPreviewEnabledChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = "Feedback & Screen") {
        SettingsSwitchRow(
            title = "Haptic Feedback",
            subtitle = "Touchpad taps, clicks, and key presses",
            checked = settings.hapticsEnabled,
            onCheckedChange = onHapticsEnabledChange,
            enabled = enabled,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsSwitchRow(
            title = "Keypress Preview",
            subtitle = "Show a bubble above each key while typing",
            checked = settings.keypressPreviewEnabled,
            onCheckedChange = onKeypressPreviewEnabledChange,
            enabled = enabled,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        SettingsSwitchRow(
            title = "Keep Screen On",
            subtitle = "Prevent display sleep while Farra is open",
            checked = settings.keepScreenOn,
            onCheckedChange = onKeepScreenOnChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun RestoreSettingsCard(
    selected: RestoreTrigger,
    permissions: RestorePermissions,
    notificationsBlocked: Boolean,
    enabled: Boolean,
    onSelect: (RestoreTrigger) -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    val missingPermission = !selected.isPermissionGranted(permissions)
    SettingsSectionCard(title = "Minimize & Restore") {
        Text(
            text = "How to bring Farra back after minimizing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (trigger in RestoreTrigger.entries) {
                RestoreTriggerOption(
                    trigger = trigger,
                    selected = trigger == selected,
                    enabled = enabled,
                    onClick = { onSelect(trigger) },
                )
            }
        }
        val hint = when {
            missingPermission && selected == RestoreTrigger.NOTIFICATION ->
                "Notification permission is off. Minimize falls back to None."
            missingPermission -> "Overlay permission is off. Minimize falls back to None."
            notificationsBlocked -> "Notifications are blocked for Farra."
            else -> null
        }
        if (hint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFBBF24),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Row {
                    if (missingPermission) {
                        TextButton(onClick = { onSelect(selected) }, enabled = enabled) {
                            Text("Grant")
                        }
                    }
                    if (notificationsBlocked || (selected == RestoreTrigger.NOTIFICATION && missingPermission)) {
                        TextButton(onClick = onOpenNotificationSettings) {
                            Text("Open Settings")
                        }
                    }
                }
            }
        }
    }
}

private val RestoreTrigger.description: String
    get() = when (this) {
        RestoreTrigger.NONE -> "Use Recents or launcher icon"
        RestoreTrigger.NOTIFICATION -> "Silent shade alert with Restore & Quit"
        RestoreTrigger.FLOATING_PILL -> "Draggable button on bottom screen"
    }

@Composable
private fun RestoreTriggerOption(
    trigger: RestoreTrigger,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) primary.copy(alpha = 0.16f) else Color.Transparent)
            .border(
                1.dp,
                if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape,
            )
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = trigger.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = trigger.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ConnectionSettingsCard(
    selectedMode: BackendMode,
    enabled: Boolean,
    onSelectMode: (BackendMode) -> Unit,
) {
    SettingsSectionCard(title = "Connection") {
        Text(
            text = "Choose how Farra connects to virtual mouse and keyboard devices.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BackendModeSelector(
            selectedMode = selectedMode,
            onSelectMode = onSelectMode,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            contentColor = MaterialTheme.colorScheme.onSurface,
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
private fun SettingsSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = String.format(Locale.US, "%.2f×", value),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
            interactionSource = interactionSource,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}
