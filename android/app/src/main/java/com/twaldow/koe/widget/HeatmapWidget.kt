package com.twaldow.koe.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.ImageProvider
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.data.settings.HeatmapSettings
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.ui.focus.heatLevel
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.ui.theme.heatmapLevelColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.getAppWidgetState

/**
 * Heatmap-Widget (spec-v1.md §4 "Widgets"): dieselbe Erledigt-Heatmap wie auf der Fokus-Seite
 * (Montag oben, heutige Woche rechts, Zukunftstage leer), Monatskürzel über den Spalten und
 * "N erledigt" für den sichtbaren Zeitraum. Die Zahl der Wochen-Spalten ergibt sich aus der
 * tatsächlichen Größe ([heatmapLayout]); Tippen öffnet die Fokus-Seite.
 */
class HeatmapWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val state = getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        val startRefresh = state[WidgetKeys.REFRESH] ?: 0L
        // Startgröße aus den Widget-Optionen (Hochformat), damit nichts flackert; weicht die echte
        // Größe ab, lädt die Komposition mit der passenden Tageszahl neu.
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(appWidgetId)
        val startSize = DpSize(
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110).dp,
            options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110).dp,
        )
        val startDays = heatmapLayout(startSize).days
        val startData = loadHeatmapData(context, startDays)
        provideContent {
            val prefs = currentState<Preferences>()
            val refresh = prefs[WidgetKeys.REFRESH] ?: 0L
            val style = remember(refresh) { WidgetSettings.glassStyle(context, appWidgetId) }
            val theme = remember(refresh) { ThemeSettings.selectedThemeBlocking(context) }
            val thresholds = remember(refresh) { HeatmapSettings.thresholds(context) }
            val layout = heatmapLayout(LocalSize.current)
            val loaded = loadedState(startDays to startRefresh, startData, layout.days to refresh) {
                loadHeatmapData(context, layout.days)
            }
            HeatmapContent(context, style, theme, thresholds, loaded.value, layout)
        }
    }

}

/** Zellen-Layout für eine Widget-Größe: Zellgröße, Spaltenzahl (Wochen) und Tage für den Abruf. */
internal class HeatmapLayout(val cell: Dp, val weeks: Int, val showMonths: Boolean) {
    val days: Int get() = weeks * 7
}

private val PaddingH = 8.dp
private val PaddingV = 6.dp
private val Gap = 2.dp
private val MonthRow = 11.dp
private val FooterRow = 13.dp
private val CellMin = 8.dp
private val CellMax = 14.dp
private const val MIN_WEEKS = 5
private const val MAX_WEEKS = 26

/** Zellgröße aus der Höhe (7 Zeilen + Monatszeile + Fußzeile), Spalten aus der Breite. */
internal fun heatmapLayout(size: DpSize): HeatmapLayout {
    val gridHeight = size.height - PaddingV * 2 - MonthRow - FooterRow
    val cell = ((gridHeight - Gap * 6) / 7).coerceIn(CellMin, CellMax)
    val gridWidth = size.width - PaddingH * 2
    val weeks = ((gridWidth + Gap) / (cell + Gap)).toInt().coerceIn(MIN_WEEKS, MAX_WEEKS)
    return HeatmapLayout(cell, weeks, showMonths = true)
}

private val MonthNames = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
private val MonthLabelWidth = 22.dp

@Composable
private fun HeatmapContent(
    context: Context,
    style: WidgetGlassStyle,
    theme: KoeThemeDefinition,
    thresholds: List<Int>,
    data: HeatmapData,
    layout: HeatmapLayout,
) {
    val p = widgetPalette(style, theme)
    val base = GlanceModifier.fillMaxSize().background(ImageProvider(style.backgroundRes()))
    val open = openFocus(context, PlanDay.TODAY)

    if (data is HeatmapData.Failed) {
        CenteredLine(base, data.message, p, open)
        return
    }
    val loaded = data as HeatmapData.Loaded
    // Wie in der App: Farben des Themes (hell zum Weißen, dunkel zum Schwarzen Glas).
    val roles = if (style == WidgetGlassStyle.WHITE) theme.light else theme.dark
    val empty = hex(roles.heatmapEmpty)
    val levels = heatmapLevelColors(roles.heatmapFamily, roles.background)

    val today = loaded.today
    val firstMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((layout.weeks - 1).toLong())
    val total = loaded.counts.entries.filter { !it.key.isBefore(firstMonday) && !it.key.isAfter(today) }.sumOf { it.value }
    val step = layout.cell + Gap

    Column(modifier = base.clickable(open).padding(horizontal = PaddingH, vertical = PaddingV)) {
        MonthLabels(firstMonday, today, layout, step, p)
        Row {
            for (week in 0 until layout.weeks) {
                Column(modifier = GlanceModifier.padding(end = if (week < layout.weeks - 1) Gap else 0.dp)) {
                    for (row in 0..6) {
                        val day = firstMonday.plusWeeks(week.toLong()).plusDays(row.toLong())
                        val cellModifier = GlanceModifier.size(layout.cell)
                        val withGap = if (row < 6) GlanceModifier.padding(bottom = Gap) else GlanceModifier
                        Box(modifier = withGap) {
                            if (day.isAfter(today)) {
                                Spacer(cellModifier)
                            } else {
                                val level = heatLevel(loaded.counts[day] ?: 0, thresholds)
                                val color = if (level < 0) empty else levels[level.coerceAtMost(levels.lastIndex)]
                                Box(modifier = cellModifier.background(ColorProvider(color)).cornerRadius(2.dp)) {}
                            }
                        }
                    }
                }
            }
        }
        val footer = buildString {
            append("$total erledigt")
            loaded.staleSince?.let { append(" · ").append(formatStaleStamp(it)) }
        }
        Text(
            text = footer,
            style = TextStyle(color = ColorProvider(p.muted), fontSize = 10.sp, textAlign = TextAlign.Start),
            modifier = GlanceModifier.fillMaxWidth().padding(top = 3.dp),
            maxLines = 1,
        )
    }
}

/**
 * Monatskürzel über der Spalte, in der ein Monat beginnt - nur, wenn bis zum nächsten Monatsanfang
 * (bzw. Ende) genug Platz für das Kürzel ist.
 */
@Composable
private fun MonthLabels(firstMonday: LocalDate, today: LocalDate, layout: HeatmapLayout, step: Dp, p: WidgetPalette) {
    val starts = (0 until layout.weeks).mapNotNull { week ->
        val monday = firstMonday.plusWeeks(week.toLong())
        val first = (0 until 7).map { monday.plusDays(it.toLong()) }.firstOrNull { it.dayOfMonth == 1 }
        if (first != null && !first.isAfter(today)) week to first.monthValue else null
    }
    Row(modifier = GlanceModifier.fillMaxWidth().height(MonthRow)) {
        if (starts.firstOrNull()?.first != 0) {
            val until = starts.firstOrNull()?.first ?: layout.weeks
            Spacer(GlanceModifier.width(step * until))
        }
        starts.forEachIndexed { index, (week, month) ->
            val next = starts.getOrNull(index + 1)?.first ?: layout.weeks
            val span = step * (next - week)
            Box(modifier = GlanceModifier.width(span).height(MonthRow)) {
                if (span >= MonthLabelWidth) {
                    Text(
                        text = MonthNames[month - 1],
                        style = TextStyle(color = ColorProvider(p.muted), fontSize = 9.sp, fontWeight = FontWeight.Normal),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
