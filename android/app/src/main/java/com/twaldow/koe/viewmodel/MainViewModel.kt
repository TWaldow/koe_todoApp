package com.twaldow.koe.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.SettingsRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.Recurrence
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.util.TodoSections
import com.twaldow.koe.util.describeError
import com.twaldow.koe.util.isUrgentCandidate
import com.twaldow.koe.util.todoDisplayOrder
import com.twaldow.koe.util.toSections
import com.twaldow.koe.util.urgentDisplayOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import com.twaldow.koe.util.TodoChanges
import kotlinx.coroutines.launch

/** Zuletzt geladene Daten eines Ordners - zum ruhigen Wiederanzeigen beim Ordnerwechsel. */
@Immutable
data class FolderData(val urgentTodos: List<Todo>, val sections: TodoSections)

/** Erst nach dieser Verzögerung erscheint beim Ordnerwechsel eine Ladeanzeige (spürbar lange). */
private const val FOLDER_SPINNER_DELAY_MS = 300L

@Immutable
data class MainUiState(
    val folders: List<Folder> = emptyList(),
    val currentFolderIndex: Int = 0,
    val urgentTodos: List<Todo> = emptyList(),
    val sections: TodoSections = TodoSections(emptyList(), emptyList(), emptyList(), emptyList()),
    /** Schwelle fuer den Dringend-Bereich (Einstellungen, Standard 2 bis zum ersten Laden). */
    val urgentDays: Int = 2,
    /** Nur fuer den allerersten Ladevorgang (noch keine Ordnerdaten da) - zeigt den
     * Vollbild-Spinner. Ein [refresh] (Pull-to-Refresh, Auto-Reload nach Fehler) läuft über
     * [isRefreshing] und lässt die Liste dabei sichtbar, siehe spec-v1.md "Polish" Punkt 4. */
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    /** Ordner, zu dem [sections]/[urgentTodos] gehören (null: noch nichts für den aktuellen Ordner da). */
    val loadedFolderId: Int? = null,
    /** Ladekreis für einen Ordner ohne Daten - erst nach [FOLDER_SPINNER_DELAY_MS] true. */
    val showFolderSpinner: Boolean = false,
    /** Daten bereits besuchter Ordner (für die Nachbarseiten beim Wischen und den Rückwechsel). */
    val folderCache: Map<Int, FolderData> = emptyMap(),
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
private const val TAG = "MainViewModel"
private const val RESUME_THROTTLE_MS = 2_000L

class MainViewModel(
    private val folderRepository: FolderRepository = FolderRepository(),
    private val todoRepository: TodoRepository = TodoRepository(),
    private val settingsRepository: SettingsRepository = SettingsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    /** Wird nach jeder Todo-Änderung gerufen (Abhaken, Neuladen nach Bearbeiten/Löschen/Sprach-Todos),
     * damit Widgets nachziehen - gesetzt von MainActivity (siehe widget/WidgetRefresh.kt). */
    var onTodosChanged: (() -> Unit)? = null

    /** Ordner, zu dem ein Widget-Tipp die App öffnen soll; MainScreen springt dorthin und leert ihn. */
    private val _pendingFolderId = MutableStateFlow<Int?>(null)
    val pendingFolderId: StateFlow<Int?> = _pendingFolderId.asStateFlow()

    fun requestFolder(folderId: Int) { _pendingFolderId.value = folderId }

    fun consumePendingFolder() { _pendingFolderId.value = null }

    /** Zwischenspeicher für den Sprung zum Bearbeiten-Formular - kein echter State (siehe EditTodoScreen). */
    var pendingEditTodo: Todo? = null

    /** Fokus-Seite: Tag, für den ein neu angelegtes Todo gleich eingeplant wird (Zwischenspeicher wie oben). */
    var pendingPlan: com.twaldow.koe.domain.model.PlanDay? = null

    /** Zeitpunkt des letzten Ladens (Drosselung des stillen Neuladens beim Zurückkehren in die App). */
    private var lastLoadAt = 0L

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeExternalChanges() {
        // Todos außerhalb der App geändert (Aufnahme-Screen, Widget, Benachrichtigung): still neu laden.
        viewModelScope.launch {
            TodoChanges.events.debounce(300).collect { refresh(quiet = true) }
        }
    }

    init {
        loadFolders()
        loadUrgentDays()
        observeExternalChanges()
    }

    /** Beim Zurückkehren in den Vordergrund: still neu laden, höchstens alle 2 s (fängt alles ab,
     * was das Signal verpasst hat). Beim allerersten Start lädt schon [init]. */
    fun refreshOnResume() {
        if (System.currentTimeMillis() - lastLoadAt < RESUME_THROTTLE_MS) return
        refresh(quiet = true)
    }

    fun loadFolders() {
        lastLoadAt = System.currentTimeMillis()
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
                _uiState.update { it.copy(isLoading = false, error = describeError(TAG, e)) }
            }
        }
    }

    /** Beim App-Start: Dringend-Schwelle laden und die Server-Zeitzone mit der des Geräts
     * abgleichen (spec-v1.md §1 "Settings"). Fehler bleiben still - die Einstellungsseite
     * versucht es beim Öffnen erneut und meldet dort. */
    private fun loadUrgentDays() {
        viewModelScope.launch {
            try {
                val settings = settingsRepository.getSettingsSyncingTimezone(java.time.ZoneId.systemDefault().id)
                _uiState.update { it.copy(urgentDays = settings.urgentDays) }
            } catch (_: Exception) {
                // Standardwert in MainUiState.urgentDays bleibt stehen.
            }
        }
    }

    fun selectFolder(index: Int) {
        if (index == _uiState.value.currentFolderIndex) return
        _uiState.update { s ->
            // Stand des verlassenen Ordners merken, den des neuen (falls bekannt) sofort zeigen -
            // ohne Ladeanzeige; das Nachladen läuft danach still im Hintergrund.
            val cache = s.currentFolder
                ?.takeIf { it.id == s.loadedFolderId }
                ?.let { s.folderCache + (it.id to FolderData(s.urgentTodos, s.sections)) }
                ?: s.folderCache
            val target = s.folders.getOrNull(index)
            val cached = target?.let { cache[it.id] }
            s.copy(
                currentFolderIndex = index,
                folderCache = cache,
                showFolderSpinner = false,
                loadedFolderId = if (cached != null) target.id else null,
                urgentTodos = cached?.urgentTodos ?: s.urgentTodos,
                sections = cached?.sections ?: s.sections,
            )
        }
        loadUrgentTodos()
        loadTodosForCurrentFolder()
    }

    /** Nach Rückkehr von Edit-/Ordner-/Voice-Screens, Pull-to-Refresh und dem Auto-Reload nach
     * einem Fehler: alles neu laden (kein lokaler Cache) - aber ruhig, ueber [isRefreshing]
     * statt [isLoading], damit die bisherige Liste sichtbar bleibt statt zu leeren
     * (spec-v1.md "Polish" Punkt 4). Nur beim allerersten Laden (noch keine Ordner da) nutzt
     * [loadFolders] stattdessen den Vollbild-Spinner. */
    /**
     * Ordner-Reihenfolge ändern (Ziehen in der Ordnerverwaltung): sofort lokal übernehmen, dann
     * `PUT /folders/order`; bei Fehler die alte Reihenfolge zurück und [onFailure] mit dem ruhigen
     * Hinweis. Danach ziehen Widgets und Hauptansicht nach. Der angezeigte Ordner bleibt derselbe.
     */
    fun reorderFolders(newOrder: List<Folder>, onFailure: (String) -> Unit) {
        val previous = _uiState.value.folders
        if (newOrder.map { it.id } == previous.map { it.id }) return
        fun List<Folder>.applyTo(s: MainUiState): MainUiState {
            val index = s.currentFolder?.let { c -> indexOfFirst { it.id == c.id }.takeIf { it >= 0 } } ?: 0
            return s.copy(folders = this, currentFolderIndex = index)
        }
        _uiState.update { newOrder.applyTo(it) }
        viewModelScope.launch {
            try {
                val saved = folderRepository.reorderFolders(newOrder.map { it.id })
                _uiState.update { saved.applyTo(it) }
                onTodosChanged?.invoke()
            } catch (e: Exception) {
                _uiState.update { previous.applyTo(it) }
                onFailure(describeError(TAG, e))
            }
        }
    }

    fun refresh(quiet: Boolean = false) {
        if (_uiState.value.folders.isEmpty()) {
            if (!quiet || !_uiState.value.isLoading) loadFolders()
            return
        }
        lastLoadAt = System.currentTimeMillis()
        viewModelScope.launch {
            // "Still": ohne Pull-to-Refresh-Anzeige; Fehler lassen die vorhandene Liste unverändert stehen.
            if (!quiet) _uiState.update { it.copy(isRefreshing = true) }
            try {
                val folders = folderRepository.getFolders()
                val index = _uiState.value.currentFolder?.let { current ->
                    folders.indexOfFirst { it.id == current.id }.takeIf { it >= 0 }
                } ?: 0
                _uiState.update { it.copy(folders = folders, currentFolderIndex = index, error = if (quiet) it.error else null) }
                refreshTodosForCurrentFolder(quiet)
            } catch (e: Exception) {
                if (!quiet) _uiState.update { it.copy(error = describeError(TAG, e)) }
            } finally {
                if (!quiet) _uiState.update { it.copy(isRefreshing = false) }
                onTodosChanged?.invoke()
            }
        }
    }

    private suspend fun refreshTodosForCurrentFolder(quiet: Boolean = false) {
        val folder = _uiState.value.currentFolder ?: return
        try {
            val urgent = todoRepository.getUrgentTodos(folder.id)
            val todos = todoRepository.getTodosForFolder(folder.id)
            _uiState.update {
                if (it.currentFolder?.id != folder.id) it
                else it.copy(urgentTodos = urgent, sections = todos.toSections(), loadedFolderId = folder.id, error = if (quiet) it.error else null)
            }
        } catch (e: Exception) {
            if (!quiet) _uiState.update { it.copy(error = describeError(TAG, e)) }
        }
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

    /** Aus den Einstellungen: Die Schwelle wurde dort auf dem Server gespeichert - hier nur
     * übernehmen und die Listen neu laden. */
    fun onUrgentDaysChanged(days: Int) {
        _uiState.update { it.copy(urgentDays = days) }
        loadUrgentTodos()
        loadTodosForCurrentFolder()
    }

    private fun toggle(todo: Todo, isDone: Boolean, apiCall: suspend () -> Todo) {
        _uiState.update { relocate(it, todo.copy(isDone = isDone)) }
        viewModelScope.launch {
            try {
                val fresh = apiCall()
                onTodosChanged?.invoke()
                _uiState.update { relocate(it, fresh) }
            } catch (e: Exception) {
                // Zurück auf den unveraenderten Stand von `todo` - nur dieses Todo wird
                // zurueckgesetzt, der Rest des inzwischen evtl. veraenderten Zustands bleibt.
                _uiState.update { relocate(it, todo).copy(actionError = describeError(TAG, e)) }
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
        if (!updated.isDone && isUrgentCandidate(updated, state.urgentDays)) {
            return withoutOld.copy(urgentTodos = (withoutOld.urgentTodos + updated).sortedWith(urgentDisplayOrder))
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

    private var todosJob: Job? = null

    /** Lädt die Todos des aktuellen Ordners. Hat der Ordner schon Daten ([MainUiState.loadedFolderId]),
     * läuft das still; sonst erscheint der Ladekreis erst nach [FOLDER_SPINNER_DELAY_MS]. */
    private fun loadTodosForCurrentFolder() {
        val folder = _uiState.value.currentFolder ?: return
        todosJob?.cancel()
        todosJob = viewModelScope.launch {
            val hasData = _uiState.value.loadedFolderId == folder.id
            val spinner = if (hasData) null else launch {
                delay(FOLDER_SPINNER_DELAY_MS)
                _uiState.update { it.copy(showFolderSpinner = true) }
            }
            try {
                val todos = todoRepository.getTodosForFolder(folder.id)
                _uiState.update {
                    if (it.currentFolder?.id != folder.id) it
                    else it.copy(sections = todos.toSections(), loadedFolderId = folder.id, isLoading = false, showFolderSpinner = false, error = null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, showFolderSpinner = false, error = describeError(TAG, e)) }
            } finally {
                spinner?.cancel()
            }
        }
    }

    private fun loadUrgentTodos() {
        val folder = _uiState.value.currentFolder ?: return
        viewModelScope.launch {
            try {
                val urgent = todoRepository.getUrgentTodos(folder.id)
                _uiState.update { if (it.currentFolder?.id != folder.id) it else it.copy(urgentTodos = urgent) }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = describeError(TAG, e)) }
            }
        }
    }
}
