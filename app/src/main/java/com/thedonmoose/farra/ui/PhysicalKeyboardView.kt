package com.thedonmoose.farra.ui

import android.view.HapticFeedbackConstants
import android.os.SystemClock
import android.view.ViewTreeObserver
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.thedonmoose.farra.keyboard.KeyBehavior
import com.thedonmoose.farra.keyboard.KeyGridGeometry
import com.thedonmoose.farra.keyboard.KeyRow
import com.thedonmoose.farra.keyboard.KeySpec
import com.thedonmoose.farra.keyboard.KeyStyle
import com.thedonmoose.farra.keyboard.isShiftKey
import com.thedonmoose.farra.keyboard.resolveKeyLabel
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.keyboard.KeyboardEngine
import com.thedonmoose.farra.keyboard.KeyboardLayout
import com.thedonmoose.farra.keyboard.KeyboardLayouts
import com.thedonmoose.farra.keyboard.KeypressPreviewBubble
import com.thedonmoose.farra.keyboard.KeypressPreviewGeometry
import com.thedonmoose.farra.keyboard.KeypressPreviewTracker
import com.thedonmoose.farra.keyboard.PreviewRect
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.thedonmoose.farra.settings.ModifierBehavior
import kotlin.math.roundToInt

private val KeyboardPanelBackground = Color(0xFF181A1F)
private val KeyStandardBg = Color(0xFF2F333D)
private val KeyStandardPressedBg = Color(0xFF474E61)
private val KeyStandardLabel = Color(0xFFEEF1F6)
private val KeyNumberBg = Color(0xFF262A33)
private val KeyNumberPressedBg = Color(0xFF3B4252)
private val KeyNumberLabel = Color(0xFFD7DCE6)
private val KeyNumberHint = Color(0xFF6B768A)
private val KeyModifierBg = Color(0xFF222630)
private val KeyModifierPressedBg = Color(0xFF2563EB)
private val KeyModifierLabel = Color(0xFFB7C2D4)
private val KeyNavBg = Color(0xFF24334D)
private val KeyNavPressedBg = Color(0xFF2563EB)
private val KeyNavBorder = Color(0x3860A5FA)
private val KeyNavLabel = Color(0xFF93C5FD)
private val KeyPillBg = Color(0xFF272D3B)
private val KeyPillPressedBg = Color(0xFF3C465E)
private val KeyPillLabel = Color(0xFFD7E0EF)
private val KeyEnterBg = Color(0xFF2C5296)
private val KeyEnterPressedBg = Color(0xFF3B6AC2)
private val KeyEnterLabel = Color(0xFFEFF6FF)
private val KeySpaceLabel = Color(0xFF7C8596)
private const val PreviewGapDp = 2
private const val PreviewEdgeMarginDp = 4
private val KeyRoundedShape = RoundedCornerShape(6.dp)

@Stable
class KeypressPreviewState {
    var bubbles by mutableStateOf<List<KeypressPreviewBubble>>(emptyList())
        internal set
}

private class SecondaryTypedHandler {
    var handler: (KeySpec, String) -> Unit = { _, _ -> }
}

private class LongPressJobHolder {
    var job: Job? = null
}

private class PointerIdTracker {
    val active = HashMap<Long, Int>()
    var nextId = 0

    fun getOrAllocate(rawId: Long): Int =
        active.getOrPut(rawId) { nextId++ }
}

internal data class PlacedKey(
    val rowIndex: Int,
    val startCol: Int,
    val key: KeySpec,
)

private data class KeyVisualSpec(
    val background: Color,
    val pressedBackground: Color,
    val labelColor: Color,
    val pressedLabelColor: Color,
    val fontSize: TextUnit,
    val fontWeight: FontWeight,
    val shape: androidx.compose.ui.graphics.Shape,
    val borderColor: Color? = null,
)

