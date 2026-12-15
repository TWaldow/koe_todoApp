package com.twaldow.koe.util

import android.content.Context

/**
 * Lokal gesicherter, noch nicht gesendeter Aufnahmetext (spec-v1.md §4 "Aufnahme-Screen"):
 * Wird der Aufnahme-Screen verlassen, ohne dass der Text gesendet oder bewusst verworfen wurde,
 * bleibt er hier erhalten und wird beim erneuten Öffnen wiederhergestellt - Gesagtes geht nie verloren.
 */
object UnsentRecording {
    private const val PREFS = "unsent_recording"
    private const val KEY_TEXT = "text"

    fun save(context: Context, text: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TEXT, text).apply()
    }

    fun load(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TEXT, null)?.takeIf { it.isNotBlank() }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_TEXT).apply()
    }
}
