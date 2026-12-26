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
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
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
import androidx.glance.state.PreferencesGlanceStateDefinition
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
import kotlin.math.floor

/**
 * Gemeinsame Basis der beiden Heatmap-Widgets (spec-v1.md §4 "Widgets"): Laden, Cache, Retry und
 * Aktualisierung sind für beide gleich; [layoutFor] und [Render] liefern Zellgröße und Darstellung.
 * Die Zahl der Wochen-Spalten ergibt sich aus der tatsächlichen Größe (`SizeMode.Exact`), das
 * Raster passt immer vollständig hinein; Tippen öffnet die Fokus-Seite.
 */
abstract class HeatmapGlanceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    /** Eigener Cache-Schlüssel je Widget-Typ (die Tageszahl unterscheidet sich). */
    internal abstract val cacheVariant: String

    internal abstract fun layoutFor(size: DpSize): HeatmapLayout

    @Composable
    internal abstract fun Render(
        context: Context,
        style: WidgetGlassStyle,
        theme: KoeThemeDefinition,
        thresholds: List<Int>,
        data: HeatmapData,
        layout: HeatmapLayout,
    )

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
        val startDays = layoutFor(startSize).days
        val startData = loadHeatmapData(context, startDays, cacheVariant)
        provideContent {
            val prefs = currentState<Preferences>()
            val refresh = prefs[WidgetKeys.REFRESH] ?: 0L
            val style = remember(refresh) { WidgetSettings.glassStyle(context, appWidgetId) }
            val theme = remember(refresh) { ThemeSettings.selectedThemeBlocking(context) }
            val thresholds = remember(refresh) { HeatmapSettings.thresholds(context) }
            val layout = layoutFor(LocalSize.current)
            val loaded = loadedState(startDays to startRefresh, startData, layout.days to refresh) {
                loadHeatmapData(context, layout.days, cacheVariant)
            }
            Render(context, style, theme, thresholds, loaded.value, layout)
        }
    }
}

/** Heatmap (2x2, in der Breite ziehbar): Monatskürzel, Fußzeile "N erledigt". */
class HeatmapWidget : HeatmapGlanceWidget() {
    override val cacheVariant = "heatmap"

    override fun layoutFor(size: DpSize) = heatmapLayout(size)

    @Composable
    override fun Render(
        context: Context,
        style: WidgetGlassStyle,
        theme: KoeThemeDefinition,
        thresholds: List<Int>,
        data: HeatmapData,
        layout: HeatmapLayout,
    ) = HeatmapContent(context, style, theme, thresholds, data, layout)
}

/** Heatmap klein (1x1): nur die Kästchen der letzten Wochen, ohne Beschriftung. */
class HeatmapMiniWidget : HeatmapGlanceWidget() {
    override val cacheVariant = "heatmap_mini"

    override fun layoutFor(size: DpSize) = heatmapMiniLayout(size)

    @Composable
    override fun Render(
        context: Context,
        style: WidgetGlassStyle,
        theme: KoeThemeDefinition,
        thresholds: List<Int>,
        data: HeatmapData,
        layout: HeatmapLayout,
    ) = HeatmapMiniContent(context, style, theme, thresholds, data, layout)
}

/** Zellen-Layout für eine Widget-Größe: Zellgröße, Abstand, Spaltenzahl (Wochen) und Tage für den Abruf. */
internal class HeatmapLayout(val cell: Dp, val weeks: Int, val gap: Dp, val weekdayWidth: Dp = 0.dp) {
    val days: Int get() = weeks * 7
    val step: Dp get() = cell + gap

    /** Breite des Rasters (ohne Abstand nach der letzten Spalte). */
    val gridWidth: Dp get() = step * weeks - gap

    /** Gesamtbreite inkl. Wochentags-Spalte (0 dp, wenn keine gezeigt wird). */
    val blockWidth: Dp get() = weekdayWidth + gridWidth
}

private val PaddingH = 8.dp
private val PaddingV = 6.dp
private val Gap = 2.dp
private val MonthRow = 11.dp
private val FooterRow = 13.dp

/** Reserve gegen Rundungsfehler der Pixelwerte und Abweichungen der gemeldeten Widget-Breite. */
private val WidthSafety = 6.dp
private val CellMin = 4.dp
private val CellMax = 16.dp
/** Wochentags-Kürzel (Di, Do, Sa) nur, wenn die Zelle und die Wochenzahl danach noch großzügig sind. */
private val WeekdayColumn = 16.dp
private val WeekdayMinCell = 8.dp
private const val WEEKDAY_MIN_WEEKS = 8
private const val MIN_WEEKS = 5
private const val MAX_WEEKS = 52

