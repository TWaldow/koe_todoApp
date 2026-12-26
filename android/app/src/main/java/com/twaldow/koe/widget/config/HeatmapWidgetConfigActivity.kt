package com.twaldow.koe.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.widget.HeatmapMiniWidget
import com.twaldow.koe.widget.HeatmapMiniWidgetReceiver
import com.twaldow.koe.widget.HeatmapWidget
import com.twaldow.koe.widget.reload
import kotlinx.coroutines.launch

/**
 * Konfiguration der Heatmap-Widgets (groß und klein, spec-v1.md §4 "Widget-Konfiguration"): nur der Glas-Stil, pro
 * Widget-Instanz. Optional (`configuration_optional`), Rahmen aus [WidgetConfigScaffold].
 */
class HeatmapWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = configuredAppWidgetId()
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // Eine Activity für beide Heatmap-Widgets: der Provider der Instanz sagt, welches es ist.
        val mini = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className ==
            HeatmapMiniWidgetReceiver::class.java.name
        val darkTheme = ThemeSettings.isDarkThemeBlocking(this)
        val theme = ThemeSettings.selectedThemeBlocking(this)
        setContent {
            KoeTheme(theme = theme, darkTheme = darkTheme) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                var style by remember { mutableStateOf(WidgetSettings.glassStyle(context, appWidgetId)) }
                WidgetConfigScaffold(
                    title = if (mini) "Heatmap (klein)" else "Heatmap-Widget",
                    onDone = {
                        WidgetSettings.setGlassStyle(context, appWidgetId, style)
                        scope.launch {
                            // Genau dieses Widget aktualisieren, nicht alle.
                            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
                            (if (mini) HeatmapMiniWidget() else HeatmapWidget()).reload(context, glanceId)
                            finishConfiguration(appWidgetId)
                        }
                    },
                ) {
                    GlassStylePicker(style) { style = it }
                }
            }
        }
    }
}
