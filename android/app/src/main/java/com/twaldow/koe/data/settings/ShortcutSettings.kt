package com.twaldow.koe.data.settings

import android.content.Context

/**
 * Ob der App-Shortcut "Aufnahme" (Gedrückthalten des App-Icons) aktiv sein soll, siehe
 * spec-v1.md §4 "App-Shortcut". Standard an. Der eigentliche Shortcut wird über
 * [com.twaldow.koe.util.RecordShortcut] synchron dazu gehalten (beim App-Start und beim
 * Umschalten in den Einstellungen).
 */
object ShortcutSettings {
    private const val PREFS_NAME = "shortcut_settings"
    private const val KEY_RECORD_SHORTCUT_ENABLED = "record_shortcut_enabled"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isRecordShortcutEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RECORD_SHORTCUT_ENABLED, true)

    fun setRecordShortcutEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RECORD_SHORTCUT_ENABLED, enabled).apply()
    }
}