private fun floorDp(value: Dp) = Dp(floor(value.value))

/** Wie viele Spalten (Zelle + Abstand, die letzte ohne Abstand) in [width] passen. */
private fun fitWeeks(width: Dp, cell: Dp, gap: Dp) = ((width + gap) / (cell + gap)).toInt()

/**
 * Die Zelle ist höchstens so groß, wie die Höhe (7 Zeilen + Monats- und Fußzeile) erlaubt; passen
 * so weniger als [MIN_WEEKS] Spalten in die Breite, schrumpft sie. Die Spaltenzahl ist immer das,
 * was wirklich hineinpasst - das Raster ist also nie breiter als das Widget.
 */
internal fun heatmapLayout(size: DpSize): HeatmapLayout {
    val gridHeight = size.height - PaddingV * 2 - MonthRow - FooterRow
    val gridWidth = size.width - PaddingH * 2 - WidthSafety
    var cell = floorDp(minOf((gridHeight - Gap * 6) / 7, CellMax)).coerceAtLeast(CellMin)
    if (fitWeeks(gridWidth, cell, Gap) < MIN_WEEKS) {
        cell = floorDp((gridWidth - Gap * (MIN_WEEKS - 1)) / MIN_WEEKS).coerceAtLeast(CellMin)
    }
    val weekdayWidth = if (cell >= WeekdayMinCell && fitWeeks(gridWidth - WeekdayColumn, cell, Gap) >= WEEKDAY_MIN_WEEKS) WeekdayColumn else 0.dp
    return HeatmapLayout(cell, fitWeeks(gridWidth - weekdayWidth, cell, Gap).coerceIn(1, MAX_WEEKS), Gap, weekdayWidth)
}

private val MiniPadding = 5.dp
private val MiniGap = 1.dp
private const val MINI_WEEKS = 5

/** 1x1: feste 5 Wochen, Zelle aus der kleineren Seite; das Raster sitzt zentriert. */
internal fun heatmapMiniLayout(size: DpSize): HeatmapLayout {
    val byHeight = (size.height - MiniPadding * 2 - MiniGap * 6) / 7
    val byWidth = (size.width - MiniPadding * 2 - MiniGap * (MINI_WEEKS - 1)) / MINI_WEEKS
    val cell = floorDp(minOf(byHeight, byWidth)).coerceAtLeast(2.dp)
    return HeatmapLayout(cell, MINI_WEEKS, MiniGap)
}

private val MonthNames = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")
private val MonthLabelWidth = 22.dp

/** Erster Montag des sichtbaren Zeitraums: die aktuelle Woche ist immer die letzte Spalte. */
private fun firstMonday(today: LocalDate, weeks: Int): LocalDate =
    today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())

/** Zellfarben wie in der App: Farben des Themes (hell zum Weißen, dunkel zum Schwarzen Glas). */
private class GlassHeatmapColors(val empty: Color, val levels: List<Color>)

private fun heatmapColors(style: WidgetGlassStyle, theme: KoeThemeDefinition): GlassHeatmapColors {
    val roles = if (style == WidgetGlassStyle.WHITE) theme.light else theme.dark
    return GlassHeatmapColors(hex(roles.heatmapEmpty), heatmapLevelColors(roles.heatmapFamily, roles.background))
}

