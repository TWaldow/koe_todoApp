package com.twaldow.koe.widget.config

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.widget.RecordWidget
import com.twaldow.koe.widget.backgroundRes
import com.twaldow.koe.widget.iconTint
import kotlinx.coroutines.launch

/**
 * Konfiguration des Aufnahme-Widgets (spec-v1.md §4 "Widget-Konfiguration"). Optional: beim
 * Hinzufügen erscheint sie nicht (`configuration_optional`), erreichbar über "Widget lange
 * drücken → Einstellungen". Optionen: nur das Glas-Design, pro Widget-Instanz gespeichert.
 * Rahmen/Buttons kommen aus [WidgetConfigScaffold], damit Listen- und Dringend-Widget später
 * dieselbe Hülle mit eigenen Optionen nutzen können.
 */
class RecordWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = configuredAppWidgetId()
        // Abbruch (Zurück) lässt das Widget unverändert bestehen.
        setResult(RESULT_CANCELED, android.content.Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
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
                WidgetConfigScaffold(
                    title = "Aufnahme-Widget",
                    onDone = {
                        WidgetSettings.setGlassStyle(context, appWidgetId, style)
                        scope.launch {
                            // Genau dieses Widget aktualisieren, nicht alle.
                            val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
                            RecordWidget().update(context, glanceId)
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
