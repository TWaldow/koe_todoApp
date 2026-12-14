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
                    Text("Widget-Design", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                        GlassPreviewCard("Weißes Glas", WidgetGlassStyle.WHITE, style == WidgetGlassStyle.WHITE) {
                            style = WidgetGlassStyle.WHITE
                        }
                        GlassPreviewCard("Schwarzes Glas", WidgetGlassStyle.BLACK, style == WidgetGlassStyle.BLACK) {
                            style = WidgetGlassStyle.BLACK
                        }
                    }
                }
            }
        }
    }
}

/**
 * Vorschaukarte: zeigt das echte Widget (dieselben Drawables wie [com.twaldow.koe.widget.WidgetGlassBox],
 * gleiche Icon-Farbe aus dem aktiven Theme) auf einem getönten Hintergrund, damit das Glas
 * sichtbar ist. Auswahl wird durch Farbfläche + Titel markiert (kein Rand, siehe spec).
 */
@Composable
private fun RowScope.GlassPreviewCard(
    label: String,
    style: WidgetGlassStyle,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val context = LocalContext.current
    val iconTint = remember(style) { style.iconTint(ThemeSettings.selectedThemeBlocking(context)).toArgb() }
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = Modifier.size(72.dp),
                factory = { ctx -> glassPreviewView(ctx, style, iconTint) },
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun glassPreviewView(context: Context, style: WidgetGlassStyle, iconTint: Int): FrameLayout =
    FrameLayout(context).apply {
        setBackgroundResource(style.backgroundRes())
        addView(
            ImageView(context).apply {
                setImageResource(R.drawable.ic_mic)
                setColorFilter(iconTint)
            },
            FrameLayout.LayoutParams(
                (context.resources.displayMetrics.density * 32).toInt(),
                (context.resources.displayMetrics.density * 32).toInt(),
                android.view.Gravity.CENTER,
            ),
        )
    }
