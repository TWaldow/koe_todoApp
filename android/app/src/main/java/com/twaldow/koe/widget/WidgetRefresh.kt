package com.twaldow.koe.widget

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Stößt die Aktualisierung aller Widgets an, die Todo-Daten zeigen (Dringend-, Listen-, Heatmap- und
 * Fokus-Widget). Wird nach jeder Todo-/Ordneränderung aufgerufen (Abhaken, Bearbeiten/Löschen,
 * Sprach-Todos in App und RecordActivity, Abhaken im Widget); unabhängig vom Lebenszyklus der
 * aufrufenden Screens/ViewModels.
 */
object WidgetRefresh {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun all(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { RecordWidget().reloadAll(appContext) }
            runCatching { UrgentWidget().reloadAll(appContext) }
            runCatching { ListWidget().reloadAll(appContext) }
            runCatching { FocusWidget().reloadAll(appContext) }
            runCatching { HeatmapWidget().reloadAll(appContext) }
            runCatching { HeatmapMiniWidget().reloadAll(appContext) }
        }
    }
}
