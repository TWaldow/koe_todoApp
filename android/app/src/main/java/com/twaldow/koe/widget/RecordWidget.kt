package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.voice.RecordActivity

/**
 * Aufnahme-Widget, 1x1 wie ein App-Icon (spec-v1.md §4 "Aufnahme-Widget"): rundes
 * Mikrofon-Symbol in festem, quadratischem Kreis (über [WidgetGlassButton], nicht
 * `fillMaxSize` - sonst wird der Kreis zum Oval, sobald die Zelle höher als breit ist) auf
 * dem in den Einstellungen gewählten Glas-Hintergrund, optional mit Label "Aufnahme"
 * darunter. Tippen öffnet [RecordActivity] direkt (kein Gedrückthalten - Widgets kennen nur
 * Klicks).
 */
class RecordWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val style = WidgetSettings.glassStyle(context)
        val labelEnabled = WidgetSettings.isLabelEnabled(context)
        provideContent {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .clickable(actionStartActivity(Intent(context, RecordActivity::class.java))),
                contentAlignment = Alignment.Center,
            ) {
                WidgetGlassButton(
                    style = style,
                    iconRes = R.drawable.ic_mic,
                    iconContentDescription = "Aufnahme starten",
                    label = if (labelEnabled) "Aufnahme" else null,
                )
            }
        }
    }
}
