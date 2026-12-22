package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import com.twaldow.koe.R
import androidx.compose.ui.unit.sp
import androidx.glance.background
import androidx.glance.ImageProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.MainActivity
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.voice.RecordActivity

/** Mikrofon-Größe: Anteil der kürzeren Seite, mit Unter-/Obergrenze (wächst moderat mit). */
private const val RECORD_WIDGET_ICON_FRACTION = 0.4f
private val RECORD_WIDGET_ICON_MIN = 40.dp
private val RECORD_WIDGET_ICON_MAX = 64.dp

/**
 * Aufnahme-Widget (spec-v1.md §4 "Aufnahme-Widget"): abgerundetes Rechteck, das die ganze
 * Zelle füllt (über [WidgetGlassBox], wie ein System-Widget - kein Kreis/App-Icon-Look), mit
 * mittigem Mikrofon-Linien-Icon, im in den Einstellungen gewählten Glas-Hintergrund. Tippen
 * öffnet [RecordActivity] direkt (kein Gedrückthalten - Widgets kennen nur Klicks).
 */
class RecordWidget : GlanceAppWidget() {
    // Exakte Widget-Größe (1x1 bis 2x2, resizable): nur das Icon skaliert, Glasfläche füllt immer.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val style = WidgetSettings.glassStyle(context, appWidgetId)
        val theme = ThemeSettings.selectedTheme(context)
        val signedIn = ProfileStore.token() != null
        provideContent {
            if (!signedIn) {
                // Ohne Profil-Code kann nicht aufgenommen werden: Hinweis, Tippen öffnet die App (Einstieg).
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(ImageProvider(style.backgroundRes()))
                        .padding(8.dp)
                        .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "In Koe anmelden",
                        style = TextStyle(
                            color = ColorProvider(style.iconTint(theme)),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 3,
                    )
                }
                return@provideContent
            }
            val size = LocalSize.current
            val iconSize = (minOf(size.width, size.height) * RECORD_WIDGET_ICON_FRACTION)
                .coerceIn(RECORD_WIDGET_ICON_MIN, RECORD_WIDGET_ICON_MAX)
            WidgetGlassBox(
                style = style,
                theme = theme,
                iconRes = R.drawable.ic_mic,
                iconContentDescription = "Aufnahme starten",
                iconSize = iconSize,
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
