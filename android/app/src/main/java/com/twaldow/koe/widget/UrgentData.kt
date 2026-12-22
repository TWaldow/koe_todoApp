package com.twaldow.koe.widget

import android.content.Context
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.CancellationException

/** Ein dringendes Todo samt Ordner (Name/Farbe fürs Widget). */
data class UrgentItem(val todo: Todo, val folder: Folder)

/** Ergebnis des Ladens für das Dringend-Widget (spec-v1.md §4 "Widgets"). */
sealed interface UrgentData {
    /** [folder] ist nur gesetzt, wenn das Widget auf einen Ordner eingestellt ist. */
    data class Loaded(val folder: Folder?, val items: List<UrgentItem>,
        /** Zeitpunkt des Cache-Stands; nur gesetzt, wenn das Laden fehlschlug und der Cache gezeigt wird. */
        val staleSince: Long? = null,
    ) : UrgentData

    /** Ruhiger Einzeiler aus [describeError] - nie Host/URL. */
    data class Failed(val message: String) : UrgentData
}

/**
 * Lädt die dringenden Todos über die bestehenden Repositories (`GET /todos/urgent`, mit
 * `folder_id` nur, wenn das Widget auf einen Ordner eingestellt ist). Ist der gewählte Ordner
 * inzwischen gelöscht, fällt es auf "Alle Ordner" zurück.
 */
suspend fun loadUrgentData(context: Context, folderId: Int?): UrgentData = try {
    val tag = WidgetCache.tag()
    val folders = FolderRepository().getFolders()
    val byId = folders.associateBy { it.id }
    val effectiveFolderId = folderId?.takeIf { it in byId }
    val todos = TodoRepository().getUrgentTodos(effectiveFolderId)
    UrgentData.Loaded(
        folder = effectiveFolderId?.let { byId[it] },
        items = todos.mapNotNull { todo -> byId[todo.folderId]?.let { UrgentItem(todo, it) } },
    ).also { WidgetCache.putUrgent(context, tag, folderId, it) }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    val message = describeError("UrgentWidget", e)
    WidgetRetry.onFailure(context, e)
    WidgetCache.urgent(context, folderId) ?: UrgentData.Failed(message)
}
