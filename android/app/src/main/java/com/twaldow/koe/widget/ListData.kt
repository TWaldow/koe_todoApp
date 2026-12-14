package com.twaldow.koe.widget

import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.util.TodoSections
import com.twaldow.koe.util.describeError
import com.twaldow.koe.util.toSections
import kotlinx.coroutines.CancellationException

/** Ergebnis des Ladens für das Listen-Widget (spec-v1.md §4 "Widgets"). */
sealed interface ListData {
    /** [folder] ist der angezeigte Ordner, [open] seine offenen Todos (ohne Dringende). */
    data class Loaded(val folders: List<Folder>, val folder: Folder, val open: TodoSections) : ListData

    /** Ruhiger Einzeiler aus [describeError] - nie Host/URL. */
    data class Failed(val message: String) : ListData
}

/** Ordner nach `position` (Reihenfolge der App) - Grundlage für das Weiterschalten rundum. */
suspend fun loadFoldersByPosition(): List<Folder> = FolderRepository().getFolders().sortedBy { it.position }

/** Gewünschter Ordner, sonst (gelöscht/noch keiner gewählt) der System-Ordner, sonst der erste. */
fun resolveFolder(folders: List<Folder>, preferredId: Int?): Folder? =
    folders.firstOrNull { it.id == preferredId } ?: folders.firstOrNull { it.isSystem } ?: folders.firstOrNull()

/**
 * Lädt Ordner und die Todos des Ordners (`GET /todos?folder_id=`, schließt Dringende schon
 * aus). Nur offene Todos (`isDone == false`), Reihenfolge unverändert vom Backend.
 */
suspend fun loadListData(preferredFolderId: Int?): ListData = try {
    val folders = loadFoldersByPosition()
    val folder = resolveFolder(folders, preferredFolderId)
    if (folder == null) {
        ListData.Failed("Keine Ordner vorhanden.")
    } else {
        val open = TodoRepository().getTodosForFolder(folder.id).filter { !it.isDone }.toSections()
        ListData.Loaded(folders, folder, open)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    ListData.Failed(describeError("ListWidget", e))
}
