package com.thedonmoose.farra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.ModifierBehavior
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.settings.PadSpineSide
import com.thedonmoose.farra.settings.RestorePermissions
import com.thedonmoose.farra.settings.RestoreTrigger
import com.thedonmoose.farra.settings.SplitThumbPadPosition
import com.thedonmoose.farra.settings.isPermissionGranted
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckBar
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    loaded: Boolean,
    onBack: () -> Unit,
    onPointerSensitivityChange: (Float) -> Unit,
    onScrollSpeedChange: (Float) -> Unit,
    onNaturalScrollChange: (Boolean) -> Unit,
    onPadLayoutChange: (PadLayout) -> Unit,
    onPadSpineSideChange: (PadSpineSide) -> Unit,
    onHapticsEnabledChange: (Boolean) -> Unit,
    onKeypressPreviewEnabledChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onBackendModeChange: (BackendMode) -> Unit,
    onKeyboardLayoutChange: (KeyboardLayoutId) -> Unit,
    onSplitThumbPadPositionChange: (SplitThumbPadPosition) -> Unit,
    onModifierBehaviorChange: (ModifierBehavior) -> Unit,
    onLongPressDragEnabledChange: (Boolean) -> Unit,
    onLongPressDragTimeoutChange: (Int) -> Unit,
    sessionActionsEnabled: Boolean,
    onOpenDebugPanel: () -> Unit,
    onReleaseAllInputs: () -> Unit,
    onDisconnect: () -> Unit,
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
    var longPressTimeoutDraft by remember { mutableFloatStateOf(settings.longPressDragTimeoutMs.toFloat()) }
    val longPressTimeoutInteraction = remember { MutableInteractionSource() }
    val longPressTimeoutDragged by longPressTimeoutInteraction.collectIsDraggedAsState()
    val longPressTimeoutPressed by longPressTimeoutInteraction.collectIsPressedAsState()
    val longPressTimeoutInteracting by rememberUpdatedState(longPressTimeoutDragged || longPressTimeoutPressed)
    LaunchedEffect(settings.longPressDragTimeoutMs) {
        if (!longPressTimeoutInteracting) longPressTimeoutDraft = settings.longPressDragTimeoutMs.toFloat()
    }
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
        color = FarraTheme.colors.chassis,
        contentColor = FarraTheme.colors.ink,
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

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    val useTwoColumns = maxWidth >= 600.dp
                    val sectionSpacing = 10.dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                    ) {
                        val touchpadCard: @Composable () -> Unit = {
                            TouchpadSettingsCard(
                                padLayout = settings.padLayout,
                                padSpineSide = settings.padSpineSide,
                                pointerSensitivity = pointerSensitivityDraft,
                                scrollSpeed = scrollSpeedDraft,
                                longPressTimeoutMs = longPressTimeoutDraft,
                                pointerSensitivityInteractionSource = pointerSensitivityInteraction,
                                scrollSpeedInteractionSource = scrollSpeedInteraction,
                                longPressTimeoutInteractionSource = longPressTimeoutInteraction,
                                naturalScroll = settings.naturalScroll,
                                longPressDragEnabled = settings.longPressDragEnabled,
                                enabled = loaded,
                                onPointerSensitivityDraftChange = { pointerSensitivityDraft = it },
                                onPointerSensitivityCommit = {
                                    onPointerSensitivityChange(pointerSensitivityDraft)
                                },
                                onScrollSpeedDraftChange = { scrollSpeedDraft = it },
                                onScrollSpeedCommit = {
                                    onScrollSpeedChange(scrollSpeedDraft)
                                },
                                onLongPressTimeoutDraftChange = { longPressTimeoutDraft = it },
                                onLongPressTimeoutCommit = {
                                    onLongPressDragTimeoutChange(longPressTimeoutDraft.roundToInt())
                                },
                                onSelectPadLayout = onPadLayoutChange,
                                onSelectPadSpineSide = onPadSpineSideChange,
                                onNaturalScrollChange = onNaturalScrollChange,
                                onLongPressDragEnabledChange = onLongPressDragEnabledChange,
                            )
                        }
                        val keyboardCard: @Composable () -> Unit = {
                            KeyboardSettingsCard(
                                selectedLayout = settings.keyboardLayout,
                                selectedSplitThumbPad = settings.splitThumbPadPosition,
                                selectedModifier = settings.modifierBehavior,
                                enabled = loaded,
                                onSelectLayout = onKeyboardLayoutChange,
                                onSelectSplitThumbPad = onSplitThumbPadPositionChange,
                                onSelectModifier = onModifierBehaviorChange,
                            )
                        }
                        val feedbackCard: @Composable () -> Unit = {
                            FeedbackAndScreenCard(
                                settings = settings,
                                enabled = loaded,
                                onHapticsEnabledChange = onHapticsEnabledChange,
                                onKeypressPreviewEnabledChange = onKeypressPreviewEnabledChange,
                                onKeepScreenOnChange = onKeepScreenOnChange,
                            )
                        }
                        val restoreCard: @Composable () -> Unit = {
                            RestoreSettingsCard(
                                selected = settings.restoreTrigger,
                                permissions = restorePermissions,
                                notificationsBlocked = notificationsBlocked,
                                enabled = loaded,
                                onSelect = onSelectRestoreTrigger,
                                onOpenNotificationSettings = onOpenNotificationSettings,
                            )
                        }
                        val connectionCard: @Composable () -> Unit = {
                            ConnectionSettingsCard(
                                selectedMode = settings.backendMode,
                                enabled = loaded,
                                onSelectMode = onBackendModeChange,
                            )
                        }
                        val sessionCard: @Composable () -> Unit = {
                            SessionActionsCard(
                                enabled = sessionActionsEnabled,
                                onOpenDebugPanel = onOpenDebugPanel,
                                onReleaseAllInputs = onReleaseAllInputs,
                                onDisconnect = onDisconnect,
                            )
                        }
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
                                    touchpadCard()
                                    keyboardCard()
                                    connectionCard()
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(sectionSpacing),
                                ) {
                                    feedbackCard()
                                    restoreCard()
                                    sessionCard()
                                }
                            }
                        } else {
                            touchpadCard()
                            keyboardCard()
                            feedbackCard()
                            restoreCard()
                            connectionCard()
                            sessionCard()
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
                .background(FarraTheme.colors.scrim)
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
                shape = RoundedCornerShape(10.dp),
                color = FarraTheme.colors.well,
                contentColor = FarraTheme.colors.ink,
                border = BorderStroke(1.dp, FarraTheme.colors.bevel),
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "RESET SETTINGS?",
                        style = FarraTheme.typography.panelTitle,
                        color = FarraTheme.colors.ink,
                    )
                    Text(
                        text = "Restore touchpad, keyboard, feedback, screen, minimize & restore, and backend preferences to their defaults.",
                        style = FarraTheme.typography.body,
                        color = FarraTheme.colors.inkMod,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        DeckButton(label = "Cancel", onClick = onDismiss)
                        DeckButton(label = "Reset", onClick = onConfirm, style = DeckButtonStyle.PRIMARY)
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
            .height(46.dp)
            .deckBar()
            .padding(horizontal = 8.dp),
    ) {
        DeckButton(
            label = "← Back",
            onClick = onBack,
            minHeight = 36.dp,
            modifier = Modifier.align(Alignment.CenterStart),
        )

        Text(
            text = "SETTINGS",
            style = FarraTheme.typography.wordmark,
            color = FarraTheme.colors.ink,
            modifier = Modifier.align(Alignment.Center),
        )

        DeckButton(
            label = "Reset",
            onClick = onRequestReset,
            enabled = canReset,
            style = DeckButtonStyle.DANGER,
            minHeight = 36.dp,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun TouchpadSettingsCard(
    padLayout: PadLayout,
    padSpineSide: PadSpineSide,
    pointerSensitivity: Float,
    scrollSpeed: Float,
    longPressTimeoutMs: Float,
    pointerSensitivityInteractionSource: MutableInteractionSource,
    scrollSpeedInteractionSource: MutableInteractionSource,
    longPressTimeoutInteractionSource: MutableInteractionSource,
    naturalScroll: Boolean,
    longPressDragEnabled: Boolean,
    enabled: Boolean,
    onPointerSensitivityDraftChange: (Float) -> Unit,
    onPointerSensitivityCommit: () -> Unit,
    onScrollSpeedDraftChange: (Float) -> Unit,
    onScrollSpeedCommit: () -> Unit,
    onLongPressTimeoutDraftChange: (Float) -> Unit,
    onLongPressTimeoutCommit: () -> Unit,
    onSelectPadLayout: (PadLayout) -> Unit,
    onSelectPadSpineSide: (PadSpineSide) -> Unit,
    onNaturalScrollChange: (Boolean) -> Unit,
    onLongPressDragEnabledChange: (Boolean) -> Unit,
) {
    DeckPanel(title = "Touchpad", tag = "01") {
        SettingsSelector(
            title = "Pad Layout",
            options = PadLayout.entries,
            selected = padLayout,
            label = { it.label },
            note = padLayout.specNote,
            enabled = enabled,
            onSelect = onSelectPadLayout,
        )
        if (padLayout == PadLayout.VERTICAL_SPINE) {
            SettingsSelector(
                title = "Spine Side",
                options = PadSpineSide.entries,
                selected = padSpineSide,
                label = { it.label },
                note = padSpineSide.specNote,
                enabled = enabled,
                onSelect = onSelectPadSpineSide,
            )
        }
        DeckDivider()
        SettingsSliderRow(
            label = "Pointer Sensitivity",
            value = pointerSensitivity,
            valueRange = AppSettings.MIN_POINTER_SENSITIVITY..AppSettings.MAX_POINTER_SENSITIVITY,
            valueLabel = String.format(Locale.US, "%.2f×", pointerSensitivity),
            onValueChange = onPointerSensitivityDraftChange,
            onValueChangeFinished = onPointerSensitivityCommit,
            interactionSource = pointerSensitivityInteractionSource,
            enabled = enabled,
        )
        SettingsSliderRow(
            label = "Scroll Speed",
            value = scrollSpeed,
            valueRange = AppSettings.MIN_SCROLL_SPEED..AppSettings.MAX_SCROLL_SPEED,
            valueLabel = String.format(Locale.US, "%.2f×", scrollSpeed),
            onValueChange = onScrollSpeedDraftChange,
            onValueChangeFinished = onScrollSpeedCommit,
            interactionSource = scrollSpeedInteractionSource,
            enabled = enabled,
        )
        DeckDivider()
        SettingsSwitchRow(
            title = "Natural Scroll",
            subtitle = "Content follows two-finger movement direction",
            checked = naturalScroll,
            onCheckedChange = onNaturalScrollChange,
            enabled = enabled,
        )
        DeckDivider()
        SettingsSwitchRow(
            title = "Long-Press to Drag",
            subtitle = "Hold one finger, then move to drag with the left button",
            checked = longPressDragEnabled,
            onCheckedChange = onLongPressDragEnabledChange,
            enabled = enabled,
        )
        SettingsSliderRow(
            label = "Long-Press Delay",
            value = longPressTimeoutMs,
            valueRange = AppSettings.MIN_LONG_PRESS_DRAG_TIMEOUT_MS.toFloat()..
                AppSettings.MAX_LONG_PRESS_DRAG_TIMEOUT_MS.toFloat(),
            valueLabel = "${longPressTimeoutMs.roundToInt()} ms",
            steps = (AppSettings.MAX_LONG_PRESS_DRAG_TIMEOUT_MS - AppSettings.MIN_LONG_PRESS_DRAG_TIMEOUT_MS) /
                AppSettings.LONG_PRESS_DRAG_TIMEOUT_STEP_MS - 1,
            onValueChange = onLongPressTimeoutDraftChange,
            onValueChangeFinished = onLongPressTimeoutCommit,
            interactionSource = longPressTimeoutInteractionSource,
            enabled = enabled && longPressDragEnabled,
        )
    }
}

@Composable
private fun KeyboardSettingsCard(
    selectedLayout: KeyboardLayoutId,
    selectedSplitThumbPad: SplitThumbPadPosition,
    selectedModifier: ModifierBehavior,
    enabled: Boolean,
    onSelectLayout: (KeyboardLayoutId) -> Unit,
    onSelectSplitThumbPad: (SplitThumbPadPosition) -> Unit,
    onSelectModifier: (ModifierBehavior) -> Unit,
) {
    DeckPanel(title = "Keyboard", tag = "02") {
        SettingsSelector(
            title = "Layout",
            options = KeyboardLayoutId.entries,
            selected = selectedLayout,
            label = { it.label },
            note = selectedLayout.specNote,
            enabled = enabled,
            onSelect = onSelectLayout,
        )
        if (selectedLayout == KeyboardLayoutId.SPLIT_THUMB_HANDHELD) {
            SettingsSelector(
                title = "Split-Thumb Pad",
                options = SplitThumbPadPosition.entries,
                selected = selectedSplitThumbPad,
                label = { it.label },
                note = selectedSplitThumbPad.specNote,
                enabled = enabled,
                onSelect = onSelectSplitThumbPad,
            )
        }
        SettingsSelector(
            title = "Modifiers",
            options = ModifierBehavior.entries,
            selected = selectedModifier,
            label = { it.label },
            note = selectedModifier.specNote,
            enabled = enabled,
            onSelect = onSelectModifier,
        )
    }
}

@Composable
private fun <T> SettingsSelector(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    note: String,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    title: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) {
            Text(text = title, style = FarraTheme.typography.label)
        }
        DeckSegmentedControl(
            options = options,
            selected = selected,
            label = label,
            onSelect = onSelect,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        SpecNote(text = note)
    }
}

private val PadLayout.label: String
    get() = when (this) {
        PadLayout.BOTTOM -> "Bottom"
        PadLayout.VERTICAL_SPINE -> "Vertical Spine"
    }

private val PadLayout.specNote: String
    get() = when (this) {
        PadLayout.BOTTOM -> "Left + Right across the bottom"
        PadLayout.VERTICAL_SPINE -> "Left, scroll strip, Right in a side column"
    }

private val PadSpineSide.label: String
    get() = when (this) {
        PadSpineSide.LEFT -> "Left"
        PadSpineSide.RIGHT -> "Right"
    }

private val PadSpineSide.specNote: String
    get() = when (this) {
        PadSpineSide.LEFT -> "Buttons left · point with right thumb"
        PadSpineSide.RIGHT -> "Buttons right · point with left thumb"
    }

private val KeyboardLayoutId.label: String
    get() = when (this) {
        KeyboardLayoutId.THUMB_FIRST_HYBRID -> "Thumb-First"
        KeyboardLayoutId.MECHANICAL_65 -> "65% Mech"
        KeyboardLayoutId.SPLIT_THUMB_HANDHELD -> "Split-Thumb"
    }

private val KeyboardLayoutId.specNote: String
    get() = when (this) {
        KeyboardLayoutId.THUMB_FIRST_HYBRID -> "10-key rows · symbols + arrows on !#1"
        KeyboardLayoutId.MECHANICAL_65 -> "13u deck · fixed arrows · F1–F12 on Sym"
        KeyboardLayoutId.SPLIT_THUMB_HANDHELD -> "Open center gap · F1–F12 on !#1"
    }

private val SplitThumbPadPosition.label: String
    get() = when (this) {
        SplitThumbPadPosition.TOP -> "Top"
        SplitThumbPadPosition.CENTER -> "Center"
    }

private val SplitThumbPadPosition.specNote: String
    get() = when (this) {
        SplitThumbPadPosition.TOP -> "Pad strip above the keys"
        SplitThumbPadPosition.CENTER -> "Pad + clicks in the center gap · taller keys"
    }

private val ModifierBehavior.label: String
    get() = when (this) {
        ModifierBehavior.HOLD -> "Hold"
        ModifierBehavior.STICKY -> "Sticky"
    }

private val ModifierBehavior.specNote: String
    get() = when (this) {
        ModifierBehavior.HOLD -> "Active only while held"
        ModifierBehavior.STICKY -> "Tap latches for next key · hold to chord"
    }

@Composable
private fun SessionActionsCard(
    enabled: Boolean,
    onOpenDebugPanel: () -> Unit,
    onReleaseAllInputs: () -> Unit,
    onDisconnect: () -> Unit,
) {
    DeckPanel(title = "Session", tag = "06") {
        Text(
            text = if (enabled) {
                "Tools for the active connection."
            } else {
                "Available while connected."
            },
            style = FarraTheme.typography.body,
            color = FarraTheme.colors.inkDim,
        )
        DeckButton(
            label = "Debug Panel",
            onClick = onOpenDebugPanel,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        DeckButton(
            label = "Release All Inputs",
            onClick = onReleaseAllInputs,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
        DeckButton(
            label = "Disconnect",
            onClick = onDisconnect,
            enabled = enabled,
            style = DeckButtonStyle.DANGER,
            modifier = Modifier.fillMaxWidth(),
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
    DeckPanel(title = "Feedback & Screen", tag = "03") {
        SettingsSwitchRow(
            title = "Haptic Feedback",
            subtitle = "Touchpad taps, clicks, and key presses",
            checked = settings.hapticsEnabled,
            onCheckedChange = onHapticsEnabledChange,
            enabled = enabled,
        )
        DeckDivider()
        SettingsSwitchRow(
            title = "Keypress Preview",
            subtitle = "Show a bubble above each key while typing",
            checked = settings.keypressPreviewEnabled,
            onCheckedChange = onKeypressPreviewEnabledChange,
            enabled = enabled,
        )
        DeckDivider()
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
    DeckPanel(title = "Minimize & Restore", tag = "04") {
        SettingsSelector(
            options = RestoreTrigger.entries,
            selected = selected,
            label = { it.label },
            note = selected.specNote,
            enabled = enabled,
            onSelect = onSelect,
        )
        val hint = when {
            missingPermission && selected == RestoreTrigger.NOTIFICATION ->
                "Notification permission is off. Minimize falls back to None."
            missingPermission -> "Overlay permission is off. Minimize falls back to None."
            notificationsBlocked -> "Notifications are blocked for Farra."
            else -> null
        }
        if (hint != null) {
            Text(
                text = hint,
                style = FarraTheme.typography.body,
                color = FarraTheme.colors.warning,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            ) {
                if (missingPermission) {
                    DeckButton(
                        label = "Grant",
                        onClick = { onSelect(selected) },
                        enabled = enabled,
                        minHeight = 36.dp,
                    )
                }
                if (notificationsBlocked || (selected == RestoreTrigger.NOTIFICATION && missingPermission)) {
                    DeckButton(
                        label = "Open Settings",
                        onClick = onOpenNotificationSettings,
                        minHeight = 36.dp,
                    )
                }
            }
        }
    }
}

private val RestoreTrigger.specNote: String
    get() = when (this) {
        RestoreTrigger.NONE -> "Reopen from Recents or launcher icon"
        RestoreTrigger.NOTIFICATION -> "Silent shade alert with Restore + Quit"
        RestoreTrigger.FLOATING_PILL -> "Draggable button on bottom screen"
    }

@Composable
private fun ConnectionSettingsCard(
    selectedMode: BackendMode,
    enabled: Boolean,
    onSelectMode: (BackendMode) -> Unit,
) {
    DeckPanel(title = "Connection", tag = "05") {
        BackendModeSelector(
            selectedMode = selectedMode,
            onSelectMode = onSelectMode,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    steps: Int = 0,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = FarraTheme.typography.label)
            Text(
                text = valueLabel,
                style = FarraTheme.typography.value,
                color = FarraTheme.colors.accent,
            )
        }
        DeckFader(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            interactionSource = interactionSource,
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
            Text(text = title, style = FarraTheme.typography.label)
            Text(
                text = subtitle,
                style = FarraTheme.typography.body,
                color = FarraTheme.colors.inkDim,
            )
        }
        DeckSwitch(checked = checked, enabled = enabled)
    }
}
