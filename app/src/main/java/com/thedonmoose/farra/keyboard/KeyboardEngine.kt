package com.thedonmoose.farra.keyboard

import com.thedonmoose.farra.uhid.HidDescriptors

class KeyboardEngine(
    private val layout: KeyboardLayout = KeyboardLayouts.THUMB_FIRST_HYBRID,
    private val listener: KeyboardActionListener,
) {
    private var activeLayer: KeyboardLayer = KeyboardLayer.PRIMARY
    private val activePointers = LinkedHashMap<Int, KeySpec>()
    private val usageRefCounts = LinkedHashMap<Int, Int>()

    val snapshot: KeyboardUiSnapshot
        get() = KeyboardUiSnapshot(
            activeLayer = activeLayer,
            pressedKeyIds = activePointers.values.mapTo(LinkedHashSet()) { it.id },
        )

    fun currentRows(): List<KeyRow> = layout.layers.getValue(activeLayer)

    fun onPointerDown(pointerId: Int, key: KeySpec): Boolean {
        if (key.behavior is KeyBehavior.Spacer) {
            return false
        }
        if (pointerId in activePointers) {
            return false
        }

        activePointers[pointerId] = key
        when (val behavior = key.behavior) {
            is KeyBehavior.HidKey -> {
                if (behavior.requiresShift) {
                    acquireUsage(HidDescriptors.KEY_LEFT_SHIFT)
                }
                acquireUsage(behavior.usageCode)
            }
            is KeyBehavior.SwitchLayer -> {
                activeLayer = behavior.targetLayer
            }
            KeyBehavior.Spacer -> Unit
        }
        return true
    }

    fun onPointerUp(pointerId: Int) {
        val key = activePointers.remove(pointerId) ?: return
        when (val behavior = key.behavior) {
            is KeyBehavior.HidKey -> {
                releaseUsage(behavior.usageCode)
                if (behavior.requiresShift) {
                    releaseUsage(HidDescriptors.KEY_LEFT_SHIFT)
                }
            }
            is KeyBehavior.SwitchLayer,
            KeyBehavior.Spacer,
            -> Unit
        }
    }

    fun reset(resetLayer: Boolean = false) {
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

    private fun isModifierUsage(usageCode: Int): Boolean =
        usageCode in HidDescriptors.KEY_MODIFIER_MIN..HidDescriptors.KEY_MODIFIER_MAX
}
