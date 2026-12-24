package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors

const val LONG_PRESS_SECONDARY_TIMEOUT_MS = 350L

class KeyboardEngine(
    private val layout: KeyboardLayout = KeyboardLayouts.THUMB_FIRST_HYBRID,
    private val listener: KeyboardActionListener,
    stickyModifiers: Boolean = false,
    var capsLockOn: Boolean = false,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val onSecondaryTyped: (key: KeySpec, label: String) -> Unit = { _, _ -> },
) {
    private class ModifierPress(var chorded: Boolean = false, val unlatchEpoch: Long? = null)

    private class PendingKey(val pressedAtMs: Long)

    var stickyModifiers: Boolean = stickyModifiers
        set(value) {
            if (field == value) return
            field = value
            if (!value) releaseLatched(latchEpochs.toMap())
        }

    private val latchEpochs = LinkedHashMap<Int, Long>()
    private var nextLatchEpoch = 0L
    private val modifierPresses = LinkedHashMap<Int, ModifierPress>()
    private val consumedLatched = LinkedHashMap<Int, Map<Int, Long>>()
    private var activeLayer: KeyboardLayer = KeyboardLayer.PRIMARY
    private val activePointers = LinkedHashMap<Int, KeySpec>()
    private val usageRefCounts = LinkedHashMap<Int, Int>()
    private val shiftDoubleTap = ShiftDoubleTapDetector()
    private val capsLockPointers = HashSet<Int>()
    private val shiftPointersUsedAsModifier = HashSet<Int>()
    private val pendingKeys = LinkedHashMap<Int, PendingKey>()
    private val settledPointers = HashSet<Int>()

    private val shiftActive: Boolean
        get() = HidDescriptors.KEY_LEFT_SHIFT in latchEpochs ||
            activePointers.any { (pointerId, key) ->
                key.isShiftKey && pointerId !in capsLockPointers
            }

    val snapshot: KeyboardUiSnapshot
        get() = KeyboardUiSnapshot(
            activeLayer = activeLayer,
            pressedKeyIds = activePointers.values.mapTo(LinkedHashSet()) { it.id },
            latchedUsages = latchEpochs.keys.toSet(),
            shiftActive = shiftActive,
        )

    fun currentRows(): List<KeyRow> = layout.layers.getValue(activeLayer)

    fun onPointerDown(pointerId: Int, key: KeySpec): Boolean {
        if (key.behavior is KeyBehavior.Spacer) {
            return false
        }
        if (pointerId in activePointers) {
            return false
        }

        fireDueLongPresses()
        commitPendingTaps()

        val nowMs = clockMs()
        if (key.isShiftKey && shiftDoubleTap.isDoubleTap(key.id, nowMs)) {
            activePointers[pointerId] = key
            pressCapsLock(pointerId)
            return true
        }
        if (!key.isShiftKey) {
            shiftDoubleTap.clear()
            shiftPointersUsedAsModifier += activePointers.filterValues { it.isShiftKey }.keys
        }

        activePointers[pointerId] = key
        when (val behavior = key.behavior) {
            is KeyBehavior.HidKey -> {
                if (stickyModifiers && isModifierUsage(behavior.usageCode)) {
                    modifierPresses[pointerId] = ModifierPress(
                        unlatchEpoch = latchEpochs[behavior.usageCode],
                    )
                } else if (stickyModifiers && !isModifierUsage(behavior.usageCode)) {
                    modifierPresses.values.forEach { it.chorded = true }
                    if (latchEpochs.isNotEmpty()) {
                        consumedLatched[pointerId] = latchEpochs.toMap()
                    }
                }
                if (key.supportsLongPressSecondary) {
                    pendingKeys[pointerId] = PendingKey(pressedAtMs = nowMs)
                    return true
                }
                if (behavior.requiresShift) {
                    acquireUsage(HidDescriptors.KEY_LEFT_SHIFT)
                }
                acquireUsage(behavior.usageCode)
            }
            is KeyBehavior.SwitchLayer -> {
                if (stickyModifiers) {
                    modifierPresses.values.forEach { it.chorded = true }
                }
                if (capsLockOn && activeLayer != behavior.targetLayer) {
                    tapCapsLock()
                }
                activeLayer = behavior.targetLayer
            }
            KeyBehavior.Spacer -> Unit
        }
        return true
    }

    fun onPointerUp(pointerId: Int) {
        fireDueLongPresses()
        val key = activePointers[pointerId] ?: return
        if (pointerId !in capsLockPointers && key.holdsModifier) {
            commitPendingTaps()
        }
        activePointers.remove(pointerId)
        val usedAsModifier = shiftPointersUsedAsModifier.remove(pointerId)
        if (capsLockPointers.remove(pointerId)) {
            releaseUsage(HidDescriptors.KEY_CAPS_LOCK)
            return
        }
        if (pendingKeys.remove(pointerId) != null) {
            typeBase(key)
            consumedLatched.remove(pointerId)?.let(::releaseLatched)
            return
        }
        if (settledPointers.remove(pointerId)) {
            return
        }
        when (val behavior = key.behavior) {
            is KeyBehavior.HidKey -> {
                val disengageCaps = key.isShiftKey && !usedAsModifier && capsLockOn
                if (disengageCaps) {
                    shiftDoubleTap.clear()
                } else if (key.isShiftKey && !usedAsModifier) {
                    shiftDoubleTap.onTapReleased(key.id, clockMs())
                }
                val press = modifierPresses.remove(pointerId)
                val consumed = consumedLatched.remove(pointerId)
                if (!disengageCaps && stickyModifiers && press != null && !press.chorded && press.unlatchEpoch == null) {
                    if (behavior.usageCode in latchEpochs) {
                        releaseUsage(behavior.usageCode)
                    } else {
                        latchEpochs[behavior.usageCode] = nextLatchEpoch++
                    }
                } else {
                    releaseUsage(behavior.usageCode)
                    val epoch = press?.unlatchEpoch
                    if (epoch != null && consumedLatched.values.none { it[behavior.usageCode] == epoch }) {
                        releaseLatched(mapOf(behavior.usageCode to epoch))
                    }
                }
                if (behavior.requiresShift) {
                    releaseUsage(HidDescriptors.KEY_LEFT_SHIFT)
                }
                if (consumed != null) {
                    releaseLatched(consumed)
                }
                if (disengageCaps) {
                    tapCapsLock()
                }
            }
            is KeyBehavior.SwitchLayer,
            KeyBehavior.Spacer,
            -> Unit
        }
    }

    fun longPressDelayMs(): Long? {
        val oldest = pendingKeys.values.firstOrNull() ?: return null
        return (oldest.pressedAtMs + LONG_PRESS_SECONDARY_TIMEOUT_MS - clockMs()).coerceAtLeast(0L)
    }

    fun fireDueLongPresses() {
        if (pendingKeys.isEmpty()) return
        val nowMs = clockMs()
        val duePointers = pendingKeys
            .filterValues { nowMs - it.pressedAtMs >= LONG_PRESS_SECONDARY_TIMEOUT_MS }
            .keys
            .toList()
        for (pointerId in duePointers) {
            pendingKeys.remove(pointerId)
            val key = activePointers[pointerId] ?: continue
            settledPointers += pointerId
            val shiftHeld = shiftActive
            typeSecondary(key, shiftHeld)
            consumedLatched.remove(pointerId)?.let(::releaseLatched)
            val secondary = if (shiftHeld) key.label else key.shiftedLabel
            if (secondary != null) onSecondaryTyped(key, secondary)
        }
    }

    fun reset(resetLayer: Boolean = false) {
        shiftDoubleTap.clear()
        if (activePointers.isEmpty() && usageRefCounts.isEmpty()) {
            if (resetLayer) {
                activeLayer = KeyboardLayer.PRIMARY
            }
            return
        }

        val heldUsages = usageRefCounts.keys.toList()
        val nonModifiers = heldUsages.filterNot(::isModifierUsage)
        val modifiers = heldUsages.filter(::isModifierUsage)

        activePointers.clear()
        usageRefCounts.clear()
        latchEpochs.clear()
        modifierPresses.clear()
        consumedLatched.clear()
        capsLockPointers.clear()
        shiftPointersUsedAsModifier.clear()
        pendingKeys.clear()
        settledPointers.clear()
        if (resetLayer) {
            activeLayer = KeyboardLayer.PRIMARY
        }

        for (usage in nonModifiers) {
            listener.onAction(KeyboardAction.KeyUp(usage))
        }
        for (usage in modifiers) {
            listener.onAction(KeyboardAction.KeyUp(usage))
        }
    }

    private fun pressCapsLock(pointerId: Int) {
        shiftDoubleTap.clear()
        capsLockPointers += pointerId
        latchEpochs[HidDescriptors.KEY_LEFT_SHIFT]?.let { epoch ->
            releaseLatched(mapOf(HidDescriptors.KEY_LEFT_SHIFT to epoch))
        }
        acquireUsage(HidDescriptors.KEY_CAPS_LOCK)
    }

    private fun tapCapsLock() {
        shiftDoubleTap.clear()
        acquireUsage(HidDescriptors.KEY_CAPS_LOCK)
        releaseUsage(HidDescriptors.KEY_CAPS_LOCK)
    }

    private fun commitPendingTaps() {
        val pointerIds = pendingKeys.keys.toList()
        pendingKeys.clear()
        for (pointerId in pointerIds) {
            val key = activePointers[pointerId] ?: continue
            settledPointers += pointerId
            typeBase(key)
            consumedLatched.remove(pointerId)?.let(::releaseLatched)
        }
    }

    private fun typeBase(key: KeySpec) {
        val usage = (key.behavior as KeyBehavior.HidKey).usageCode
        acquireUsage(usage)
        releaseUsage(usage)
    }

    private fun typeSecondary(key: KeySpec, shiftHeld: Boolean) {
        if (!shiftHeld) {
            acquireUsage(HidDescriptors.KEY_LEFT_SHIFT)
            typeBase(key)
            releaseUsage(HidDescriptors.KEY_LEFT_SHIFT)
            return
        }
        val shiftCount = usageRefCounts.remove(HidDescriptors.KEY_LEFT_SHIFT) ?: 0
        if (shiftCount > 0) {
            listener.onAction(KeyboardAction.KeyUp(HidDescriptors.KEY_LEFT_SHIFT))
        }
        typeBase(key)
        if (shiftCount > 0) {
            usageRefCounts[HidDescriptors.KEY_LEFT_SHIFT] = shiftCount
            listener.onAction(KeyboardAction.KeyDown(HidDescriptors.KEY_LEFT_SHIFT))
        }
    }

    private fun releaseLatched(latches: Map<Int, Long>) {
        for ((usage, epoch) in latches) {
            if (latchEpochs[usage] == epoch) {
                latchEpochs.remove(usage)
                releaseUsage(usage)
            }
        }
    }

    private fun acquireUsage(usageCode: Int) {
        val current = usageRefCounts[usageCode] ?: 0
        usageRefCounts[usageCode] = current + 1
        if (current == 0) {
            listener.onAction(KeyboardAction.KeyDown(usageCode))
        }
    }

    private fun releaseUsage(usageCode: Int) {
        val current = usageRefCounts[usageCode] ?: return
        if (current <= 1) {
            usageRefCounts.remove(usageCode)
            listener.onAction(KeyboardAction.KeyUp(usageCode))
        } else {
            usageRefCounts[usageCode] = current - 1
        }
    }

    private val KeySpec.holdsModifier: Boolean
        get() = (behavior as? KeyBehavior.HidKey)?.let {
            it.requiresShift || isModifierUsage(it.usageCode)
        } == true

    private fun isModifierUsage(usageCode: Int): Boolean =
        usageCode in HidDescriptors.KEY_MODIFIER_MIN..HidDescriptors.KEY_MODIFIER_MAX
}
