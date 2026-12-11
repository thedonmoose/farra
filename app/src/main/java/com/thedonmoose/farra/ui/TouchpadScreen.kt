package com.thedonmoose.farra.ui

import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.settings.AppSettings
import com.thedonmoose.farra.shizuku.BackendMode
import com.thedonmoose.farra.shizuku.BackendUiState
import com.thedonmoose.farra.shizuku.ConnectionState
import com.thedonmoose.farra.touchpad.TouchpadAction
import com.thedonmoose.farra.touchpad.TouchpadActionListener
import com.thedonmoose.farra.touchpad.TouchpadSurfaceView
import com.thedonmoose.farra.uhid.HidDescriptors

enum class InputMode {
    PAD,
    KEYS,
}

private val ScreenBackground = Color(0xFF101217)
private val TopBarBackground = Color(0xFF161922)
private val DividerColor = Color(0xFF272D3D)
private val KeysDividerColor = Color(0xFF232836)
private val SwitcherBackground = Color(0xFF0D0F14)
private val SwitcherBorder = Color(0xFF252B39)
private val SwitcherActiveBackground = Color(0xFF2563EB)
private val SwitcherInactiveText = Color(0xFF8B95A7)
private val ButtonIdleBackground = Color(0xFF171B24)
private val ButtonPressedBackground = Color(0xFF23324D)
private val ButtonPressedBorder = Color(0xFF38BDF8)
private val ActiveDotGreen = Color(0xFF4ADE80)
private val TopBarPillBackground = Color(0xFF202636)
private val TopBarPillBorder = Color(0xFF323B52)
private val SheetBackground = Color(0xFF131720)

