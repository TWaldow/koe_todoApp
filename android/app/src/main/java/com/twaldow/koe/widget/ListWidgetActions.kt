package com.twaldow.koe.widget

import android.content.Context
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.updateAppWidgetState
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.util.TodoChanges
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.CancellationException
import java.util.concurrent.ConcurrentHashMap

/**
 * Kurzlebiger Zustand der Daten-Widgets, der nicht dauerhaft gespeichert werden muss. Ordner,
 * Seite und Fehler dagegen liegen im Glance-State der Instanz (siehe [ListWidgetKeys],
 * [WidgetKeys]), weil nur der die Komposition zuverlässig neu auslöst.
 */
object ListWidgetTransient {
    /** Gerade abgehakte Todos (id → Server hat schon geantwortet): sofort ausgeblendet. */
    val pendingDone = ConcurrentHashMap<Int, Boolean>()

    /** Zuletzt geladene Ordner nach `position`: Grundlage fürs Weiterschalten ohne Netzaufruf. */
    @Volatile
    var folders: List<Folder> = emptyList()

    /** Räumt bestätigte Einträge ab, die ein frischer Ladevorgang ohnehin nicht mehr liefert. */
    fun prune(visibleIds: Set<Int>) {
        pendingDone.entries.removeIf { it.value && it.key !in visibleIds }
    }
}

private suspend fun appWidgetId(context: Context, glanceId: GlanceId) =
    GlanceAppWidgetManager(context).getAppWidgetId(glanceId)

/**
 * ‹ / › in der Kopfzeile: Ordner wechseln (Reihenfolge nach `position`, rundum). Der nächste
 * Ordner wird innerhalb der atomaren State-Änderung aus dem aktuellen State berechnet, damit
 * schnelles Mehrfachtippen jeden Tap genau einen Schritt weiterschaltet.
 */
class SwitchFolderAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = appWidgetId(context, glanceId)
        val direction = parameters[ListWidgetKeys.DIRECTION] ?: 1
        var folders = ListWidgetTransient.folders
        var failure: String? = null
        if (folders.isEmpty()) {
            try {
                folders = loadFoldersByPosition()
                ListWidgetTransient.folders = folders
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = describeError("ListWidget", e)
            }
        }
        val error = failure
        val fallback = WidgetSettings.listFolderId(context, id)
        ListWidget().touch(context, glanceId) { prefs ->
            if (error != null) {
                prefs[WidgetKeys.ERROR] = error
            } else {
                prefs.remove(WidgetKeys.ERROR)
                val current = resolveFolder(folders, prefs[ListWidgetKeys.FOLDER] ?: fallback)
                if (current != null) {
                    val index = folders.indexOfFirst { it.id == current.id }
                    prefs[ListWidgetKeys.FOLDER] = folders[(index + direction + folders.size) % folders.size].id
                }
            }
        }
    }
}

/** Chevron unten mittig: zwischen "Einmalig" und "Wiederkehrend" umschalten (atomar im State). */
class TogglePageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        ListWidget().touch(context, glanceId) { prefs ->
            prefs.remove(WidgetKeys.ERROR)
            prefs[ListWidgetKeys.PAGE] = 1 - (prefs[ListWidgetKeys.PAGE] ?: 0)
        }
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
        completeFromWidget(context, glanceId, ListWidget(), todoId, "ListWidget")
    }
}

/** Gemeinsamer Ablauf des Abhakens im Listen- und im Dringend-Widget. */
internal suspend fun completeFromWidget(
    context: Context,
    glanceId: GlanceId,
    widget: androidx.glance.appwidget.GlanceAppWidget,
    todoId: Int,
    tag: String,
) {
    ListWidgetTransient.pendingDone[todoId] = false
    widget.touch(context, glanceId)
    try {
        TodoRepository().completeTodo(todoId)
    } catch (e: CancellationException) {
        ListWidgetTransient.pendingDone.remove(todoId)
        throw e
    } catch (e: Exception) {
        ListWidgetTransient.pendingDone.remove(todoId)
        val message = describeError(tag, e)
        widget.touch(context, glanceId) { it[WidgetKeys.ERROR] = message }
        return
    }
    // Bestätigt: bleibt ausgeblendet, bis der frische Ladevorgang es ohnehin nicht mehr liefert.
    ListWidgetTransient.pendingDone[todoId] = true
    TodoChanges.changedOutsideApp(context)
}

/** Parameter-Schlüssel der Callbacks oben und Glance-State-Schlüssel des Listen-Widgets. */
object ListWidgetKeys {
    val DIRECTION = ActionParameters.Key<Int>("direction")
    val TODO_ID = ActionParameters.Key<Int>("todo_id")

    /** Aktuell gezeigter Ordner dieser Instanz (fehlt: Startordner aus [WidgetSettings]). */
    val FOLDER = intPreferencesKey("list_folder")

    /** Aktive Seite: 0 = Einmalig, 1 = Wiederkehrend. */
    val PAGE = intPreferencesKey("list_page")
}
