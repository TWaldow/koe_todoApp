package com.twaldow.koe.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

/** Kurzlebiger Zustand des Listen-Widgets, der nicht dauerhaft gespeichert werden muss. */
object ListWidgetTransient {
    /** Gerade abgehakte Todos: sofort ausgeblendet, bis der Server geantwortet hat. */
    val pendingDone: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** Fehlermeldung je Widget-Instanz (ruhiger Einzeiler); wird beim nächsten Rendern angezeigt. */
    val errors = ConcurrentHashMap<Int, String>()
}

private suspend fun appWidgetId(context: Context, glanceId: GlanceId) =
    GlanceAppWidgetManager(context).getAppWidgetId(glanceId)

/** ‹ / › in der Kopfzeile: Ordner wechseln (Reihenfolge nach `position`, rundum). */
class SwitchFolderAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = appWidgetId(context, glanceId)
        val direction = parameters[ListWidgetKeys.DIRECTION] ?: 1
        try {
            val folders = loadFoldersByPosition()
            val current = resolveFolder(folders, WidgetSettings.listFolderId(context, id))
            if (current != null && folders.isNotEmpty()) {
                val index = folders.indexOfFirst { it.id == current.id }
                val next = folders[(index + direction + folders.size) % folders.size]
                WidgetSettings.setListFolderId(context, id, next.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ListWidgetTransient.errors[id] = describeError("ListWidget", e)
        }
        ListWidget().update(context, glanceId)
    }
}

/** Chevron unten mittig: zwischen "Einmalig" und "Wiederkehrend" umschalten. */
class TogglePageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = appWidgetId(context, glanceId)
        WidgetSettings.setListPage(context, id, 1 - WidgetSettings.listPage(context, id))
        ListWidget().update(context, glanceId)
    }
}

/**
 * Abhak-Kreis: blendet das Todo sofort aus, ruft `POST /todos/{id}/complete` auf und
 * aktualisiert danach alle Daten-Widgets (Listen- und Dringend-Widget, [WidgetRefresh]). Bei
 * einem Fehler erscheint das Todo wieder, dazu ein ruhiger Einzeiler (`describeError`).
 */
class CompleteTodoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val todoId = parameters[ListWidgetKeys.TODO_ID] ?: return
        val id = appWidgetId(context, glanceId)
        ListWidgetTransient.pendingDone.add(todoId)
        ListWidget().update(context, glanceId)
        try {
            TodoRepository().completeTodo(todoId)
        } catch (e: CancellationException) {
            ListWidgetTransient.pendingDone.remove(todoId)
            throw e
        } catch (e: Exception) {
            ListWidgetTransient.errors[id] = describeError("ListWidget", e)
        }
        ListWidgetTransient.pendingDone.remove(todoId)
        WidgetRefresh.all(context)
    }
}

/** Parameter-Schlüssel der Callbacks oben. */
object ListWidgetKeys {
    val DIRECTION = ActionParameters.Key<Int>("direction")
    val TODO_ID = ActionParameters.Key<Int>("todo_id")
}
