package com.twaldow.koe.data.settings

import android.content.Context

/**
 * Versteckter "Labor"-Bereich in den Einstellungen (spec-v1.md §4 "Einstellungen"): wird durch
 * 7× Tippen auf die Versionszeile freigeschaltet. Reiner Gerätezustand, SharedPreferences.
 */
object LabSettings {
    private const val PREFS_NAME = "lab_settings"
    private const val KEY_UNLOCKED = "lab_unlocked"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isUnlocked(context: Context): Boolean = prefs(context).getBoolean(KEY_UNLOCKED, false)

    fun setUnlocked(context: Context, unlocked: Boolean) {
        prefs(context).edit().putBoolean(KEY_UNLOCKED, unlocked).apply()
    }
}