@Composable
fun PhysicalKeyboardView(
    enabled: Boolean,
    onKeyboardAction: (KeyboardAction) -> Unit,
    modifier: Modifier = Modifier,
    keyboardLayout: KeyboardLayout = KeyboardLayouts.THUMB_FIRST_HYBRID,
    hapticsEnabled: Boolean = true,
    keypressPreviewEnabled: Boolean = false,
    previewState: KeypressPreviewState? = null,
    modifierBehavior: ModifierBehavior = ModifierBehavior.HOLD,
    capsLockOn: Boolean = false,
) {
    key(keyboardLayout.id) {
        PhysicalKeyboardContent(
            enabled = enabled,
            onKeyboardAction = onKeyboardAction,
            modifier = modifier,
            keyboardLayout = keyboardLayout,
            hapticsEnabled = hapticsEnabled,
            keypressPreviewEnabled = keypressPreviewEnabled,
            previewState = previewState,
            modifierBehavior = modifierBehavior,
            capsLockOn = capsLockOn,
        )
    }
}

@Composable
private fun PhysicalKeyboardContent(
    enabled: Boolean,
    onKeyboardAction: (KeyboardAction) -> Unit,
    modifier: Modifier,
    keyboardLayout: KeyboardLayout,
    hapticsEnabled: Boolean,
    keypressPreviewEnabled: Boolean,
    previewState: KeypressPreviewState?,
    modifierBehavior: ModifierBehavior,
    capsLockOn: Boolean,
) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnAction by rememberUpdatedState(onKeyboardAction)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val secondaryTypedHandler = remember { SecondaryTypedHandler() }
    val engine = remember {
        KeyboardEngine(
            layout = keyboardLayout,
            listener = { action -> latestOnAction(action) },
            stickyModifiers = modifierBehavior == ModifierBehavior.STICKY,
            capsLockOn = capsLockOn,
            onSecondaryTyped = { key, label -> secondaryTypedHandler.handler(key, label) },
        )
    }
    SideEffect {
        engine.capsLockOn = capsLockOn
    }
    var snapshot by remember { mutableStateOf(engine.snapshot) }
    val pointerTracker = remember { PointerIdTracker() }
    val currentPreviewState by rememberUpdatedState(previewState)
    val currentCapsLockOn by rememberUpdatedState(capsLockOn)
    val currentPreviewEnabled by rememberUpdatedState(enabled && keypressPreviewEnabled)
    val previewTracker = remember { KeypressPreviewTracker() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var lingerJob: Job? = null
    val longPressJobHolder = remember { LongPressJobHolder() }
    var gridOrigin by remember { mutableStateOf(Offset.Zero) }
    var gridSize by remember { mutableStateOf(IntSize.Zero) }

    fun publishPreviews() {
        val state = currentPreviewState ?: return
        if (previewTracker.isEmpty || gridSize.width <= 0 || gridSize.height <= 0) {
            if (state.bubbles.isNotEmpty()) state.bubbles = emptyList()
            return
        }
        val rows = engine.currentRows()
        val visible = previewTracker.visibleKeyIds
        val container = PreviewRect(
            left = gridOrigin.x,
            top = gridOrigin.y,
            width = gridSize.width.toFloat(),
            height = gridSize.height.toFloat(),
        )
        val gapPx = with(density) { PreviewGapDp.dp.toPx() }
        val marginPx = with(density) { PreviewEdgeMarginDp.dp.toPx() }
        state.bubbles = buildPlacedKeys(rows)
            .filter { it.key.id in visible }
            .map { placed ->
                val cell = KeyGridGeometry.cellBounds(
                    rowIndex = placed.rowIndex,
                    rowCount = rows.size,
                    startCol = placed.startCol,
                    colSpan = placed.key.colSpan,
                    totalCols = rows[placed.rowIndex].totalCols,
                    widthPx = gridSize.width,
                    heightPx = gridSize.height,
                )
                val keyBounds = cell.copy(left = cell.left + gridOrigin.x, top = cell.top + gridOrigin.y)
                KeypressPreviewBubble(
                    keyId = placed.key.id,
                    label = previewTracker.labelFor(placed.key.id) ?: placed.key.label,
                    bounds = KeypressPreviewGeometry.bubbleBounds(
                        key = keyBounds,
                        container = container,
                        gapPx = gapPx,
                        edgeMarginPx = marginPx,
                    ),
                )
            }
    }

    fun scheduleLingerExpiry() {
        lingerJob?.cancel()
        val deadline = previewTracker.nextDeadlineMs() ?: return
        lingerJob = scope.launch {
            delay((deadline - SystemClock.uptimeMillis()).coerceAtLeast(0L))
            previewTracker.expire(SystemClock.uptimeMillis())
            publishPreviews()
            scheduleLingerExpiry()
        }
    }

    fun scheduleLongPress() {
        longPressJobHolder.job?.cancel()
        longPressJobHolder.job = null
        val delayMs = engine.longPressDelayMs() ?: return
        longPressJobHolder.job = scope.launch {
            delay(delayMs)
            engine.fireDueLongPresses()
            snapshot = engine.snapshot
            scheduleLongPress()
        }
    }

    secondaryTypedHandler.handler = { key, label ->
        if (currentHapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        if (currentPreviewEnabled && previewTracker.overrideLabel(key.id, label)) {
            publishPreviews()
        }
    }

    fun clearPreviews() {
        lingerJob?.cancel()
        lingerJob = null
        previewTracker.clear()
        publishPreviews()
    }

    fun resetKeyboard() {
        pointerTracker.active.clear()
        longPressJobHolder.job?.cancel()
        longPressJobHolder.job = null
        engine.reset()
        snapshot = engine.snapshot
        clearPreviews()
    }

    LaunchedEffect(modifierBehavior) {
        engine.stickyModifiers = modifierBehavior == ModifierBehavior.STICKY
        snapshot = engine.snapshot
    }

    LaunchedEffect(enabled) {
        if (!enabled) {
            resetKeyboard()
        }
    }

    LaunchedEffect(keypressPreviewEnabled) {
        if (!keypressPreviewEnabled) {
            clearPreviews()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                resetKeyboard()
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
                resetKeyboard()
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            resetKeyboard()
        }
    }

    val rows = remember(snapshot.activeLayer) { engine.currentRows() }
    val placedKeys = remember(rows) { buildPlacedKeys(rows) }
    val dense = remember(rows) { rows.any { it.totalCols >= 24 } }

    Box(
        modifier = modifier
            .background(KeyboardPanelBackground)
            .padding(start = 5.dp, end = 5.dp, top = 6.dp, bottom = 7.dp),
    ) {
        Layout(
            content = {
                for (placed in placedKeys) {
                    key(placed.key.id) {
                        KeyCap(
                            key = placed.key,
                            isPressed = enabled && (
                                placed.key.id in snapshot.pressedKeyIds ||
                                    (placed.key.behavior as? KeyBehavior.HidKey)?.usageCode in snapshot.latchedUsages
                                ),
                            shiftActive = snapshot.shiftActive,
                            capsLockOn = capsLockOn,
                            dense = dense,
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coordinates ->
                    val origin = coordinates.positionInRoot()
                    if (origin != gridOrigin || coordinates.size != gridSize) {
                        gridOrigin = origin
                        gridSize = coordinates.size
                        if (!previewTracker.isEmpty) publishPreviews()
                    }
                }
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitPointerEventScope {
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                var changed = false
                                var previewChanged = false
                                for (change in event.changes) {
                                    val rawId = change.id.value
                                    when {
                                        !change.previousPressed && change.pressed -> {
                                            val hitKey = hitTestKey(
                                                x = change.position.x,
                                                y = change.position.y,
                                                widthPx = size.width.toFloat(),
                                                heightPx = size.height.toFloat(),
                                                rows = engine.currentRows(),
                                            )
                                            if (hitKey != null) {
                                                val enginePointerId = pointerTracker.getOrAllocate(rawId)
                                                if (engine.onPointerDown(enginePointerId, hitKey)) {
                                                    if (currentHapticsEnabled) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                                    }
                                                    changed = true
                                                    if (currentPreviewEnabled &&
                                                        previewTracker.press(
                                                            pointerId = enginePointerId,
                                                            key = hitKey,
                                                            label = resolveKeyLabel(
                                                                key = hitKey,
                                                                shiftActive = engine.snapshot.shiftActive,
                                                                capsLockOn = currentCapsLockOn,
                                                            ).label,
                                                        )
                                                    ) {
                                                        previewChanged = true
                                                    }
                                                } else {
                                                    pointerTracker.active.remove(rawId)
                                                }
                                                change.consume()
                                            }
                                        }
                                        !change.pressed -> {
                                            val enginePointerId = pointerTracker.active.remove(rawId)
                                            if (enginePointerId != null) {
                                                engine.onPointerUp(enginePointerId)
                                                previewTracker.release(enginePointerId, SystemClock.uptimeMillis())
                                                previewChanged = true
                                                changed = true
                                                change.consume()
                                            }
                                        }
                                        change.pressed -> {
                                            if (rawId in pointerTracker.active) {
                                                change.consume()
                                            }
                                        }
                                    }
                                }
                                if (changed) {
                                    snapshot = engine.snapshot
                                    val layerKeyIds = engine.currentRows()
                                        .flatMapTo(HashSet()) { row -> row.keys.map { it.id } }
                                    if (previewTracker.retainKeys(layerKeyIds)) {
                                        previewChanged = true
                                    }
                                }
                                if (previewChanged) {
                                    publishPreviews()
                                    scheduleLingerExpiry()
                                }
                                if (changed) {
                                    scheduleLongPress()
                                }
                            }
                        } finally {
                            resetKeyboard()
                        }
                    }
                },
        ) { measurables, constraints ->
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            val rowCount = rows.size
            val placements = placedKeys.mapIndexed { index, placed ->
                val cell = KeyGridGeometry.cellBounds(
                    rowIndex = placed.rowIndex,
                    rowCount = rowCount,
                    startCol = placed.startCol,
                    colSpan = placed.key.colSpan,
                    totalCols = rows[placed.rowIndex].totalCols,
                    widthPx = widthPx,
                    heightPx = heightPx,
                )
                val placeable = measurables[index].measure(
                    Constraints.fixed(width = cell.width.toInt(), height = cell.height.toInt()),
                )
                Triple(placeable, cell.left.toInt(), cell.top.toInt())
            }
            layout(widthPx, heightPx) {
                for ((placeable, left, top) in placements) {
                    placeable.placeRelative(left, top)
                }
            }
        }
    }
}

