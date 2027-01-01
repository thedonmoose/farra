package com.thedonmoose.farra.settings

import com.thedonmoose.farra.shizuku.BackendMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyValueSettingsStoreTest {

    private class FakeKeyValueStore : KeyValueStore {
        val values = linkedMapOf<String, Any>()

        override fun contains(key: String): Boolean = key in values

        override fun getFloat(key: String, defaultValue: Float): Float =
            values[key] as? Float ?: defaultValue

        override fun getInt(key: String, defaultValue: Int): Int =
            values[key] as? Int ?: defaultValue

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            values[key] as? Boolean ?: defaultValue

        override fun getString(key: String, defaultValue: String?): String? =
            values[key] as? String ?: defaultValue

        override fun edit(block: KeyValueEditor.() -> Unit) {
            val pending = linkedMapOf<String, Any>()
            val editor = object : KeyValueEditor {
                override fun putFloat(key: String, value: Float) {
                    pending[key] = value
                }

                override fun putInt(key: String, value: Int) {
                    pending[key] = value
                }

                override fun putBoolean(key: String, value: Boolean) {
                    pending[key] = value
                }

                override fun putString(key: String, value: String) {
                    pending[key] = value
                }
            }
            editor.block()
            values.putAll(pending)
        }
    }

    @Test
    fun emptyStoreLoadsDefaultSettings() {
        val store = KeyValueSettingsStore(FakeKeyValueStore())
        assertEquals(AppSettings(), store.load())
    }

    @Test
    fun keypressPreviewDefaultsToEnabled() {
        assertTrue(AppSettings().keypressPreviewEnabled)
        assertTrue(KeyValueSettingsStore(FakeKeyValueStore()).load().keypressPreviewEnabled)
    }

    @Test
    fun saveAndLoadRoundTripsAllFields() {
        val kv = FakeKeyValueStore()
        val store = KeyValueSettingsStore(kv)
        val custom = AppSettings(
            pointerSensitivity = 1.85f,
            scrollSpeed = 0.75f,
            naturalScroll = false,
            padLayout = PadLayout.SPINE_RIGHT,
            hapticsEnabled = false,
            keypressPreviewEnabled = false,
            keepScreenOn = true,
            backendMode = BackendMode.SHIZUKU,
            restoreTrigger = RestoreTrigger.FLOATING_PILL,
            keyboardLayout = KeyboardLayoutId.SPLIT_THUMB_HANDHELD,
            modifierBehavior = ModifierBehavior.STICKY,
            longPressDragEnabled = false,
            longPressDragTimeoutMs = 750,
        )

        store.save(custom)
        assertEquals("SPINE_RIGHT", kv.values["pad_layout"])
        assertEquals("FLOATING_PILL", kv.values["restore_trigger"])
        assertEquals("SPLIT_THUMB_HANDHELD", kv.values["keyboard_layout"])
        assertEquals(false, kv.values["keypress_preview_enabled"])
        assertEquals("STICKY", kv.values["modifier_behavior"])
        assertEquals(false, kv.values["long_press_drag_enabled"])
        assertEquals(750, kv.values["long_press_drag_timeout_ms"])
        assertEquals(custom, store.load())
    }

    @Test
    fun loadFallsBackSafelyOnUnknownBackendModeAndInvalidFloats() {
        val kv = FakeKeyValueStore()
        kv.values["backend_mode"] = "UNKNOWN_MODE"
        kv.values["restore_trigger"] = "UNKNOWN_TRIGGER"
        kv.values["keyboard_layout"] = "UNKNOWN_LAYOUT"
        kv.values["pointer_sensitivity"] = Float.NaN
        kv.values["scroll_speed"] = 99.0f
        kv.values["modifier_behavior"] = "UNKNOWN_BEHAVIOR"
        kv.values["long_press_drag_timeout_ms"] = 5

        val loaded = KeyValueSettingsStore(kv).load()

        assertEquals(BackendMode.AUTO, loaded.backendMode)
        assertEquals(RestoreTrigger.NONE, loaded.restoreTrigger)
        assertEquals(KeyboardLayoutId.THUMB_FIRST_HYBRID, loaded.keyboardLayout)
        assertEquals(AppSettings.DEFAULT_POINTER_SENSITIVITY, loaded.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.MAX_SCROLL_SPEED, loaded.scrollSpeed, 1e-6f)
        assertEquals(ModifierBehavior.HOLD, loaded.modifierBehavior)
        assertEquals(AppSettings.MIN_LONG_PRESS_DRAG_TIMEOUT_MS, loaded.longPressDragTimeoutMs)
    }

    @Test
    fun everyPadLayoutRoundTrips() {
        for (padLayout in PadLayout.entries) {
            val store = KeyValueSettingsStore(FakeKeyValueStore())
            store.save(AppSettings(padLayout = padLayout))

            assertEquals(padLayout, store.load().padLayout)
        }
    }

    @Test
    fun loadFallsBackToBottomOnUnknownPadLayout() {
        val kv = FakeKeyValueStore()
        kv.values["pad_layout"] = "DIAGONAL"
        kv.values["pad_spine_side"] = "RIGHT"

        assertEquals(PadLayout.BOTTOM, KeyValueSettingsStore(kv).load().padLayout)
    }

    @Test
    fun loadMigratesLegacyVerticalSpineAndSide() {
        val cases = listOf(
            "LEFT" to PadLayout.SPINE_LEFT,
            "RIGHT" to PadLayout.SPINE_RIGHT,
            "TOP" to PadLayout.SPINE_LEFT,
            null to PadLayout.SPINE_LEFT,
        )
        for ((side, expected) in cases) {
            val kv = FakeKeyValueStore()
            kv.values["pad_layout"] = "VERTICAL_SPINE"
            side?.let { kv.values["pad_spine_side"] = it }

            assertEquals("side=$side", expected, KeyValueSettingsStore(kv).load().padLayout)
        }
    }

    @Test
    fun legacySpineSideIsIgnoredOnceLayoutIsResaved() {
        val kv = FakeKeyValueStore()
        kv.values["pad_layout"] = "VERTICAL_SPINE"
        kv.values["pad_spine_side"] = "RIGHT"
        val store = KeyValueSettingsStore(kv)

        store.save(store.load().copy(padLayout = PadLayout.SPINE_LEFT))
        assertEquals(PadLayout.SPINE_LEFT, store.load().padLayout)

        store.save(store.load().copy(padLayout = PadLayout.BOTTOM))
        assertEquals(PadLayout.BOTTOM, store.load().padLayout)
    }

    @Test
    fun saveSanitizesOutOfBoundsValuesBeforePersisting() {
        val kv = FakeKeyValueStore()
        val store = KeyValueSettingsStore(kv)

        store.save(
            AppSettings(
                pointerSensitivity = 0.1f,
                scrollSpeed = Float.POSITIVE_INFINITY,
                backendMode = BackendMode.DIRECT_UINPUT,
            ),
        )

        val loaded = store.load()
        assertEquals(AppSettings.MIN_POINTER_SENSITIVITY, loaded.pointerSensitivity, 1e-6f)
        assertEquals(AppSettings.DEFAULT_SCROLL_SPEED, loaded.scrollSpeed, 1e-6f)
        assertEquals(BackendMode.DIRECT_UINPUT, loaded.backendMode)
    }

    @Test
    fun loadIgnoresLegacySplitThumbPadPosition() {
        for (position in listOf("TOP", "CENTER")) {
            val kv = FakeKeyValueStore()
            kv.values["keyboard_layout"] = "SPLIT_THUMB_HANDHELD"
            kv.values["split_thumb_pad_position"] = position

            assertEquals(
                AppSettings(keyboardLayout = KeyboardLayoutId.SPLIT_THUMB_HANDHELD),
                KeyValueSettingsStore(kv).load(),
            )
        }
    }
}
