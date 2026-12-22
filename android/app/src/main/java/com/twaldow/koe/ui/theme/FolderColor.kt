package com.twaldow.koe.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.twaldow.koe.domain.model.Folder

/** Hex-Wert der Ordnerfarbe im Theme [theme]: Farb-Platz -> Familie des Themes -> Stufe. */
fun Folder.colorHexIn(theme: KoeThemeDefinition): String =
    theme.family(colorSlot).hex(colorShade.coerceIn(1, 5))

/** Ordnerfarbe im aktiven Theme ([LocalKoeTheme]); wechselt beim Themewechsel automatisch mit. */
val Folder.colorHex: String
    @Composable @ReadOnlyComposable get() = colorHexIn(LocalKoeTheme.current)