internal fun isKeyHighlighted(
    key: KeySpec,
    isPressed: Boolean,
    capsLockOn: Boolean,
): Boolean = isPressed || (capsLockOn && key.isShiftKey)

@Composable
private fun KeyCap(
    key: KeySpec,
    isPressed: Boolean,
    shiftActive: Boolean,
    capsLockOn: Boolean,
    dense: Boolean,
) {
    val visual = visualSpecFor(key.style, dense)
    val highlighted = isKeyHighlighted(key, isPressed, capsLockOn)
    val resolved = resolveKeyLabel(key, shiftActive, capsLockOn)
    val background = if (highlighted) visual.pressedBackground else visual.background
    val labelColor = if (highlighted) visual.pressedLabelColor else visual.labelColor
    val borderModifier = if (visual.borderColor != null) {
        Modifier.border(1.dp, visual.borderColor, visual.shape)
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
            .clip(visual.shape)
            .background(background)
            .then(borderModifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = resolved.label,
            color = labelColor,
            fontSize = visual.fontSize,
            fontWeight = visual.fontWeight,
            maxLines = 1,
            softWrap = false,
        )
        if (resolved.hint != null) {
            Text(
                text = resolved.hint,
                color = KeyNumberHint,
                fontSize = if (dense) 8.sp else 9.sp,
                lineHeight = if (dense) 8.sp else 9.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = if (dense) 2.dp else 3.dp, end = if (dense) 3.dp else 5.dp),
            )
        }
    }
}

