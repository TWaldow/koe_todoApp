package com.twaldow.koe.ui.focus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.twaldow.koe.ui.theme.LocalKoeRoles
import com.twaldow.koe.ui.theme.heatmapLevelColors
import com.twaldow.koe.widget.formatFocusDate
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private const val WEEKS = 13
private val CellMax = 16.dp
private val CellGap = 3.dp
private val CellRadius = 3.dp
private val MonthRowHeight = 14.dp
private val WeekdayColumnWidth = 20.dp
private val MonthNames = listOf("Jan", "Feb", "Mär", "Apr", "Mai", "Jun", "Jul", "Aug", "Sep", "Okt", "Nov", "Dez")

/**
 * Stufe einer Zelle: -1 = leer, sonst Index in die vier Theme-Farben. [thresholds] sind die vier
 * Untergrenzen "Schwach/Mittel/Stark/Voll ab" (Standard 1/3/5/6, siehe HeatmapSettings).
 */
internal fun heatLevel(count: Int, thresholds: List<Int>): Int = when {
    count < thresholds[0] -> -1
    count < thresholds[1] -> 0
    count < thresholds[2] -> 1
    count < thresholds[3] -> 2
    else -> 3
}

/**
 * Erledigt-Heatmap im GitHub-Stil: die letzten [WEEKS] Wochen als Spalten (Montag oben, Sonntag
 * unten, heutige Woche rechts, Zukunftstage unsichtbar), Monatskürzel über den Spalten, in denen
 * ein Monat beginnt. Farben kommen aus dem Theme ([LocalKoeRoles]). Tippen auf eine Zelle zeigt kurz
 * "<Anzahl> erledigt am <Datum>", sonst steht darunter die Summe der 13 Wochen.
 */
@Composable
fun CompletionHeatmap(
    counts: Map<LocalDate, Int>,
    today: LocalDate,
    thresholds: List<Int>,
    modifier: Modifier = Modifier,
) {
    val roles = LocalKoeRoles.current
    val empty = remember(roles) { parseHex(roles.heatmapEmpty) }
    val levels = remember(roles) { heatmapLevelColors(roles.heatmapFamily, roles.background) }
    val firstMonday = remember(today) {
        today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((WEEKS - 1).toLong())
    }
    val total = remember(counts, today, firstMonday) {
        counts.entries.filter { !it.key.isBefore(firstMonday) && !it.key.isAfter(today) }.sumOf { it.value }
    }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(selected) {
        if (selected != null) {
            delay(2500)
            selected = null
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cell: Dp = minOf(CellMax, (maxWidth - WeekdayColumnWidth - CellGap * (WEEKS - 1)) / WEEKS)
        val gridWidth = cell * WEEKS + CellGap * (WEEKS - 1)
        val gridHeight = cell * 7 + CellGap * 6

        Column(modifier = Modifier.align(Alignment.TopCenter).width(WeekdayColumnWidth + gridWidth)) {
            // Monatskürzel über der Spalte, in der ein Monat beginnt (Tag 1 liegt in dieser Woche).
            Box(modifier = Modifier.fillMaxWidth().padding(start = WeekdayColumnWidth).height(MonthRowHeight)) {
                for (week in 0 until WEEKS) {
                    val monday = firstMonday.plusWeeks(week.toLong())
                    val first = (0 until 7).map { monday.plusDays(it.toLong()) }.firstOrNull { it.dayOfMonth == 1 }
                    if (first != null && !first.isAfter(today)) {
                        Text(
                            text = MonthNames[first.monthValue - 1],
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.offset(x = (cell + CellGap) * week),
                        )
                    }
                }
            }

            Row {
            // Wochentage links: Di, Do, Sa in Zeile 2, 4, 6 (Montag = Zeile 1), mittig zur Zellzeile.
            Box(modifier = Modifier.width(WeekdayColumnWidth).height(gridHeight)) {
                listOf(1 to "Di", 3 to "Do", 5 to "Sa").forEach { (row, label) ->
                    Box(
                        modifier = Modifier.offset(y = (cell + CellGap) * row).height(cell),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Canvas(
                modifier = Modifier
                    .width(gridWidth)
                    .height(gridHeight)
                    .pointerInput(firstMonday, today, cell) {
                        detectTapGestures { offset ->
                            val step = (cell + CellGap).toPx()
                            val week = (offset.x / step).toInt()
                            val row = (offset.y / step).toInt()
                            if (week !in 0 until WEEKS || row !in 0..6) return@detectTapGestures
                            val day = firstMonday.plusWeeks(week.toLong()).plusDays(row.toLong())
                            selected = if (day.isAfter(today)) null else day
                        }
                    },
            ) {
                val size = cell.toPx()
                val step = (cell + CellGap).toPx()
                for (week in 0 until WEEKS) {
                    for (row in 0..6) {
                        val day = firstMonday.plusWeeks(week.toLong()).plusDays(row.toLong())
                        if (day.isAfter(today)) continue
                        val level = heatLevel(counts[day] ?: 0, thresholds)
                        drawRoundRect(
                            color = if (level < 0) empty else levels[level.coerceAtMost(levels.lastIndex)],
                            topLeft = Offset(week * step, row * step),
                            size = Size(size, size),
                            cornerRadius = CornerRadius(CellRadius.toPx()),
                        )
                    }
                }
            }
            }

            val day = selected
            Text(
                text = if (day != null) {
                    "${counts[day] ?: 0} erledigt am ${formatFocusDate(day)}"
                } else {
                    "$total erledigt in 3 Monaten"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )

            // Legende rechtsbündig: Weniger [leer][1][2][3][4] Mehr, Zellen in Heatmap-Größe.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(CellGap, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val legendStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                val legendColor = MaterialTheme.colorScheme.onSurfaceVariant
                Text("Weniger", style = legendStyle, color = legendColor, modifier = Modifier.padding(end = 3.dp))
                (listOf(empty) + levels).forEach { c ->
                    Box(modifier = Modifier.size(cell).background(c, RoundedCornerShape(CellRadius)))
                }
                Text("Mehr", style = legendStyle, color = legendColor, modifier = Modifier.padding(start = 3.dp))
            }
        }
    }
}

private fun parseHex(hex: String): Color = Color(android.graphics.Color.parseColor(hex))
