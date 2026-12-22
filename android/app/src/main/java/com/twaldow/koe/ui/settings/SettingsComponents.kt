package com.twaldow.koe.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/*
 * Wiederverwendbare Bausteine der Einstellungsseite (spec-v1.md §4 "Einstellungen"). Alle Zeilen
 * basieren auf ListItem mit trailingContent, damit Text und Schalter/Wert nie ineinanderlaufen.
 * Pro Zeile ein Icon, Titel in titleMedium, Untertitel nur wenn nötig in bodyMedium (gedämpft).
 */

private val TRANSPARENT_ITEM_COLORS
    @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun RowTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun RowSubtitle(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Gruppe mit kleinem Label in Primärfarbe. [badge] ist ein kleines Etikett neben dem Label
 * (z. B. "auf dem Server"). */
@Composable
fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            if (badge != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun SwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    ListItem(
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        colors = TRANSPARENT_ITEM_COLORS,
        leadingContent = { RowIcon(icon) },
        headlineContent = { RowTitle(title) },
        supportingContent = subtitle?.let { { RowSubtitle(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    )
}

/** Zeile mit Wert rechts; mit [onClick] zusätzlich ein Chevron und antippbar. */
@Composable
fun ValueRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    subtitle: String? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    leadingOverride: (@Composable () -> Unit)? = null,
    /** Optionaler Zusatz vor dem Wert/Pfeil, z. B. das DEV-Badge. */
    trailingExtra: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
) {
    ListItem(
        modifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier,
        colors = TRANSPARENT_ITEM_COLORS,
        leadingContent = leadingOverride ?: { RowIcon(icon) },
        headlineContent = { RowTitle(title) },
        supportingContent = subtitle?.let { { RowSubtitle(it, subtitleColor) } },
        trailingContent = if (value != null || showChevron || trailingExtra != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailingExtra?.invoke()
                    if (value != null) {
                        Text(
                            value,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (showChevron) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else null,
    )
}

/** Zeile mit "−"/"+" rechts, jede Fläche mindestens 48 dp (IconButton-Standard). */
@Composable
fun StepperRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    canDecrement: Boolean,
    canIncrement: Boolean,
) {
    ListItem(
        colors = TRANSPARENT_ITEM_COLORS,
        leadingContent = { RowIcon(icon) },
        headlineContent = { RowTitle(title) },
        supportingContent = { RowSubtitle(subtitle) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrement, enabled = canDecrement, modifier = Modifier.size(48.dp)) {
                    Icon(MINUS_ICON, contentDescription = "Weniger")
                }
                IconButton(onClick = onIncrement, enabled = canIncrement, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = "Mehr")
                }
            }
        },
    )
}

/** Titelzeile mit darunterliegender verbundener Button-Gruppe (genau eine Option aktiv). */
@Composable
fun SegmentedRow(
    icon: ImageVector,
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Column {
        ListItem(
            colors = TRANSPARENT_ITEM_COLORS,
            leadingContent = { RowIcon(icon) },
            headlineContent = { RowTitle(title) },
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        ) {
            options.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) { Text(label) }
            }
        }
    }
}

// --- Icons (Material-Pfade, da nur material-icons-core eingebunden ist) -----------------------

private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(pathData = PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()

val MIC_ICON: ImageVector = icon(
    "Mic",
    "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3zM17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11L5,11c0,3.41 2.72,6.23 6,6.72L11,21h2v-3.28c3.28,-0.48 6,-3.3 6,-6.72h-1.7z",
)

val DARK_MODE_ICON: ImageVector = icon(
    "DarkMode",
    "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4 -0.44,-0.06 -0.9,-0.1 -1.36,-0.1z",
)

val SCHEDULE_ICON: ImageVector = icon(
    "Schedule",
    "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 -8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z",
)

private val MINUS_ICON: ImageVector = icon("Remove", "M19,13H5v-2h14v2z")

val BELL_ICON: ImageVector = icon(
    "Notifications",
    "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z",
)