/** Das Raster: Spalten = Wochen (Montag oben), Zukunftstage leer, Stufen nach [thresholds]. */
@Composable
private fun HeatmapGrid(
    layout: HeatmapLayout,
    firstMonday: LocalDate,
    loaded: HeatmapData.Loaded,
    thresholds: List<Int>,
    colors: GlassHeatmapColors,
) {
    Row {
        for (week in 0 until layout.weeks) {
            Column(modifier = GlanceModifier.padding(end = if (week < layout.weeks - 1) layout.gap else 0.dp)) {
                for (row in 0..6) {
                    val day = firstMonday.plusWeeks(week.toLong()).plusDays(row.toLong())
                    val cellModifier = GlanceModifier.size(layout.cell)
                    val withGap = if (row < 6) GlanceModifier.padding(bottom = layout.gap) else GlanceModifier
                    Box(modifier = withGap) {
                        if (day.isAfter(loaded.today)) {
                            Spacer(cellModifier)
                        } else {
                            val level = heatLevel(loaded.counts[day] ?: 0, thresholds)
                            val color = if (level < 0) colors.empty else colors.levels[level.coerceAtMost(colors.levels.lastIndex)]
                            val radius = if (layout.cell >= 6.dp) 2.dp else 1.dp
                            Box(modifier = cellModifier.background(ColorProvider(color)).cornerRadius(radius)) {}
                        }
                    }
                }
            }
        }
    }
}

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
    val colors = heatmapColors(style, theme)
    val first = firstMonday(loaded.today, layout.weeks)
    val total = loaded.counts.entries.filter { !it.key.isBefore(first) && !it.key.isAfter(loaded.today) }.sumOf { it.value }

    Column(modifier = base.clickable(open).padding(horizontal = PaddingH, vertical = PaddingV)) {
        // Rechtsbündig: Was nicht passt, fällt links weg (ältere Wochen), nie rechts.
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Spacer(GlanceModifier.defaultWeight())
            Column(modifier = GlanceModifier.width(layout.blockWidth)) {
                MonthLabels(first, loaded.today, layout, p)
                Row {
                    if (layout.weekdayWidth > 0.dp) WeekdayLabels(layout, p)
                    HeatmapGrid(layout, first, loaded, thresholds, colors)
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

/** 1x1: nur Kästchen, zentriert; Fehler als winziger Einzeiler. */
@Composable
private fun HeatmapMiniContent(
    context: Context,
    style: WidgetGlassStyle,
    theme: KoeThemeDefinition,
    thresholds: List<Int>,
    data: HeatmapData,
    layout: HeatmapLayout,
) {
    val p = widgetPalette(style, theme)
    val base = GlanceModifier.fillMaxSize()
        .background(ImageProvider(style.backgroundRes()))
        .clickable(openFocus(context, PlanDay.TODAY))
    if (data is HeatmapData.Failed) {
        Box(modifier = base.padding(4.dp), contentAlignment = Alignment.Center) {
            Text(
                text = data.message,
                style = TextStyle(color = ColorProvider(p.muted), fontSize = 10.sp, textAlign = TextAlign.Center),
                maxLines = 4,
            )
        }
        return
    }
    val loaded = data as HeatmapData.Loaded
    Box(modifier = base, contentAlignment = Alignment.Center) {
        HeatmapGrid(layout, firstMonday(loaded.today, layout.weeks), loaded, thresholds, heatmapColors(style, theme))
    }
}

/** "Di", "Do", "Sa" links neben den Zeilen 2, 4 und 6 (Montag = Zeile 1); gleiche Zeilenhöhe wie das Raster. */
@Composable
private fun WeekdayLabels(layout: HeatmapLayout, p: WidgetPalette) {
    Column(modifier = GlanceModifier.width(layout.weekdayWidth)) {
        // Je zwei Zeilen (Mo+Di, Mi+Do, Fr+Sa) ein Feld, Text unten = die geradzahlige Zeile.
        listOf("Di", "Do", "Sa").forEach { label ->
            Box(modifier = GlanceModifier.width(layout.weekdayWidth).height(layout.step * 2), contentAlignment = Alignment.BottomStart) {
                Text(
                    text = label,
                    style = TextStyle(color = ColorProvider(p.muted), fontSize = 8.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(bottom = layout.gap),
                )
            }
        }
        Spacer(GlanceModifier.height(layout.cell))
    }
}

/**
 * Monatskürzel über der Spalte, in der ein Monat beginnt - nur, wenn bis zum nächsten Monatsanfang
 * (bzw. Ende) genug Platz für das Kürzel ist.
 */
@Composable
private fun MonthLabels(firstMonday: LocalDate, today: LocalDate, layout: HeatmapLayout, p: WidgetPalette) {
    val step = layout.step
    val starts = (0 until layout.weeks).mapNotNull { week ->
        val monday = firstMonday.plusWeeks(week.toLong())
        val first = (0 until 7).map { monday.plusDays(it.toLong()) }.firstOrNull { it.dayOfMonth == 1 }
        if (first != null && !first.isAfter(today)) week to first.monthValue else null
    }
    Row(modifier = GlanceModifier.fillMaxWidth().height(MonthRow).padding(start = layout.weekdayWidth)) {
        if (starts.firstOrNull()?.first != 0) {
            val until = starts.firstOrNull()?.first ?: layout.weeks
            Spacer(GlanceModifier.width((step * until).coerceAtMost(layout.gridWidth)))
        }
        starts.forEachIndexed { index, (week, month) ->
            val next = starts.getOrNull(index + 1)?.first ?: layout.weeks
            // Die letzte Spalte hat keinen Abstand danach.
            val span = step * (next - week) - (if (next == layout.weeks) layout.gap else 0.dp)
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
