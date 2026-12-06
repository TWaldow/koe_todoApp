package com.twaldow.koe.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.Recurrence
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.util.TodoSections
import com.twaldow.koe.util.isUrgentCandidate
import com.twaldow.koe.util.todoDisplayOrder
import com.twaldow.koe.util.toSections
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val folders: List<Folder> = emptyList(),
    val currentFolderIndex: Int = 0,
    val urgentTodos: List<Todo> = emptyList(),
    val sections: TodoSections = TodoSections(emptyList(), emptyList(), emptyList(), emptyList()),
    val isLoading: Boolean = true,
    val error: String? = null,
    /** Kurzlebige Fehlermeldung einer einzelnen Aktion (z. B. fehlgeschlagenes Abhaken), nicht
     * der Lade-Fehler oben. Wird nach Anzeige per [MainViewModel.clearActionError] geleert. */
    val actionError: String? = null,
) {
    val currentFolder: Folder? get() = folders.getOrNull(currentFolderIndex)
}

/**
 * Thin Client: haelt nur den aktuell angezeigten Zustand im Speicher, holt bei jeder
 * Aktion frisch vom Backend statt lokal zu cachen (siehe CONTEXT.md). Activity-scoped
 * (eine Instanz, siehe MainActivity), damit Edit-/Ordner-/Voice-Screens denselben
 * Zustand sehen und nach Rückkehr per [refresh] aktualisieren können.
 */
class MainViewModel(
    private val folderRepository: FolderRepository = FolderRepository(),
    private val todoRepository: TodoRepository = TodoRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /** Zwischenspeicher für den Sprung zum Bearbeiten-Formular - kein echter State (siehe EditTodoScreen). */
    var pendingEditTodo: Todo? = null

    init {
        loadFolders()
    }

    fun loadFolders() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val folders = folderRepository.getFolders()
                val index = _uiState.value.currentFolder?.let { current ->
                    folders.indexOfFirst { it.id == current.id }.takeIf { it >= 0 }
                } ?: 0
                _uiState.update { it.copy(folders = folders, currentFolderIndex = index) }
                loadUrgentTodos()
                loadTodosForCurrentFolder()
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message ?: e.toString()) }
            }
        }
    }

    fun selectFolder(index: Int) {
        if (index == _uiState.value.currentFolderIndex) return
        _uiState.update { it.copy(currentFolderIndex = index) }
        loadUrgentTodos()
        loadTodosForCurrentFolder()
    }

    /** Nach Rückkehr von Edit-/Ordner-/Voice-Screens: alles neu laden (kein lokaler Cache). */
    fun refresh() {
        loadFolders()
    }

    /** Abhaken/Rueckgaengig per Optimistic Update (kein Snackbar-Undo mehr, siehe
     * spec-v1.md Abschnitt 4 - Rueckgaengig geht durch erneutes Antippen der Checkbox).
     * Der lokale Zustand aendert sich sofort (kein Reload, kein Lade-Indikator); schlaegt der
     * API-Call fehl, wird der vorherige Zustand wiederhergestellt und [actionError] gesetzt. */
    fun completeTodo(todo: Todo) = toggle(todo, isDone = true) { todoRepository.completeTodo(todo.id) }

    fun uncompleteTodo(todo: Todo) = toggle(todo, isDone = false) { todoRepository.uncompleteTodo(todo.id) }

    fun clearActionError() {
        _uiState.update { it.copy(actionError = null) }
    }

    private fun toggle(todo: Todo, isDone: Boolean, apiCall: suspend () -> Todo) {
        _uiState.update { relocate(it, todo.copy(isDone = isDone)) }
        viewModelScope.launch {
            try {
                val fresh = apiCall()
                _uiState.update { relocate(it, fresh) }
            } catch (e: Exception) {
                // Zurück auf den unveraenderten Stand von `todo` - nur dieses Todo wird
                // zurueckgesetzt, der Rest des inzwischen evtl. veraenderten Zustands bleibt.
                _uiState.update { relocate(it, todo).copy(actionError = e.message ?: e.toString()) }
            }
        }
    }

    /** Entfernt [updated] (per id) aus allen Listen und fuegt es sortiert dort wieder ein, wo
     * es laut seinem (neuen) Stand hingehoert - Dringend oder sein normaler Abschnitt
     * (siehe [isUrgentCandidate], [todoDisplayOrder]). */
    private fun relocate(state: MainUiState, updated: Todo): MainUiState {
        val withoutOld = state.copy(
            urgentTodos = state.urgentTodos.filterNot { it.id == updated.id },
            sections = state.sections.let { s ->
                TodoSections(
                    daily = s.daily.filterNot { it.id == updated.id },
                    weekly = s.weekly.filterNot { it.id == updated.id },
                    monthly = s.monthly.filterNot { it.id == updated.id },
                    oneTime = s.oneTime.filterNot { it.id == updated.id },
                )
            },
        )
        if (!updated.isDone && isUrgentCandidate(updated)) {
            return withoutOld.copy(urgentTodos = (withoutOld.urgentTodos + updated).sortedBy { it.dueDate })
        }
        val sections = withoutOld.sections
        val newSections = when (updated.recurrence) {
            Recurrence.DAILY -> sections.copy(daily = (sections.daily + updated).sortedWith(todoDisplayOrder))
            Recurrence.WEEKLY -> sections.copy(weekly = (sections.weekly + updated).sortedWith(todoDisplayOrder))
            Recurrence.MONTHLY -> sections.copy(monthly = (sections.monthly + updated).sortedWith(todoDisplayOrder))
            Recurrence.NONE -> sections.copy(oneTime = (sections.oneTime + updated).sortedWith(todoDisplayOrder))
        }
        return withoutOld.copy(sections = newSections)
    }

    private fun loadTodosForCurrentFolder() {
        val folder = _uiState.value.currentFolder ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val todos = todoRepository.getTodosForFolder(folder.id)
                _uiState.update { it.copy(sections = todos.toSections(), isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message ?: e.toString()) }
            }
        }
    }

    private fun loadUrgentTodos() {
        val folder = _uiState.value.currentFolder ?: return
        viewModelScope.launch {
            try {
                val urgent = todoRepository.getUrgentTodos(folder.id)
                _uiState.update { it.copy(urgentTodos = urgent) }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: e.toString()) }
            }
        }
    }
}
