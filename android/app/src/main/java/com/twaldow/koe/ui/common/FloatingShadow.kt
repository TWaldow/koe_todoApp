package com.twaldow.koe.ui.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * Weicher, schwebender Schatten statt hartem Material-Default (siehe spec-v1.md §4
 * "Schwebender Look"): getönte ambientColor/spotColor statt des Standard-Schwarz, im Dark
 * Mode hell/sehr dezent statt dunkel. Kein API-28-Fallback nötig - minSdk ist 34, Tönung
 * also immer verfügbar (Modifier.shadow ignoriert ambientColor/spotColor nur unter API 28).
 */
fun Modifier.floatingShadow(
    shape: Shape,
    elevation: Dp,
    darkTheme: Boolean,
): Modifier {
    val shadowColor = if (darkTheme) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.18f)
    return shadow(elevation, shape, ambientColor = shadowColor, spotColor = shadowColor)
}
