package com.twaldow.koe.data.settings

import android.content.Context

/** Glas-Design für Widgets (und den Aufnahme-Screen, siehe spec-v1.md §4 "Glass"). */
enum class WidgetGlassStyle {
    WHITE,
    BLACK,
}

/**
 * Geräte-Einstellungen rund um das Glas-Design der Widgets (spec-v1.md Abschnitt 1
 * "Settings/Gerät", Abschnitt 4 "Widgets"). Unabhängig vom App-Theme. Synchrones
 * SharedPreferences reicht, da nur beim Rendern eines Widgets bzw. beim Start von
 * [com.twaldow.koe.ui.voice.RecordActivity] gelesen wird.
 */
object WidgetSettings {
    private const val PREFS_NAME = "widget_settings"
    private const val KEY_GLASS_STYLE = "glass_style"
    private const val KEY_LABEL_ENABLED = "widget_label_enabled"
    private const val KEY_BACKGROUND_BLUR_ENABLED = "background_blur_enabled"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun glassStyle(context: Context): WidgetGlassStyle =
        if (prefs(context).getString(KEY_GLASS_STYLE, null) == "black") {
            WidgetGlassStyle.BLACK
        } else {
            WidgetGlassStyle.WHITE
        }

    fun setGlassStyle(context: Context, style: WidgetGlassStyle) {
        prefs(context).edit().putString(KEY_GLASS_STYLE, style.name.lowercase()).apply()
    }

    fun isLabelEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LABEL_ENABLED, true)

    fun setLabelEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LABEL_ENABLED, enabled).apply()
    }

    /** Test-Toggle: Window-Blur hinter [com.twaldow.koe.ui.voice.RecordActivity] (nur ab
     * Android 12, siehe dort); ist er aus, bleibt es bei der reinen Abdunkelung. Standard an. */
    fun isBackgroundBlurEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BACKGROUND_BLUR_ENABLED, true)

    fun setBackgroundBlurEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BACKGROUND_BLUR_ENABLED, enabled).apply()
    }
}
