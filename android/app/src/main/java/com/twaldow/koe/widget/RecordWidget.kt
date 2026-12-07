package com.twaldow.koe.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import com.twaldow.koe.R
import com.twaldow.koe.ui.voice.RecordActivity

/**
 * Aufnahme-Widget, 1x1 wie ein App-Icon (spec-v1.md §4 "Aufnahme-Widget"): rundes
 * Mikrofon-Symbol auf halbtransparentem Glas-Hintergrund. Tippen öffnet [RecordActivity]
 * direkt (kein Gedrückthalten - Widgets kennen nur Klicks).
 */
class RecordWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .background(ImageProvider(R.drawable.widget_glass_background))
                    .clickable(actionStartActivity(Intent(context, RecordActivity::class.java))),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_mic),
                    contentDescription = "Aufnahme starten",
                    modifier = GlanceModifier.size(28.dp),
                    colorFilter = ColorFilter.tint(ColorProvider(Color.White)),
                )
            }
        }
    }
}
