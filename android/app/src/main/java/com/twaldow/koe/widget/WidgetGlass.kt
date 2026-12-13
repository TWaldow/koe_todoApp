package com.twaldow.koe.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.background
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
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
 * Gemeinsame Glas-Basis für Home-Widgets (spec-v1.md §4 "Widgets"): ein Icon in festem,
 * quadratischem Kreis (nicht `fillMaxSize`, damit er bei hohen Zellen rund bleibt - siehe
 * [RecordWidget]) mit optionalem Label darunter, in Launcher-Schriftgröße. Wird vom
 * Aufnahme-Widget genutzt, später auch vom Listen- und Dringend-Widget.
 *
 * Größe/Aussehen leicht anpassbar: [circleSize] (App-Icon-Größe, Standard 56dp) und
 * [iconSize] (Standard 46 % von [circleSize]) sind die einzigen Stellschrauben hier; die
 * Glas-Transparenz/-Farben stehen in widget_glass_white.xml / widget_glass_black.xml.
 */
@Composable
fun WidgetGlassButton(
    style: WidgetGlassStyle,
    iconRes: Int,
    iconContentDescription: String,
    modifier: GlanceModifier = GlanceModifier,
    circleSize: Dp = 56.dp,
    iconSize: Dp = 26.dp,
    label: String? = null,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Box(
            modifier = GlanceModifier.size(circleSize).background(ImageProvider(style.backgroundRes())),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = iconContentDescription,
                modifier = GlanceModifier.size(iconSize),
                colorFilter = ColorFilter.tint(ColorProvider(style.iconTint())),
            )
        }
        if (label != null) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = label,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}
