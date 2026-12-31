package com.thedonmoose.farra.settings

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager

private const val SETTINGS_PREFS_NAME = "farra_settings"

class SharedPreferencesKeyValueStore(
    private val prefs: SharedPreferences,
) : KeyValueStore {
    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getFloat(key: String, defaultValue: Float): Float =
        prefs.getFloat(key, defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int =
        prefs.getInt(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun getString(key: String, defaultValue: String?): String? =
        prefs.getString(key, defaultValue)

    override fun edit(block: KeyValueEditor.() -> Unit) {
        prefs.edit().apply {
            val editor = object : KeyValueEditor {
                override fun putFloat(key: String, value: Float) {
                    this@apply.putFloat(key, value)
                }

                override fun putInt(key: String, value: Int) {
                    this@apply.putInt(key, value)
                }

                override fun putBoolean(key: String, value: Boolean) {
                    this@apply.putBoolean(key, value)
                }

                override fun putString(key: String, value: String) {
                    this@apply.putString(key, value)
                }
            }
            editor.block()
        }.apply()
    }
}

fun createSettingsStore(context: Context): SettingsStore {
    val appContext = context.applicationContext
    return KeyValueSettingsStore(
        store = SharedPreferencesKeyValueStore(
            appContext.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE),
        ),
        upgradedInstall = { appContext.isUpgradedInstall() },
    )
}

private fun Context.isUpgradedInstall(): Boolean {
    val info = packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
    return info.lastUpdateTime > info.firstInstallTime
}
