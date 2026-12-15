package com.twaldow.koe.data.settings

import android.content.Context

/** Glas-Design für Widgets (und den Aufnahme-Screen, siehe spec-v1.md §4 "Glass"). */
enum class WidgetGlassStyle {
    WHITE,
    BLACK,
}

/**
 * Geräte-Einstellungen rund um das Glas-Design der Widgets (spec-v1.md Abschnitt 1
 * "Settings/Gerät", Abschnitt 4 "Widgets"). Das Design gilt pro Widget-Instanz (appWidgetId),
 * unabhängig vom App-Theme. Synchrones SharedPreferences reicht, da nur beim Rendern eines
 * Widgets bzw. beim Start von [com.twaldow.koe.ui.voice.RecordActivity] gelesen wird.
 */
object WidgetSettings {
    private const val PREFS_NAME = "widget_settings"
    private const val KEY_GLASS_STYLE = "glass_style"
    private const val KEY_BACKGROUND_BLUR_ENABLED = "background_blur_enabled"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun instanceKey(appWidgetId: Int) = "glass_style_$appWidgetId"

    private fun parse(value: String?): WidgetGlassStyle? = when (value) {
        "black" -> WidgetGlassStyle.BLACK
        "white" -> WidgetGlassStyle.WHITE
        else -> null
    }

    /**
     * Standard-Design für Widgets ohne eigenen Wert (und für den Aufnahme-Screen, wenn er nicht
     * über ein Widget geöffnet wird, z. B. per App-Shortcut): der frühere globale Wert, sonst
     * Weißes Glas. Wird in der UI nicht mehr eingestellt, nur noch gelesen.
     */
    fun defaultGlassStyle(context: Context): WidgetGlassStyle =
        parse(prefs(context).getString(KEY_GLASS_STYLE, null)) ?: WidgetGlassStyle.WHITE

    /**
     * Design einer Widget-Instanz (spec-v1.md §4 "Widget-Konfiguration"). Hat die Instanz noch
     * keinen eigenen Wert, übernimmt sie beim ersten Laden den bisherigen globalen Wert und
     * speichert ihn ab dann pro Instanz (Migration).
     */
    fun glassStyle(context: Context, appWidgetId: Int): WidgetGlassStyle {
        val stored = parse(prefs(context).getString(instanceKey(appWidgetId), null))
        if (stored != null) return stored
        val migrated = defaultGlassStyle(context)
        setGlassStyle(context, appWidgetId, migrated)
        return migrated
    }

    fun setGlassStyle(context: Context, appWidgetId: Int, style: WidgetGlassStyle) {
        prefs(context).edit().putString(instanceKey(appWidgetId), style.name.lowercase()).apply()
    }

    private fun urgentFolderKey(appWidgetId: Int) = "urgent_folder_$appWidgetId"

    /** Ordner-Filter des Dringend-Widgets dieser Instanz; `null` = "Alle Ordner" (Standard). */
    fun urgentFolderId(context: Context, appWidgetId: Int): Int? =
        prefs(context).getInt(urgentFolderKey(appWidgetId), -1).takeIf { it >= 0 }

    fun setUrgentFolderId(context: Context, appWidgetId: Int, folderId: Int?) {
        prefs(context).edit().putInt(urgentFolderKey(appWidgetId), folderId ?: -1).apply()
    }

    private fun listFolderKey(appWidgetId: Int) = "list_folder_$appWidgetId"
    private fun listPageKey(appWidgetId: Int) = "list_page_$appWidgetId"

    /** Zuletzt gezeigter Ordner des Listen-Widgets dieser Instanz; `null` = noch keiner gewählt
     * (dann der System-Ordner). */
    fun listFolderId(context: Context, appWidgetId: Int): Int? =
        prefs(context).getInt(listFolderKey(appWidgetId), -1).takeIf { it >= 0 }

    fun setListFolderId(context: Context, appWidgetId: Int, folderId: Int) {
        prefs(context).edit().putInt(listFolderKey(appWidgetId), folderId).apply()
    }

    /** Aktive Seite des Listen-Widgets: 0 = Einmalig, 1 = Wiederkehrend. */
    fun listPage(context: Context, appWidgetId: Int): Int =
        prefs(context).getInt(listPageKey(appWidgetId), 0).coerceIn(0, 1)

    fun setListPage(context: Context, appWidgetId: Int, page: Int) {
        prefs(context).edit().putInt(listPageKey(appWidgetId), page.coerceIn(0, 1)).apply()
    }

    /** Zuletzt bekannte `reset_hour` des Servers (Fokus-Widget: logischer Tag, Tageswechsel-Update). */
    fun resetHour(context: Context): Int = prefs(context).getInt("reset_hour", 4).coerceIn(0, 23)

    fun setResetHour(context: Context, hour: Int) {
        prefs(context).edit().putInt("reset_hour", hour).apply()
    }

    fun clearInstance(context: Context, appWidgetId: Int) {
        prefs(context).edit().remove(instanceKey(appWidgetId)).remove(urgentFolderKey(appWidgetId))
            .remove(listFolderKey(appWidgetId)).remove(listPageKey(appWidgetId)).apply()
    }

    /** Test-Toggle: Window-Blur hinter [com.twaldow.koe.ui.voice.RecordActivity] (nur ab
     * Android 12, siehe dort); ist er aus, bleibt es bei der reinen Abdunkelung. Standard an. */
    fun isBackgroundBlurEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BACKGROUND_BLUR_ENABLED, true)

    fun setBackgroundBlurEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BACKGROUND_BLUR_ENABLED, enabled).apply()
    }
}
