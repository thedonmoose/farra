package com.thedonmoose.farra.ui

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.ViewTreeObserver
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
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
import com.thedonmoose.farra.keyboard.KeyboardAction
import com.thedonmoose.farra.keyboard.KeyboardEngine
import com.thedonmoose.farra.keyboard.KeyboardLayout
import com.thedonmoose.farra.keyboard.KeyboardLayouts
import com.thedonmoose.farra.keyboard.KeypressPreviewBubble
import com.thedonmoose.farra.keyboard.KeypressPreviewGeometry
import com.thedonmoose.farra.keyboard.KeypressPreviewTracker
import com.thedonmoose.farra.keyboard.PreviewRect
import com.thedonmoose.farra.keyboard.isLetter
import com.thedonmoose.farra.keyboard.isShiftKey
import com.thedonmoose.farra.keyboard.resolveKeyLabel
import com.thedonmoose.farra.settings.ModifierBehavior
import com.thedonmoose.farra.uhid.HidDescriptors
import com.thedonmoose.farra.ui.theme.CapTone
import com.thedonmoose.farra.ui.theme.FarraTheme
import com.thedonmoose.farra.ui.theme.deckCap
import com.thedonmoose.farra.ui.theme.deckWell
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PreviewGapDp = 2
private const val PreviewEdgeMarginDp = 4
private const val ReturnArrowWidthEm = 0.82f
private const val ReturnArrowHeightEm = 0.62f
private const val ReturnArrowStrokeEm = 0.08f
private const val ReturnArrowHeadRatio = 0.36f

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
    val typing = HashSet<Long>()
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
    val tone: CapTone,
    val labelColor: Color,
    val textStyle: TextStyle,
    val fontSize: TextUnit,
    val shadowColor: Color,
)

internal enum class KeyIndicator { IDLE, PRESSED, MODIFIER_ACTIVE, CAPS_LOCK }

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
    onTypingKey: (eventTimeMs: Long) -> Unit = {},
    centerSpine: (@Composable (Modifier) -> Unit)? = null,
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
            onTypingKey = onTypingKey,
            centerSpine = centerSpine,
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
    onTypingKey: (eventTimeMs: Long) -> Unit,
    centerSpine: (@Composable (Modifier) -> Unit)?,
) {
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnAction by rememberUpdatedState(onKeyboardAction)
    val latestOnTypingKey by rememberUpdatedState(onTypingKey)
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
        pointerTracker.typing.clear()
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
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
            .deckWell(cornerRadius = 8.dp)
            .padding(4.dp),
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
                                                    if (!hitKey.isModifierKey) {
                                                        pointerTracker.typing += rawId
                                                        latestOnTypingKey(change.uptimeMillis)
                                                    }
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
                                                if (pointerTracker.typing.remove(rawId)) {
                                                    latestOnTypingKey(change.uptimeMillis)
                                                }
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
        centerSpine?.invoke(Modifier.fillMaxSize())
    }
}

internal val KeySpec.isModifierKey: Boolean
    get() = (behavior as? KeyBehavior.HidKey)?.let {
        !it.requiresShift && it.usageCode in HidDescriptors.KEY_MODIFIER_MIN..HidDescriptors.KEY_MODIFIER_MAX
    } == true

internal fun keyIndicatorFor(
    key: KeySpec,
    isPressed: Boolean,
    shiftActive: Boolean,
    capsLockOn: Boolean,
): KeyIndicator = when {
    key.isShiftKey && shiftActive -> KeyIndicator.MODIFIER_ACTIVE
    key.isShiftKey && capsLockOn -> KeyIndicator.CAPS_LOCK
    key.isModifierKey && !key.isShiftKey && isPressed -> KeyIndicator.MODIFIER_ACTIVE
    isPressed -> KeyIndicator.PRESSED
    else -> KeyIndicator.IDLE
}