private fun visualSpecFor(style: KeyStyle, dense: Boolean): KeyVisualSpec = when (style) {
    KeyStyle.STANDARD -> KeyVisualSpec(
        background = KeyStandardBg,
        pressedBackground = KeyStandardPressedBg,
        labelColor = KeyStandardLabel,
        pressedLabelColor = KeyStandardLabel,
        fontSize = if (dense) 15.5.sp else 17.sp,
        fontWeight = FontWeight.Medium,
        shape = KeyRoundedShape,
    )
    KeyStyle.NUMBER -> KeyVisualSpec(
        background = KeyNumberBg,
        pressedBackground = KeyNumberPressedBg,
        labelColor = KeyNumberLabel,
        pressedLabelColor = KeyNumberLabel,
        fontSize = if (dense) 14.5.sp else 16.sp,
        fontWeight = FontWeight.Medium,
        shape = KeyRoundedShape,
    )
    KeyStyle.MODIFIER -> KeyVisualSpec(
        background = KeyModifierBg,
        pressedBackground = KeyModifierPressedBg,
        labelColor = KeyModifierLabel,
        pressedLabelColor = Color.White,
        fontSize = if (dense) 10.5.sp else 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        shape = KeyRoundedShape,
    )
    KeyStyle.NAV -> KeyVisualSpec(
        background = KeyNavBg,
        pressedBackground = KeyNavPressedBg,
        labelColor = KeyNavLabel,
        pressedLabelColor = Color.White,
        fontSize = if (dense) 15.5.sp else 17.sp,
        fontWeight = FontWeight.Bold,
        shape = KeyRoundedShape,
        borderColor = KeyNavBorder,
    )
    KeyStyle.PILL -> KeyVisualSpec(
        background = KeyPillBg,
        pressedBackground = KeyPillPressedBg,
        labelColor = KeyPillLabel,
        pressedLabelColor = KeyPillLabel,
        fontSize = if (dense) 11.5.sp else 13.sp,
        fontWeight = FontWeight.SemiBold,
        shape = CircleShape,
    )
    KeyStyle.ENTER -> KeyVisualSpec(
        background = KeyEnterBg,
        pressedBackground = KeyEnterPressedBg,
        labelColor = KeyEnterLabel,
        pressedLabelColor = KeyEnterLabel,
        fontSize = if (dense) 15.5.sp else 17.sp,
        fontWeight = FontWeight.Bold,
        shape = CircleShape,
    )
    KeyStyle.SPACE -> KeyVisualSpec(
        background = KeyStandardBg,
        pressedBackground = KeyStandardPressedBg,
        labelColor = KeySpaceLabel,
        pressedLabelColor = KeySpaceLabel,
        fontSize = if (dense) 11.sp else 12.sp,
        fontWeight = FontWeight.Medium,
        shape = KeyRoundedShape,
    )
    KeyStyle.SPACER -> KeyVisualSpec(
        background = Color.Transparent,
        pressedBackground = Color.Transparent,
        labelColor = Color.Transparent,
        pressedLabelColor = Color.Transparent,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        shape = KeyRoundedShape,
    )
}

