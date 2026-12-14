package com.twaldow.koe.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.data.settings.ShortcutSettings
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.ui.theme.KoeThemes
import com.twaldow.koe.util.RecordShortcut
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.viewmodel.MainViewModel
import androidx.glance.appwidget.updateAll
import com.twaldow.koe.widget.RecordWidget
import kotlinx.coroutines.launch

private fun colorToHex(color: androidx.compose.ui.graphics.Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    isDarkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    selectedTheme: KoeThemeDefinition,
    onThemeChange: (KoeThemeDefinition) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val uiState by mainViewModel.uiState.collectAsState()
    var editAfterRecording by remember {
        mutableStateOf(VoiceSettings.isEditAfterRecordingEnabled(context))
    }
    var recordShortcutEnabled by remember {
        mutableStateOf(ShortcutSettings.isRecordShortcutEnabled(context))
    }
    var widgetGlassStyle by remember { mutableStateOf(WidgetSettings.glassStyle(context)) }
    var backgroundBlurEnabled by remember {
        mutableStateOf(WidgetSettings.isBackgroundBlurEnabled(context))
    }

    fun updateWidgets() {
        coroutineScope.launch { RecordWidget().updateAll(context) }
    }

    // Kein farbiger Header hier - Statusleisten-Icons richten sich nach dem Theme-Hintergrund.
    SystemBarIcons(useDarkIcons = needsDarkText(colorToHex(MaterialTheme.colorScheme.background)))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    TextButton(onClick = {
                        if (navController.previousBackStackEntry != null) navController.popBackStack()
                    }) { Text("Zurück") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text("Farbthema")
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    KoeThemes.forEach { theme ->
                        ThemeButton(
                            theme = theme,
                            selected = theme.name == selectedTheme.name,
                            onClick = { onThemeChange(theme) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dunkles Theme")
                    Text(
                        "Hell ist der Standard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isDarkTheme, onCheckedChange = onDarkThemeChange)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dringend ab X Tagen vor Deadline")
                    Text(
                        "Standard 2 Tage",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { mainViewModel.setUrgentDays((uiState.urgentDays - 1).coerceIn(0, 14)) },
                    enabled = uiState.urgentDays > 0,
                ) {
                    Text("–", style = MaterialTheme.typography.titleLarge)
                }
                Text(uiState.urgentDays.toString(), style = MaterialTheme.typography.titleMedium)
                IconButton(
                    onClick = { mainViewModel.setUrgentDays((uiState.urgentDays + 1).coerceIn(0, 14)) },
                    enabled = uiState.urgentDays < 14,
                ) {
                    Text("+", style = MaterialTheme.typography.titleLarge)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Text nach Aufnahme bearbeiten")
                    Text(
                        "Nach dem Loslassen erst Text zeigen und bestätigen, statt sofort zu senden",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = editAfterRecording,
                    onCheckedChange = {
                        editAfterRecording = it
                        VoiceSettings.setEditAfterRecordingEnabled(context, it)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Aufnahme im App-Icon-Menü")
                    Text(
                        "Gedrückthalten des App-Icons zeigt den Schnellzugriff \"Aufnahme\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = recordShortcutEnabled,
                    onCheckedChange = {
                        recordShortcutEnabled = it
                        ShortcutSettings.setRecordShortcutEnabled(context, it)
                        RecordShortcut.sync(context, it)
                    },
                )
            }

            HorizontalDivider()
            Text("Widgets", style = MaterialTheme.typography.titleMedium)

            Column {
                Text("Widget-Design")
                Text(
                    "Glas-Look für Aufnahme-, Listen- und Dringend-Widget, unabhängig vom App-Theme",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = widgetGlassStyle == WidgetGlassStyle.WHITE,
                        onClick = {
                            widgetGlassStyle = WidgetGlassStyle.WHITE
                            WidgetSettings.setGlassStyle(context, WidgetGlassStyle.WHITE)
                            updateWidgets()
                        },
                        label = { Text("Weißes Glas") },
                    )
                    FilterChip(
                        selected = widgetGlassStyle == WidgetGlassStyle.BLACK,
                        onClick = {
                            widgetGlassStyle = WidgetGlassStyle.BLACK
                            WidgetSettings.setGlassStyle(context, WidgetGlassStyle.BLACK)
                            updateWidgets()
                        },
                        label = { Text("Schwarzes Glas") },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hintergrund weichzeichnen (Test)")
                    Text(
                        "Window-Blur hinter dem Aufnahme-Screen, ab Android 12; sonst nur Abdunkeln",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = backgroundBlurEnabled,
                    onCheckedChange = {
                        backgroundBlurEnabled = it
                        WidgetSettings.setBackgroundBlurEnabled(context, it)
                    },
                )
            }
        }
    }
}

/**
 * Theme-Button: Themenname über dem Hintergrundfoto, leicht sichtbarer Name in Landessprache
 * darunter (spec-v1.md §4 "Einstellungen"); ausgewähltes Theme per Rand + Häkchen markiert.
 * [KoeThemeDefinition.imageRes]/`nativeLabel` sind optional - ohne Bild bleibt die Fläche
 * einfarbig in der Theme-Akzentfarbe.
 */
@Composable
private fun ThemeButton(theme: KoeThemeDefinition, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .width(150.dp)
            .height(90.dp)
            .clip(shape)
            .then(
                if (theme.imageRes == null) {
                    Modifier.background(Color(android.graphics.Color.parseColor(theme.light.accent)))
                } else Modifier
            )
            .clickable(onClick = onClick)
            .then(
                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
            ),
    ) {
        theme.imageRes?.let { res ->
            Image(
                painter = painterResource(res),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(90.dp),
            )
            // Abdunkeln, damit Themename/Label auf dem Foto lesbar bleiben.
            Box(modifier = Modifier.fillMaxWidth().height(90.dp).background(Color.Black.copy(alpha = 0.25f)))
        }
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(
                theme.name,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            theme.nativeLabel?.let {
                Text(it, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall)
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Ausgewählt",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