@Composable
private fun KeyCap(
    key: KeySpec,
    isPressed: Boolean,
    shiftActive: Boolean,
    capsLockOn: Boolean,
    dense: Boolean,
) {
    val colors = FarraTheme.colors
    val visual = visualSpecFor(key, dense)
    val indicator = keyIndicatorFor(key, isPressed, shiftActive, capsLockOn)
    val resolved = resolveKeyLabel(key, shiftActive, capsLockOn)
    val indicatorColor = when (indicator) {
        KeyIndicator.IDLE -> null
        KeyIndicator.PRESSED, KeyIndicator.MODIFIER_ACTIVE -> colors.accent
        KeyIndicator.CAPS_LOCK -> colors.success
    }
    val ledLit = indicator == KeyIndicator.MODIFIER_ACTIVE || indicator == KeyIndicator.CAPS_LOCK

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(1.5.dp)
            .deckCap(
                tone = visual.tone,
                pressed = isPressed,
                cornerRadius = if (dense) 4.dp else 5.dp,
                borderColor = indicatorColor?.copy(alpha = 0.7f) ?: colors.border,
                shadowColor = visual.shadowColor,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (key.style == KeyStyle.ENTER) {
            ReturnArrowIcon(color = visual.labelColor, fontSize = visual.fontSize)
        } else {
            Text(
                text = if (key.style == KeyStyle.SPACE) resolved.label.uppercase() else resolved.label,
                style = visual.textStyle,
                color = if (ledLit && indicatorColor != null) indicatorColor else visual.labelColor,
                fontSize = visual.fontSize,
                maxLines = 1,
                softWrap = false,
            )
        }
        if (key.isModifierKey) {
            StatusLed(
                color = indicatorColor ?: colors.ledOff,
                lit = ledLit,
                size = 4.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 4.dp, top = 4.dp),
            )
        }
        if (resolved.hint != null) {
            Text(
                text = resolved.hint,
                style = FarraTheme.typography.note,
                color = colors.inkDim,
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

@Composable
private fun ReturnArrowIcon(color: Color, fontSize: TextUnit) {
    val em = with(LocalDensity.current) { fontSize.toDp() }
    Canvas(
        modifier = Modifier
            .size(width = em * ReturnArrowWidthEm, height = em * ReturnArrowHeightEm)
            .semantics { contentDescription = "Enter" },
    ) {
        val strokeWidth = fontSize.toPx() * ReturnArrowStrokeEm
        val left = strokeWidth / 2f
        val top = strokeWidth / 2f
        val right = size.width - left
        val bottom = size.height - top
        val head = (bottom - top) * ReturnArrowHeadRatio
        val shaftY = bottom - head
        val arrow = Path().apply {
            moveTo(right, top)
            lineTo(right, shaftY)
            lineTo(left, shaftY)
            moveTo(left + head, shaftY - head)
            lineTo(left, shaftY)
            lineTo(left + head, bottom)
        }
        drawPath(
            path = arrow,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun visualSpecFor(key: KeySpec, dense: Boolean): KeyVisualSpec {
    val colors = FarraTheme.colors
    val typography = FarraTheme.typography
    val legend = KeyVisualSpec(
        tone = colors.keycap,
        labelColor = colors.ink,
        textStyle = if (key.isLetter) typography.keyLegend else typography.keyMono,
        fontSize = if (dense) 15.5.sp else 17.sp,
        shadowColor = colors.capShadow,
    )
    return when (key.style) {
        KeyStyle.STANDARD, KeyStyle.NAV, KeyStyle.SPACER -> legend
        KeyStyle.NUMBER -> legend.copy(fontSize = if (dense) 14.sp else 16.sp)
        KeyStyle.MODIFIER -> legend.copy(
            tone = colors.modCap,
            labelColor = colors.inkMod,
            fontSize = when {
                key.label.length == 1 -> if (dense) 17.sp else 19.sp
                dense -> 10.sp
                else -> 12.sp
            },
        )
        KeyStyle.PILL -> legend.copy(
            tone = colors.modCap,
            labelColor = colors.accent,
            fontSize = if (dense) 11.sp else 13.sp,
        )
        KeyStyle.ENTER -> legend.copy(
            tone = colors.accentCap,
            labelColor = colors.onAccent,
            fontSize = if (dense) 17.sp else 19.sp,
            shadowColor = colors.accentCapShadow,
        )
        KeyStyle.SPACE -> legend.copy(
            labelColor = colors.inkDim,
            textStyle = typography.panelTitle,
            fontSize = if (dense) 9.5.sp else 10.5.sp,
        )
    }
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