internal fun buildPlacedKeys(rows: List<KeyRow>): List<PlacedKey> = buildList {
    rows.forEachIndexed { rowIndex, row ->
        var startCol = 0
        for (key in row.keys) {
            if (key.style != KeyStyle.SPACER && key.behavior !is KeyBehavior.Spacer) {
                add(PlacedKey(rowIndex = rowIndex, startCol = startCol, key = key))
            }
            startCol += key.colSpan
        }
    }
}

internal fun hitTestKey(
    x: Float,
    y: Float,
    widthPx: Float,
    heightPx: Float,
    rows: List<KeyRow>,
): KeySpec? {
    if (widthPx <= 0f || heightPx <= 0f || rows.isEmpty()) return null
    if (x < 0f || x > widthPx || y < 0f || y > heightPx) return null

    val rowHeightPx = heightPx / rows.size
    val rowIndex = (y / rowHeightPx).toInt().coerceIn(0, rows.lastIndex)
    val row = rows[rowIndex]
    val cellWidthPx = widthPx / row.totalCols

    var startCol = 0
    for (key in row.keys) {
        val endCol = startCol + key.colSpan
        val isLastKey = endCol == row.totalCols
        if (isLastKey || (x >= startCol * cellWidthPx && x < endCol * cellWidthPx)) {
            return key.takeUnless { it.behavior is KeyBehavior.Spacer }
        }
        startCol = endCol
    }
    return null
}
