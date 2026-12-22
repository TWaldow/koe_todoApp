package com.twaldow.koe.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.ui.theme.colorHex
import com.twaldow.koe.util.describeError
import com.twaldow.koe.widget.UrgentWidget
import com.twaldow.koe.widget.reload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Konfiguration des Dringend-Widgets (spec-v1.md §4 "Widget-Konfiguration"): Glas-Design und
 * Ordnerauswahl ("Alle Ordner" = Standard), pro Widget-Instanz. Optional wie beim Aufnahme-
 * Widget (`configuration_optional`), Rahmen aus [WidgetConfigScaffold].
 */
class UrgentWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = configuredAppWidgetId()
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val darkTheme = ThemeSettings.isDarkThemeBlocking(this)
        val theme = ThemeSettings.selectedThemeBlocking(this)
        setContent {
            KoeTheme(theme = theme, darkTheme = darkTheme) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                var style by remember { mutableStateOf(WidgetSettings.glassStyle(context, appWidgetId)) }
                var folderId by remember { mutableStateOf(WidgetSettings.urgentFolderId(context, appWidgetId)) }
                var folders by remember { mutableStateOf<List<Folder>>(emptyList()) }
                var loadError by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    try {
                        folders = FolderRepository().getFolders()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        loadError = describeError("UrgentWidgetConfig", e)
                    }
                }

                WidgetConfigScaffold(
                    title = "Dringend-Widget",
                    onDone = {
                        WidgetSettings.setGlassStyle(context, appWidgetId, style)
                        WidgetSettings.setUrgentFolderId(context, appWidgetId, folderId)
                        scope.launch {
                            // Genau dieses Widget aktualisieren, nicht alle.
                            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
                            UrgentWidget().reload(context, glanceId)
                            finishConfiguration(appWidgetId)
                        }
                    },
                ) {
                    GlassStylePicker(style) { style = it }

                    Text("Ordner", style = MaterialTheme.typography.titleMedium)
                    FolderOption("Alle Ordner", null, folderId == null) { folderId = null }
                    folders.forEach { folder ->
                        FolderOption(folder.name, folder.colorHex, folderId == folder.id) { folderId = folder.id }
                    }
                    loadError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolderOption(label: String, colorHex: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        if (colorHex != null) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .background(Color(android.graphics.Color.parseColor(colorHex)), CircleShape),
            )
        }
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
    }
}
