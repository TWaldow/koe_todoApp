package com.twaldow.koe.data.settings

import android.content.Context

/**
 * Einstellungen der Erledigt-Heatmap (nur auf diesem Gerät, kein Backend): Schalter "anzeigen" und
 * die vier Schwellen "Schwach/Mittel/Stark/Voll ab" (Erledigungen pro Tag). Die Schwellen sind
 * streng aufsteigend im Bereich [MIN]..[MAX]; ungültige Kombinationen entstehen gar nicht erst
 * ([shift] schiebt Nachbarwerte mit oder meldet null, dann sperrt die UI den Knopf).
 * Synchrones SharedPreferences: wird nur beim Aufbau der Seiten gelesen.
 */
object HeatmapSettings {
    private const val PREFS_NAME = "heatmap_settings"
    private const val KEY_ENABLED = "enabled"
    private fun key(i: Int) = "threshold_$i"

    const val MIN = 1
    const val MAX = 50
    val DEFAULTS = listOf(1, 3, 5, 6)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    /** Gespeicherte Schwellen; sind sie (z. B. durch einen Fehler) nicht gültig, gelten die Standardwerte. */
    fun thresholds(context: Context): List<Int> {
        val p = prefs(context)
        val values = DEFAULTS.indices.map { p.getInt(key(it), DEFAULTS[it]) }
        return if (isValid(values)) values else DEFAULTS
    }

    fun setThresholds(context: Context, values: List<Int>) {
        if (!isValid(values)) return
        val edit = prefs(context).edit()
        values.forEachIndexed { i, v -> edit.putInt(key(i), v) }
        edit.apply()
    }

    fun reset(context: Context) {
        prefs(context).edit().clear().apply()
    }

    fun isValid(values: List<Int>): Boolean =
        values.size == DEFAULTS.size && values.all { it in MIN..MAX } &&
            values.zipWithNext().all { (a, b) -> a < b }

    /**
     * Ändert den Wert an [index] um [delta] und schiebt Nachbarn mit, damit die Reihenfolge streng
     * aufsteigend bleibt (Erhöhen schiebt die höheren, Verringern die niedrigeren). `null`, wenn
     * das an die Grenzen [MIN]/[MAX] stößt.
     */
    fun shift(values: List<Int>, index: Int, delta: Int): List<Int>? {
        val next = values.toMutableList()
        next[index] += delta
        if (delta > 0) {
            for (j in index + 1 until next.size) if (next[j] <= next[j - 1]) next[j] = next[j - 1] + 1
        } else {
            for (j in index - 1 downTo 0) if (next[j] >= next[j + 1]) next[j] = next[j + 1] - 1
        }
        return next.takeIf(::isValid)
    }
}
