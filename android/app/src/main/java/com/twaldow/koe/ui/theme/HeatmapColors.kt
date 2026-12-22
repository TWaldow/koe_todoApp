package com.twaldow.koe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

// Deckkraft der Grundfarbe über dem Hintergrund für Stufe 1–3; Stufe 4 ist die reine Grundfarbe.
private val Opacities = listOf(0.30f, 0.55f, 0.78f)

/**
 * Die vier Heatmap-Stufen (Schwach, Mittel, Stark, Voll) aus der Heatmap-Familie des Themes
 * ([ThemeRoles.heatmapFamily], Stufe 4 = Grundfarbe, in Hell und Dunkel gleich). Stufe 1–3 mischen
 * die Grundfarbe mit dem Theme-Hintergrund ([backgroundHex]) zu ca. 30 / 55 / 78 % Deckkraft: im
 * Hellmodus also heller, im Dunkelmodus dunkler.
 */
fun heatmapLevelColors(family: ColorFamily, backgroundHex: String): List<Color> {
    val base = Color(android.graphics.Color.parseColor(family.hex(1)))
    val background = Color(android.graphics.Color.parseColor(backgroundHex))
    return Opacities.map { lerp(background, base, it) } + base
}
