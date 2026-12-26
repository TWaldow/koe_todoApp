package com.twaldow.koe.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.twaldow.koe.data.settings.WidgetSettings

class HeatmapMiniWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HeatmapMiniWidget()

    /** Beim ersten kleinen Heatmap-Widget das Tageswechsel-Update einplanen (gleicher Plan wie das Fokus-Widget). */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        FocusRollover.schedule(context)
    }

    /** Räumt das Design dieser Instanzen auf, wenn ein Widget entfernt wird. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetSettings.clearInstance(context, it) }
    }
}
