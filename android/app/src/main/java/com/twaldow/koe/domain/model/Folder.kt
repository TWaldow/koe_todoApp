package com.twaldow.koe.domain.model

import androidx.compose.runtime.Immutable
import com.twaldow.koe.ui.theme.ColorFamily

@Immutable
data class Folder(
    val id: Int,
    val name: String,
    val colorFamily: String,
    val colorShade: Int,
    val isSystem: Boolean,
    val position: Int,
) {
    /** Hex-Wert der Ordnerfarbe im aktuellen Theme (siehe ui/theme/ColorFamily.kt). */
    val colorHex: String
        get() = (ColorFamily.fromKey(colorFamily) ?: ColorFamily.STEEL).hex(colorShade.coerceIn(1, 5))
}
