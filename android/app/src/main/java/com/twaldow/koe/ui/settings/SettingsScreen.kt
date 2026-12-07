package com.twaldow.koe.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.data.settings.ShortcutSettings
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.util.RecordShortcut
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.viewmodel.MainViewModel

private fun colorToHex(color: androidx.compose.ui.graphics.Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    isDarkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val uiState by mainViewModel.uiState.collectAsState()
    var editAfterRecording by remember {
        mutableStateOf(VoiceSettings.isEditAfterRecordingEnabled(context))
    }
    var recordShortcutEnabled by remember {
        mutableStateOf(ShortcutSettings.isRecordShortcutEnabled(context))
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
        }
    }
}
