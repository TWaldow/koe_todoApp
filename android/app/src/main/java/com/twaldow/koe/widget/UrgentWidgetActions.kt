package com.twaldow.koe.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback

/**
 * Abhak-Kreis im Dringend-Widget: gleicher Ablauf wie im Listen-Widget (sofort ausblenden,
 * `POST /todos/{id}/complete`, dann alle Daten-Widgets neu laden; bei Fehler bleibt das Todo
 * sichtbar, dazu ein ruhiger Einzeiler).
 */
class CompleteUrgentTodoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val todoId = parameters[ListWidgetKeys.TODO_ID] ?: return
        completeFromWidget(context, glanceId, UrgentWidget(), todoId, "UrgentWidget")
    }
}
