package com.twaldow.koe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils

// Helligkeitsfaktoren der vier Stufen (Schwach, Mittel, Stark, Voll) relativ zur Grundfarbe.
private val LightFactors = listOf(1.00f, 0.80f, 0.60f, 0.40f)
private val DarkFactors = listOf(0.42f, 0.60f, 0.80f, 1.00f)

/**
 * Die vier Heatmap-Stufen aus EINER Grundfarbe ([ThemeRoles.heatmapBase]): gleicher Farbton und
 * gleiche Sättigung, nur die HSL-Helligkeit sinkt. Hellmodus: Stufe 1 = Grundfarbe, Stufe 4 am
 * dunkelsten. Dunkelmodus umgekehrt: Stufe 1 am dunkelsten, Stufe 4 = Grundfarbe.
 */
fun heatmapLevelColors(baseHex: String, dark: Boolean): List<Color> {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(android.graphics.Color.parseColor(baseHex), hsl)
    return (if (dark) DarkFactors else LightFactors).map { f ->
        Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], hsl[1], hsl[2] * f)))
    }
}
