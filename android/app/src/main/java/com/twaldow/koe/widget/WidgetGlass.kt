package com.twaldow.koe.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.ui.theme.KoeThemeDefinition

/** Welcher Hintergrund (siehe widget_glass_white.xml / widget_glass_black.xml) zu einem
 * [WidgetGlassStyle] gehört. */
private fun WidgetGlassStyle.backgroundRes(): Int = when (this) {
    WidgetGlassStyle.WHITE -> R.drawable.widget_glass_white
    WidgetGlassStyle.BLACK -> R.drawable.widget_glass_black
}

/** Icon-Farbe aus dem aktiven Farbthema (spec-v1.md §4 "Widgets") statt fest codiert: die
 * Akzentfarbe aus den hellen Rollen auf Weißem Glas (liest sich gut auf heller Fläche), aus
 * den dunklen Rollen auf Schwarzem Glas - unabhängig vom App-Theme (hell/dunkel), das bleibt
 * eine eigene Einstellung (siehe [WidgetGlassStyle]). */
private fun WidgetGlassStyle.iconTint(theme: KoeThemeDefinition): Color = when (this) {
    WidgetGlassStyle.WHITE -> Color(android.graphics.Color.parseColor(theme.light.accent))
    WidgetGlassStyle.BLACK -> Color(android.graphics.Color.parseColor(theme.dark.accent))
}

/**
 * Gemeinsame Glas-Basis für Home-Widgets (spec-v1.md §4 "Widgets"): füllt die ganze Zelle
 * (`fillMaxSize`) als abgerundetes Rechteck wie ein System-Widget, kein Kreis/App-Icon-Look.
 * Icon mittig, Größe über [iconFraction] der kürzeren Seite gesteuert (Standard 38 %, siehe
 * spec "ca. 35-40 %"). Wird vom Aufnahme-Widget genutzt, später auch vom Listen- und
 * Dringend-Widget.
 */
@Composable
fun WidgetGlassBox(
    style: WidgetGlassStyle,
    theme: KoeThemeDefinition,
    iconRes: Int,
    iconContentDescription: String,
    modifier: GlanceModifier = GlanceModifier,
    iconSize: Dp,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ImageProvider(style.backgroundRes())),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = iconContentDescription,
            modifier = GlanceModifier.size(iconSize),
            colorFilter = ColorFilter.tint(ColorProvider(style.iconTint(theme))),
        )
    }
}
