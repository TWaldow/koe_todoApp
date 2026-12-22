package com.twaldow.koe.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.ui.theme.colorHex
import com.twaldow.koe.util.describeError
import com.twaldow.koe.widget.ListWidget
import com.twaldow.koe.widget.ListWidgetKeys
import com.twaldow.koe.widget.reload
import androidx.glance.appwidget.state.updateAppWidgetState
import com.twaldow.koe.widget.loadFoldersByPosition
import com.twaldow.koe.widget.resolveFolder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Konfiguration des Listen-Widgets (spec-v1.md §4 "Widget-Konfiguration"): Glas-Design und
 * Startordner, pro Widget-Instanz. Optional (`configuration_optional`), Rahmen aus
 * [WidgetConfigScaffold]. Ohne Auswahl startet das Widget im System-Ordner; danach merkt es
 * sich den zuletzt gezeigten Ordner selbst.
 */
class ListWidgetConfigActivity : ComponentActivity() {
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
                var folderId by remember { mutableStateOf<Int?>(null) }
                var folders by remember { mutableStateOf<List<Folder>>(emptyList()) }
                var loadError by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    try {
                        val loaded = loadFoldersByPosition()
                        folders = loaded
                        // Vorauswahl: bisheriger Ordner dieser Instanz, sonst der System-Ordner.
                        folderId = resolveFolder(loaded, WidgetSettings.listFolderId(context, appWidgetId))?.id
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        loadError = describeError("ListWidgetConfig", e)
                    }
                }

                WidgetConfigScaffold(
                    title = "Listen-Widget",
                    onDone = {
                        WidgetSettings.setGlassStyle(context, appWidgetId, style)
                        // Nur speichern, wenn die Ordner geladen wurden - sonst bleibt der bisherige Ordner.
                        folderId?.let { WidgetSettings.setListFolderId(context, appWidgetId, it) }
                        scope.launch {
                            // Genau dieses Widget aktualisieren, nicht alle.
                            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
                            val chosen = folderId
                            updateAppWidgetState(context, glanceId) { prefs ->
                                if (chosen != null) prefs[ListWidgetKeys.FOLDER] = chosen
                            }
                            ListWidget().reload(context, glanceId)
                            finishConfiguration(appWidgetId)
                        }
                    },
                ) {
                    GlassStylePicker(style) { style = it }

                    Text("Startordner", style = MaterialTheme.typography.titleMedium)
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
