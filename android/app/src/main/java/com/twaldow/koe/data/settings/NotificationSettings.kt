package com.twaldow.koe.data.settings

import android.content.Context

/** Die vier lokalen Benachrichtigungen (spec-v1.md §4 "Benachrichtigungen"). */
enum class NotificationType(val key: String, val defaultHour: Int, val defaultMinute: Int) {
    URGENT_MORNING("urgent_morning", 9, 0),
    URGENT_NOON("urgent_noon", 13, 0),
    PLAN("plan", 20, 0),
    TOMORROW("tomorrow", 21, 30),
}

/**
 * Nur lokale Geräte-Einstellungen der Benachrichtigungen (nie auf dem Server): je Typ Schalter
 * und Uhrzeit, Ordner für "Planen"/"Morgen steht an" sowie Merker für Rotation (letzter Spruch,
 * zuletzt genanntes Todo). Synchrones SharedPreferences, weil Worker und UI es direkt lesen.
 */
object NotificationSettings {
    private const val PREFS_NAME = "notification_settings"
    private const val KEY_PLAN_FOLDER = "plan_folder"
    private const val KEY_LAST_TODO = "last_urgent_todo"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context, type: NotificationType): Boolean =
        prefs(context).getBoolean("${type.key}_enabled", true)

    fun setEnabled(context: Context, type: NotificationType, enabled: Boolean) {
        prefs(context).edit().putBoolean("${type.key}_enabled", enabled).apply()
    }

    fun hour(context: Context, type: NotificationType): Int =
        prefs(context).getInt("${type.key}_hour", type.defaultHour)

    fun minute(context: Context, type: NotificationType): Int =
        prefs(context).getInt("${type.key}_minute", type.defaultMinute)

    fun setTime(context: Context, type: NotificationType, hour: Int, minute: Int) {
        prefs(context).edit().putInt("${type.key}_hour", hour).putInt("${type.key}_minute", minute).apply()
    }

    /** Gewählter Ordner für Planen/Morgen; `null` = System-Ordner (auch Fallback bei gelöschtem). */
    fun planFolderId(context: Context): Int? = prefs(context).getInt(KEY_PLAN_FOLDER, -1).takeIf { it >= 0 }

    fun setPlanFolderId(context: Context, folderId: Int?) {
        prefs(context).edit().putInt(KEY_PLAN_FOLDER, folderId ?: -1).apply()
    }

    /** ID des zuletzt in einer Dringend-Benachrichtigung genannten Todos (Gleichstand-Regel). */
    fun lastUrgentTodoId(context: Context): Int? = prefs(context).getInt(KEY_LAST_TODO, -1).takeIf { it >= 0 }

    fun setLastUrgentTodoId(context: Context, id: Int) {
        prefs(context).edit().putInt(KEY_LAST_TODO, id).apply()
    }

    /** Index des zuletzt gezeigten Spruchs je Pool (damit nie zweimal derselbe folgt). */
    fun lastPhraseIndex(context: Context, pool: String): Int = prefs(context).getInt("phrase_$pool", -1)

    fun setLastPhraseIndex(context: Context, pool: String, index: Int) {
        prefs(context).edit().putInt("phrase_$pool", index).apply()
    }
}
