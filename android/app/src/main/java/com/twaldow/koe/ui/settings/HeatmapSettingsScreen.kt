package com.twaldow.koe.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.data.settings.HeatmapSettings
import com.twaldow.koe.widget.WidgetRefresh
import com.twaldow.koe.ui.theme.LocalKoeRoles
import com.twaldow.koe.ui.theme.heatmapLevelColors

private val STEP_TITLES = listOf("Schwach ab", "Mittel ab", "Stark ab", "Voll ab")

/** Bereiche der fünf Stufen als Text: leer, schwach, mittel, stark, voll (z. B. "0", "1–2", "3–4", "5", "6+"). */
fun heatmapRanges(t: List<Int>): List<String> {
    fun range(from: Int, to: Int) = if (from == to) "$from" else "$from–$to"
    return listOf(
        range(0, t[0] - 1),
        range(t[0], t[1] - 1),
        range(t[1], t[2] - 1),
        range(t[2], t[3] - 1),
        "${t[3]}+",
    )
}

/** Zusammenfassung für die Hauptseite, z. B. "An · ab 1 / 3 / 5 / 6" oder "Aus". */
fun heatmapSummary(enabled: Boolean, t: List<Int>): String =
    if (enabled) "An · Stufen ab ${t.joinToString(" / ")}" else "Aus"

/** Unterseite "Heatmap": Schalter, Legende (live), vier Schwellen per Stepper, Zurücksetzen. */
@Composable
fun HeatmapSettingsScreen(navController: NavHostController) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(HeatmapSettings.isEnabled(context)) }
    var thresholds by remember { mutableStateOf(HeatmapSettings.thresholds(context)) }

    fun change(next: List<Int>) {
        thresholds = next
        HeatmapSettings.setThresholds(context, next)
        WidgetRefresh.all(context)
    }

    SettingsSubpage(title = "Heatmap", navController = navController) {
        SettingsSection("Anzeige", modifier = Modifier.padding(top = 0.dp), badge = "nur auf diesem Gerät") {
            SwitchRow(
                icon = Icons.Filled.Star,
                title = "Heatmap anzeigen",
                subtitle = "Auf der Fokus-Seite unter Heute | Morgen",
                checked = enabled,
                onCheckedChange = {
                    enabled = it
                    HeatmapSettings.setEnabled(context, it)
                },
            )
        }

        SettingsSection("Stufen") {
            HeatmapLegend(thresholds)
            STEP_TITLES.forEachIndexed { i, label ->
                StepperRow(
                    icon = Icons.Filled.Star,
                    title = "$label ${thresholds[i]}",
                    subtitle = "Erledigte Todos pro Tag",
                    onDecrement = { HeatmapSettings.shift(thresholds, i, -1)?.let(::change) },
                    onIncrement = { HeatmapSettings.shift(thresholds, i, +1)?.let(::change) },
                    canDecrement = HeatmapSettings.shift(thresholds, i, -1) != null,
                    canIncrement = HeatmapSettings.shift(thresholds, i, +1) != null,
                )
            }
            TextButton(
                onClick = {
                    HeatmapSettings.reset(context)
                    thresholds = HeatmapSettings.DEFAULTS
                    enabled = HeatmapSettings.isEnabled(context)
                },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Zurücksetzen")
            }
        }
    }
}

/** Fünf Farbfelder (leer + vier Stufen) mit den Bereichen darunter; ändert sich live mit den Schwellen. */
@Composable
private fun HeatmapLegend(thresholds: List<Int>) {
    val roles = LocalKoeRoles.current
    val colors = listOf(parseHeatmapHex(roles.heatmapEmpty)) + heatmapLevelColors(roles.heatmapFamily, roles.background)
    val ranges = heatmapRanges(thresholds)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.Start),
    ) {
        colors.forEachIndexed { i, color ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    modifier = Modifier
                        .size(24.dp)
                        .background(color, RoundedCornerShape(4.dp)),
                ) {}
                Text(
                    ranges[i],
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

private fun parseHeatmapHex(hex: String): Color = Color(android.graphics.Color.parseColor(hex))