private class TouchpadViewHolder(var view: TouchpadSurfaceView? = null)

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
    onOpenSettings: () -> Unit,
    onMinimize: () -> Unit,
    onQuit: () -> Unit,
    onSelectBackendMode: (BackendMode) -> Unit,
    onTouchpadAction: (TouchpadAction) -> Unit,
    onKeyboardAction: (KeyboardAction) -> Unit,
    onButtonHeld: (buttonMask: Int, down: Boolean) -> Unit,
    onReleaseAll: () -> Unit,
    onDisconnect: () -> Unit,
    uhidCallbacks: UhidDebugCallbacks,
) {
    var showOverflowMenu by remember { mutableStateOf(false) }
    val touchpadHolder = remember { TouchpadViewHolder() }
    val keypressPreviewState = remember { KeypressPreviewState() }
    val currentOnTouchpadAction by rememberUpdatedState(onTouchpadAction)
    val lifecycleOwner = LocalLifecycleOwner.current
    val inputEnabled = connected.uhid.uhidReady && !showOverflowMenu && !showDebugSheet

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
            .background(ScreenBackground),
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
                showOverflowMenu = false
                onShowDebugSheetChange(false)
                touchpadHolder.view?.resetInput()
                onReleaseAll()
            }
            TouchpadTopBar(
                inputMode = inputMode,
                onMinimize = {
                    prepareForExit()
                    onMinimize()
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
                showOverflowMenu = showOverflowMenu,
                onOpenSettings = {
                    showOverflowMenu = false
                    onShowDebugSheetChange(false)
                    touchpadHolder.view?.resetInput()
                    onReleaseAll()
                    onOpenSettings()
                },
                onOpenDebug = {
                    showOverflowMenu = false
                    touchpadHolder.view?.resetInput()
                    onShowDebugSheetChange(true)
                },
                onToggleOverflow = {
                    touchpadHolder.view?.resetInput()
                    showOverflowMenu = !showOverflowMenu
                },
                onDismissOverflow = { showOverflowMenu = false },
                onReleaseAll = {
                    showOverflowMenu = false
                    touchpadHolder.view?.resetInput()
                    onReleaseAll()
                },
                onDisconnect = {
                    showOverflowMenu = false
                    onShowDebugSheetChange(false)
                    touchpadHolder.view?.resetInput()
                    onDisconnect()
                },
            )

            HorizontalDivider(thickness = 1.dp, color = DividerColor)

            AndroidView(
                modifier = Modifier
                    .weight(if (inputMode == InputMode.PAD) 1f else 0.42f)
                    .fillMaxWidth()
                    .clipToBounds(),
                factory = { context ->
                    TouchpadSurfaceView(context).also { view ->
                        touchpadHolder.view = view
                        view.actionListener = TouchpadActionListener { action ->
                            currentOnTouchpadAction(action)
                        }
                        view.updateSettings(
                            pointerBaseSensitivity = settings.pointerSensitivity,
                            scrollSpeed = settings.scrollSpeed,
                            naturalScroll = settings.naturalScroll,
                            hapticsEnabled = settings.hapticsEnabled,
                        )
                        view.isEnabled = inputEnabled
                        view.importantForAccessibility = if (showDebugSheet) {
                            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        } else {
                            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                        }
                    }
                },
                update = { view ->
                    touchpadHolder.view = view
                    view.updateSettings(
                        pointerBaseSensitivity = settings.pointerSensitivity,
                        scrollSpeed = settings.scrollSpeed,
                        naturalScroll = settings.naturalScroll,
                        hapticsEnabled = settings.hapticsEnabled,
                    )
                    if (view.isEnabled != inputEnabled) {
                        view.isEnabled = inputEnabled
                    }
                    val targetAccessibility = if (showDebugSheet) {
                        View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    } else {
                        View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                    }
                    if (view.importantForAccessibility != targetAccessibility) {
                        view.importantForAccessibility = targetAccessibility
                    }
                },
                onRelease = { view ->
                    view.resetInput()
                    view.actionListener = null
                    if (touchpadHolder.view === view) {
                        touchpadHolder.view = null
                    }
                },
            )

            when (inputMode) {
                InputMode.PAD -> {
                    HorizontalDivider(thickness = 1.dp, color = DividerColor)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                    ) {
                        RawMouseButtonPanel(
                            label = "Left",
                            subtitle = "hold to drag",
                            buttonMask = HidDescriptors.BUTTON_LEFT,
                            heldButtonsMask = connected.uhid.heldButtonsMask,
                            enabled = inputEnabled,
                            hapticsEnabled = settings.hapticsEnabled,
                            onButtonChanged = { down -> onButtonHeld(HidDescriptors.BUTTON_LEFT, down) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                        VerticalDivider(thickness = 1.dp, color = DividerColor)
                        RawMouseButtonPanel(
                            label = "Right",
                            subtitle = null,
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
                    HorizontalDivider(thickness = 1.dp, color = KeysDividerColor)

                    PhysicalKeyboardView(
                        enabled = inputEnabled,
                        onKeyboardAction = onKeyboardAction,
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxWidth(),
                        hapticsEnabled = settings.hapticsEnabled,
                        keypressPreviewEnabled = settings.keypressPreviewEnabled,
                        previewState = keypressPreviewState,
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .displayCutoutPadding(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = SheetBackground,
                contentColor = MaterialTheme.colorScheme.onSurface,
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF475569)),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Debug Panel",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.semantics { contentDescription = "Close debug panel" },
                        ) {
                            Text("Close")
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = DividerColor)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .padding(bottom = 12.dp),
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
    inputMode: InputMode,
    onMinimize: () -> Unit,
    onQuit: () -> Unit,
    onSelectMode: (InputMode) -> Unit,
    showOverflowMenu: Boolean,
    onOpenSettings: () -> Unit,
    onOpenDebug: () -> Unit,
    onToggleOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onReleaseAll: () -> Unit,
    onDisconnect: () -> Unit,
) {
    TopBarLayout(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(TopBarBackground)
            .padding(start = 14.dp, end = 6.dp),
        start = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ActiveDotGreen),
                )
                Text(
                    text = "Farra",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF1F5F9),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        },
        center = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MinimizeButton(onClick = onMinimize)
                InputModeSwitcher(
                    inputMode = inputMode,
                    onSelectMode = onSelectMode,
                )
                QuitButton(onClick = onQuit)
            }
        },
        end = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TopBarPillBackground,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, TopBarPillBorder, RoundedCornerShape(999.dp))
                        .clickable(role = Role.Button, onClick = onOpenSettings),
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE2E8F0),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                Box {
                    IconButton(
                        onClick = onToggleOverflow,
                        modifier = Modifier
                            .size(36.dp)
                            .semantics { contentDescription = "More options" },
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .size(3.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFCBD5E1)),
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = onDismissOverflow,
                        properties = PopupProperties(focusable = false),
                    ) {
                        DropdownMenuItem(
                            text = { Text("Debug Panel") },
                            onClick = onOpenDebug,
                        )
                        DropdownMenuItem(
                            text = { Text("Release All Inputs") },
                            onClick = onReleaseAll,
                        )
                        DropdownMenuItem(
                            text = { Text("Disconnect") },
                            onClick = onDisconnect,
                        )
                    }
                }
            }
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
private fun InputModeSwitcher(
    inputMode: InputMode,
    onSelectMode: (InputMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(SwitcherBackground)
            .border(1.dp, SwitcherBorder, CircleShape)
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        InputModeTab(
            label = "Pad",
            selected = inputMode == InputMode.PAD,
            onClick = { onSelectMode(InputMode.PAD) },
        )
        InputModeTab(
            label = "Keys",
            selected = inputMode == InputMode.KEYS,
            onClick = { onSelectMode(InputMode.KEYS) },
        )
    }
}

