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
fun WidgetGlassStyle.backgroundRes(): Int = when (this) {
    WidgetGlassStyle.WHITE -> R.drawable.widget_glass_white
    WidgetGlassStyle.BLACK -> R.drawable.widget_glass_black
}

/** Icon-Farbe: helles Blau (#75CCFF)
 * auf Schwarzem Glas, dunkles Blau (#2E6AC6) auf Weißem Glas - unabhängig vom Farbthema und vom (hell/
 * dunkel-)Modus, das bleibt eine eigene Einstellung (siehe [WidgetGlassStyle]). */
fun WidgetGlassStyle.iconTint(theme: KoeThemeDefinition): Color = when (this) {
    WidgetGlassStyle.WHITE -> Color(android.graphics.Color.parseColor("#2E6AC6"))
    WidgetGlassStyle.BLACK -> Color(android.graphics.Color.parseColor("#75CCFF"))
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
