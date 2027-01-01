package com.thedonmoose.farra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.keyboard.KeyboardLayouts
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.settings.KeyboardLayoutId
import com.thedonmoose.farra.settings.PadLayout
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckBar

internal val TouchpadTopBarHeight = 46.dp

enum class InputMode {
    PAD,
    KEYS,
}

@Composable
fun TouchpadScreen(
    uiState: BackendUiState,
    connected: ConnectionState.Connected,
    settings: AppSettings,
    loaded: Boolean,
    inputMode: InputMode,
    showDebugSheet: Boolean,
    onShowDebugSheetChange: (Boolean) -> Unit,
    onInputModeChange: (InputMode) -> Unit,
    onOpenSettings: (() -> Unit)?,
    onMinimize: (() -> Unit)?,
    onQuit: () -> Unit,
    onSelectBackendMode: (BackendMode) -> Unit,
    onTouchpadAction: (TouchpadAction) -> Unit,
    onKeyboardAction: (KeyboardAction) -> Unit,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    onReleaseAll: () -> Unit,
    uhidCallbacks: UhidDebugCallbacks,
    capsLockOn: Boolean = false,
    brandLedColor: Color = FarraTheme.colors.success,
) {
    val touchpadHolder = remember { TouchpadViewHolder() }
    val keypressPreviewState = remember { KeypressPreviewState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val inputEnabled = connected.uhid.uhidReady && !showDebugSheet
    val colors = FarraTheme.colors
    val centerSpineActive = inputMode == InputMode.KEYS &&
        settings.keyboardLayout == KeyboardLayoutId.SPLIT_THUMB_HANDHELD

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                touchpadHolder.view?.resetInput()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.chassis),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showDebugSheet) {
                        Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    } else {
                        Modifier
                    },
                )
                .systemBarsPadding()
                .displayCutoutPadding(),
        ) {
            val prepareForExit = {
                onShowDebugSheetChange(false)
                touchpadHolder.view?.resetInput()
                onReleaseAll()
            }
            TouchpadTopBar(
                brandLedColor = brandLedColor,
                inputMode = inputMode,
                onMinimize = onMinimize?.let { minimize ->
                    {
                        prepareForExit()
                        minimize()
                    }
                },
                onQuit = {
                    prepareForExit()
                    onQuit()
                },
                onSelectMode = { nextMode ->
                    if (nextMode != inputMode) {
                        touchpadHolder.view?.resetInput()
                        onReleaseAll()
                        onInputModeChange(nextMode)
                    }
                },
                onOpenSettings = onOpenSettings?.let { openSettings ->
                    {
                        onShowDebugSheetChange(false)
                        touchpadHolder.view?.resetInput()
                        onReleaseAll()
                        openSettings()
                    }
                },
            )
            if (inputMode == InputMode.PAD && settings.padLayout != PadLayout.BOTTOM) {
                VerticalSpinePad(
                    settings = settings,
                    heldButtonsMask = connected.uhid.heldButtonsMask,
                    enabled = inputEnabled,
                    hiddenFromAccessibility = showDebugSheet,
                    holder = touchpadHolder,
                    onTouchpadAction = onTouchpadAction,
                    onButtonHeld = onButtonHeld,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
                return@Column
            }

            if (!centerSpineActive) {
                TouchpadPane(
                    settings = settings,
                    enabled = inputEnabled,
                    hiddenFromAccessibility = showDebugSheet,
                    holder = touchpadHolder,
                    onTouchpadAction = onTouchpadAction,
                    modifier = Modifier
                        .weight(if (inputMode == InputMode.PAD) 1f else 0.42f)
                        .fillMaxWidth(),
                )
            }

            when (inputMode) {
                InputMode.PAD -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                            .padding(horizontal = 3.dp),
                    ) {
                        RawMouseButtonPanel(
                            label = "Left",
                            buttonMask = HidDescriptors.BUTTON_LEFT,
                            heldButtonsMask = connected.uhid.heldButtonsMask,
                            enabled = inputEnabled,
                            hapticsEnabled = settings.hapticsEnabled,
                            onButtonChanged = { down -> onButtonHeld(HidDescriptors.BUTTON_LEFT, down) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        RawMouseButtonPanel(
                            label = "Right",
                            buttonMask = HidDescriptors.BUTTON_RIGHT,
                            heldButtonsMask = connected.uhid.heldButtonsMask,
                            enabled = inputEnabled,
                            hapticsEnabled = settings.hapticsEnabled,
                            onButtonChanged = { down -> onButtonHeld(HidDescriptors.BUTTON_RIGHT, down) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
                InputMode.KEYS -> {
                    val keyboardLayout = remember(settings.keyboardLayout) {
                        KeyboardLayouts.forId(settings.keyboardLayout)
                    }
                    PhysicalKeyboardView(
                        enabled = inputEnabled,
                        onKeyboardAction = onKeyboardAction,
                        modifier = Modifier
                            .weight(if (centerSpineActive) 1f else 0.58f)
                            .fillMaxWidth()
                            .padding(top = if (centerSpineActive) 6.dp else 0.dp),
                        keyboardLayout = keyboardLayout,
                        hapticsEnabled = settings.hapticsEnabled,
                        keypressPreviewEnabled = settings.keypressPreviewEnabled,
                        previewState = keypressPreviewState,
                        modifierBehavior = settings.modifierBehavior,
                        capsLockOn = capsLockOn,
                        onTypingKey = { eventTimeMs -> touchpadHolder.view?.onTyping(eventTimeMs) },
                        centerSpine = if (centerSpineActive) {
                            { spineModifier ->
                                CenterSpine(
                                    settings = settings,
                                    heldButtonsMask = connected.uhid.heldButtonsMask,
                                    enabled = inputEnabled,
                                    hiddenFromAccessibility = showDebugSheet,
                                    holder = touchpadHolder,
                                    onTouchpadAction = onTouchpadAction,
                                    onButtonHeld = onButtonHeld,
                                    modifier = spineModifier,
                                )
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        if (inputMode == InputMode.KEYS) {
            KeypressPreviewOverlay(state = keypressPreviewState)
        }

        if (showDebugSheet) {
            BackHandler(enabled = true) { onShowDebugSheetChange(false) }
            DebugSheetOverlay(
                uiState = uiState,
                connected = connected,
                loaded = loaded,
                onSelectBackendMode = onSelectBackendMode,
                uhidCallbacks = uhidCallbacks,
                onDismiss = { onShowDebugSheetChange(false) },
            )
        }
    }
}

@Composable
private fun DebugSheetOverlay(
    uiState: BackendUiState,
    connected: ConnectionState.Connected,
    loaded: Boolean,
    onSelectBackendMode: (BackendMode) -> Unit,
    uhidCallbacks: UhidDebugCallbacks,
    onDismiss: () -> Unit,
) {
    val scrimInteraction = remember { MutableInteractionSource() }
    val overlayFocusRequester = remember { FocusRequester() }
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .displayCutoutPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            LaunchedEffect(Unit) {
                overlayFocusRequester.requestFocus()
            }
            Surface(
                shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
                color = FarraTheme.colors.chassis,
                contentColor = FarraTheme.colors.ink,
                border = BorderStroke(1.dp, FarraTheme.colors.border),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.88f)
                    .focusRequester(overlayFocusRequester)
                    .focusable()
                    .semantics {
                        paneTitle = "HID Debug"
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
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .deckBar()
                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "DEBUG PANEL",
                            style = FarraTheme.typography.panelTitle,
                            color = FarraTheme.colors.ink,
                        )
                        DeckButton(
                            label = "Close",
                            onClick = onDismiss,
                            minHeight = 36.dp,
                            modifier = Modifier.semantics { contentDescription = "Close debug panel" },
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ConnectionMetadataCard(
                            uiState = uiState,
                            connected = connected,
                            loaded = loaded,
                            onSelectBackendMode = onSelectBackendMode,
                        )
                        UhidDebugPanel(
                            uhid = connected.uhid,
                            callbacks = uhidCallbacks,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TouchpadTopBar(
    brandLedColor: Color,
    inputMode: InputMode,
    onMinimize: (() -> Unit)?,
    onQuit: () -> Unit,
    onSelectMode: (InputMode) -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    TopBarLayout(
        modifier = Modifier
            .fillMaxWidth()
            .height(TouchpadTopBarHeight)
            .deckBar()
            .padding(start = 14.dp, end = 4.dp),
        start = {
            BrandCluster(ledColor = brandLedColor)
        },
        center = {
            DeckSegmentedControl(
                options = InputMode.entries,
                selected = inputMode,
                label = { it.name },
                onSelect = onSelectMode,
                role = Role.Tab,
                height = 36.dp,
                segmentWidth = 62.dp,
                showLed = true,
            )
        },
        end = {
            TopBarActions(
                onMinimize = onMinimize,
                onOpenSettings = onOpenSettings,
                onQuit = onQuit,
            )
        },
    )
}

@Composable
private fun TopBarLayout(
    start: @Composable () -> Unit,
    center: @Composable () -> Unit,
    end: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            Box(contentAlignment = Alignment.CenterStart) { start() }
            Box(contentAlignment = Alignment.Center) { center() }
            Box(contentAlignment = Alignment.CenterEnd) { end() }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val startPlaceable = measurables[0].measure(loose)
        val endPlaceable = measurables[2].measure(loose)
        val centerMaxWidth = (constraints.maxWidth - startPlaceable.width - endPlaceable.width).coerceAtLeast(0)
        val centerPlaceable = measurables[1].measure(loose.copy(maxWidth = centerMaxWidth))
        val height = constraints.maxHeight
        val centeredX = (constraints.maxWidth - centerPlaceable.width) / 2
        val minCenterX = startPlaceable.width
        val maxCenterX = (constraints.maxWidth - endPlaceable.width - centerPlaceable.width).coerceAtLeast(minCenterX)
        layout(constraints.maxWidth, height) {
            startPlaceable.placeRelative(0, (height - startPlaceable.height) / 2)
            centerPlaceable.placeRelative(
                centeredX.coerceIn(minCenterX, maxCenterX),
                (height - centerPlaceable.height) / 2,
            )
            endPlaceable.placeRelative(
                constraints.maxWidth - endPlaceable.width,
                (height - endPlaceable.height) / 2,
            )
        }
    }
}

@Composable
private fun ConnectionMetadataCard(
    uiState: BackendUiState,
    connected: ConnectionState.Connected,
    loaded: Boolean,
    onSelectBackendMode: (BackendMode) -> Unit,
) {
    DeckPanel(title = "Connection") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DeckMetaCell(
                label = "Backend",
                value = connected.backend.displayName,
                modifier = Modifier.weight(2f),
            )
            DeckMetaCell(label = "Mode", value = uiState.mode.label, modifier = Modifier.weight(1f))
        }
        ConnectionIdentityRow(connected = connected)
        BackendModeSelector(
            selectedMode = uiState.mode,
            onSelectMode = onSelectBackendMode,
            enabled = loaded,
        )
        uiState.fallbackDiagnostic?.let { diagnostic ->
            FallbackDiagnosticBanner(diagnostic = diagnostic)
        }
    }
}