@Composable
private fun InputModeTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) SwitcherActiveBackground else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Color.White else SwitcherInactiveText,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun RawMouseButtonPanel(
    label: String,
    subtitle: String?,
    buttonMask: Int,
    heldButtonsMask: Int,
    enabled: Boolean,
    hapticsEnabled: Boolean,
    onButtonChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var localPressed by remember { mutableStateOf(false) }
    val currentOnButtonChanged by rememberUpdatedState(onButtonChanged)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    fun releaseLocalPress() {
        if (localPressed) {
            localPressed = false
            currentOnButtonChanged(false)
        }
    }

    DisposableEffect(buttonMask, enabled) {
        if (!enabled) {
            releaseLocalPress()
        }
        onDispose {
            releaseLocalPress()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                releaseLocalPress()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(view) {
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (!hasFocus) {
                releaseLocalPress()
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }

    val isPressed = enabled && (localPressed || (heldButtonsMask and buttonMask) != 0)
    val backgroundColor = if (isPressed) ButtonPressedBackground else ButtonIdleBackground
    val titleColor = if (isPressed) Color(0xFF93C5FD) else Color(0xFFE2E8F0)

    Box(
        modifier = modifier
            .background(backgroundColor)
            .semantics {
                role = Role.Button
                contentDescription = label
                if (!enabled) {
                    disabled()
                } else {
                    onClick(label = label) {
                        if (!currentEnabled) return@onClick false
                        if (currentHapticsEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        currentOnButtonChanged(true)
                        currentOnButtonChanged(false)
                        true
                    }
                }
            }
            .pointerInput(buttonMask, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    localPressed = true
                    if (currentHapticsEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    currentOnButtonChanged(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        releaseLocalPress()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (isPressed) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(ButtonPressedBorder),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = titleColor,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPressed) Color(0xFFBAE6FD) else Color(0xFF64748B),
                )
            }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetadataCell(label = "Backend", value = connected.backend.displayName)
                MetadataCell(label = "Mode", value = uiState.mode.label)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetadataCell(label = "Identity", value = connected.identityDisplayName())
                MetadataCell(label = "UID / PID", value = "${connected.uid} / ${connected.pid}")
                MetadataCell(
                    label = if (connected.shizukuVersion != null) "API" else "Transport",
                    value = connected.shizukuVersion?.let { "v$it" } ?: "uinput",
                )
            }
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
}

@Composable
private fun MetadataCell(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}
