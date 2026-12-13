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

/** Welcher Hintergrund (siehe widget_glass_white.xml / widget_glass_black.xml) und welche
 * Icon-Farbe zu einem [WidgetGlassStyle] gehören. */
private fun WidgetGlassStyle.backgroundRes(): Int = when (this) {
    WidgetGlassStyle.WHITE -> R.drawable.widget_glass_white
    WidgetGlassStyle.BLACK -> R.drawable.widget_glass_black
}

private fun WidgetGlassStyle.iconTint(): Color = when (this) {
    WidgetGlassStyle.WHITE -> Color(0xFF2B2B2B)
    WidgetGlassStyle.BLACK -> Color.White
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
            colorFilter = ColorFilter.tint(ColorProvider(style.iconTint())),
        )
    }
}
