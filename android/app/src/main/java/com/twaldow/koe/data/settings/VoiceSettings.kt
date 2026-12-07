package com.twaldow.koe.data.settings

import android.content.Context

/**
 * Geräte-Einstellungen rund um die Sprachaufnahme (reine Darstellung, siehe spec-v1.md
 * Abschnitt 1 "Settings/Gerät"). Synchrones SharedPreferences reicht, da nur beim
 * Loslassen des Aufnahme-Buttons einmal gelesen wird.
 */
object VoiceSettings {
    private const val PREFS_NAME = "voice_settings"
    private const val KEY_EDIT_AFTER_RECORDING = "edit_after_recording"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEditAfterRecordingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EDIT_AFTER_RECORDING, false)

    fun setEditAfterRecordingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EDIT_AFTER_RECORDING, enabled).apply()
    }
}
