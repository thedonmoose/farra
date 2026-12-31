package com.thedonmoose.farra.settings

import com.thedonmoose.farra.shizuku.BackendMode

interface KeyValueEditor {
    fun putFloat(key: String, value: Float)

    fun putInt(key: String, value: Int)

    fun putBoolean(key: String, value: Boolean)

    fun putString(key: String, value: String)
}

interface KeyValueStore {
    fun contains(key: String): Boolean

    fun getFloat(key: String, defaultValue: Float): Float

    fun getInt(key: String, defaultValue: Int): Int

    fun getBoolean(key: String, defaultValue: Boolean): Boolean

    fun getString(key: String, defaultValue: String?): String?

    fun edit(block: KeyValueEditor.() -> Unit)
}

interface SettingsStore {
    fun load(): AppSettings

    fun save(settings: AppSettings)
}

class KeyValueSettingsStore(
    private val store: KeyValueStore,
    private val upgradedInstall: () -> Boolean = { false },
) : SettingsStore {
    override fun load(): AppSettings {
        val defaults = AppSettings()
        val backendModeName = store.getString(KEY_BACKEND_MODE, null)
        val backendMode = BackendMode.entries.firstOrNull { it.name == backendModeName }
            ?: defaults.backendMode
        val restoreTriggerName = store.getString(KEY_RESTORE_TRIGGER, null)
        val restoreTrigger = RestoreTrigger.entries.firstOrNull { it.name == restoreTriggerName }
            ?: defaults.restoreTrigger
        val keyboardLayoutName = store.getString(KEY_KEYBOARD_LAYOUT, null)
        val keyboardLayout = KeyboardLayoutId.entries.firstOrNull { it.name == keyboardLayoutName }
            ?: defaults.keyboardLayout
        val modifierBehaviorName = store.getString(KEY_MODIFIER_BEHAVIOR, null)
        val modifierBehavior = ModifierBehavior.entries.firstOrNull { it.name == modifierBehaviorName }
            ?: defaults.modifierBehavior

        return AppSettings(
            pointerSensitivity = store.getFloat(KEY_POINTER_SENSITIVITY, defaults.pointerSensitivity),
            scrollSpeed = store.getFloat(KEY_SCROLL_SPEED, defaults.scrollSpeed),
            naturalScroll = store.getBoolean(KEY_NATURAL_SCROLL, defaults.naturalScroll),
            padLayout = loadPadLayout() ?: defaults.padLayout,
            hapticsEnabled = store.getBoolean(KEY_HAPTICS_ENABLED, defaults.hapticsEnabled),
            keypressPreviewEnabled = store.getBoolean(
                KEY_KEYPRESS_PREVIEW_ENABLED,
                defaults.keypressPreviewEnabled,
            ),
            keepScreenOn = store.getBoolean(KEY_KEEP_SCREEN_ON, defaults.keepScreenOn),
            backendMode = backendMode,
            restoreTrigger = restoreTrigger,
            keyboardLayout = keyboardLayout,
            modifierBehavior = modifierBehavior,
            longPressDragEnabled = store.getBoolean(KEY_LONG_PRESS_DRAG_ENABLED, defaults.longPressDragEnabled),
            longPressDragTimeoutMs = store.getInt(KEY_LONG_PRESS_DRAG_TIMEOUT_MS, defaults.longPressDragTimeoutMs),
            onboardingCompleted = loadOnboardingCompleted(),
        ).sanitized()
    }

    override fun save(settings: AppSettings) {
        val sanitized = settings.sanitized()
        store.edit {
            putFloat(KEY_POINTER_SENSITIVITY, sanitized.pointerSensitivity)
            putFloat(KEY_SCROLL_SPEED, sanitized.scrollSpeed)
            putBoolean(KEY_NATURAL_SCROLL, sanitized.naturalScroll)
            putString(KEY_PAD_LAYOUT, sanitized.padLayout.name)
            putBoolean(KEY_HAPTICS_ENABLED, sanitized.hapticsEnabled)
            putBoolean(KEY_KEYPRESS_PREVIEW_ENABLED, sanitized.keypressPreviewEnabled)
            putBoolean(KEY_KEEP_SCREEN_ON, sanitized.keepScreenOn)
            putString(KEY_BACKEND_MODE, sanitized.backendMode.name)
            putString(KEY_RESTORE_TRIGGER, sanitized.restoreTrigger.name)
            putString(KEY_KEYBOARD_LAYOUT, sanitized.keyboardLayout.name)
            putString(KEY_MODIFIER_BEHAVIOR, sanitized.modifierBehavior.name)
            putBoolean(KEY_LONG_PRESS_DRAG_ENABLED, sanitized.longPressDragEnabled)
            putInt(KEY_LONG_PRESS_DRAG_TIMEOUT_MS, sanitized.longPressDragTimeoutMs)
            putBoolean(KEY_ONBOARDING_COMPLETED, sanitized.onboardingCompleted)
        }
    }

    private fun loadOnboardingCompleted(): Boolean {
        if (store.contains(KEY_ONBOARDING_COMPLETED)) return store.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        val existingInstall = store.contains(KEY_BACKEND_MODE) || upgradedInstall()
        store.edit { putBoolean(KEY_ONBOARDING_COMPLETED, existingInstall) }
        return existingInstall
    }

    private fun loadPadLayout(): PadLayout? {
        val name = store.getString(KEY_PAD_LAYOUT, null)
        if (name == LEGACY_PAD_LAYOUT_VERTICAL_SPINE) {
            val side = store.getString(LEGACY_KEY_PAD_SPINE_SIDE, null)
            return if (side == LEGACY_PAD_SPINE_SIDE_RIGHT) PadLayout.SPINE_RIGHT else PadLayout.SPINE_LEFT
        }
        return PadLayout.entries.firstOrNull { it.name == name }
    }

    private companion object {
        const val KEY_POINTER_SENSITIVITY = "pointer_sensitivity"
        const val KEY_SCROLL_SPEED = "scroll_speed"
        const val KEY_NATURAL_SCROLL = "natural_scroll"
        const val KEY_PAD_LAYOUT = "pad_layout"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        const val KEY_KEYPRESS_PREVIEW_ENABLED = "keypress_preview_enabled"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_BACKEND_MODE = "backend_mode"
        const val KEY_RESTORE_TRIGGER = "restore_trigger"
        const val KEY_KEYBOARD_LAYOUT = "keyboard_layout"
        const val KEY_MODIFIER_BEHAVIOR = "modifier_behavior"
        const val KEY_LONG_PRESS_DRAG_ENABLED = "long_press_drag_enabled"
        const val KEY_LONG_PRESS_DRAG_TIMEOUT_MS = "long_press_drag_timeout_ms"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"

        const val LEGACY_KEY_PAD_SPINE_SIDE = "pad_spine_side"
        const val LEGACY_PAD_LAYOUT_VERTICAL_SPINE = "VERTICAL_SPINE"
        const val LEGACY_PAD_SPINE_SIDE_RIGHT = "RIGHT"
    }
}
