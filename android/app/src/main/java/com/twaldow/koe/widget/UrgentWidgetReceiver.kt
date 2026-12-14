package com.twaldow.koe.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.twaldow.koe.data.settings.WidgetSettings

class UrgentWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UrgentWidget()

    /** Räumt Design und Ordner-Filter dieser Instanzen auf, wenn ein Widget entfernt wird. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetSettings.clearInstance(context, it) }
    }
}
