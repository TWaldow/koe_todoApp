package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.voice.RecordActivity

/** Mikrofon-Größe - leicht anpassbar. */
private val RECORD_WIDGET_ICON_SIZE = 48.dp

/**
 * Aufnahme-Widget (spec-v1.md §4 "Aufnahme-Widget"): abgerundetes Rechteck, das die ganze
 * Zelle füllt (über [WidgetGlassBox], wie ein System-Widget - kein Kreis/App-Icon-Look), mit
 * mittigem Mikrofon-Linien-Icon, im in den Einstellungen gewählten Glas-Hintergrund. Tippen
 * öffnet [RecordActivity] direkt (kein Gedrückthalten - Widgets kennen nur Klicks).
 */
class RecordWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val style = WidgetSettings.glassStyle(context, appWidgetId)
        val theme = ThemeSettings.selectedTheme(context)
        provideContent {
            WidgetGlassBox(
                style = style,
                theme = theme,
                iconRes = R.drawable.ic_mic,
                iconContentDescription = "Aufnahme starten",
                iconSize = RECORD_WIDGET_ICON_SIZE,
                modifier = GlanceModifier.clickable(
                    actionStartActivity(
                        Intent(context, RecordActivity::class.java)
                            .putExtra(RecordActivity.EXTRA_GLASS_STYLE, style.name),
                    ),
                ),
            )
        }
    }
}
