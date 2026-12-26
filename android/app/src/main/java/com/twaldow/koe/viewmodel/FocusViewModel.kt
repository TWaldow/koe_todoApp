package com.twaldow.koe.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.SettingsRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.util.describeError
import com.twaldow.koe.util.todoDisplayOrder
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import com.twaldow.koe.util.TodoChanges
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

private const val TAG = "FocusViewModel"

/** Beim Auswählen des (LIMIT + 1). Todos für morgen fragt die App einmal pro Planungsabend nach. */
private const val TOMORROW_SOFT_LIMIT = 5

/** Der Planungsabend endet um die Standard-Reset-Stunde (nur für diese Rückfrage, nicht für Logik). */
private const val PLANNING_DAY_RESET_HOUR = 4L

/** Heatmap: 13 Wochen ab Montag der ersten Spalte reichen höchstens 91 Tage zurück. */
private const val HEATMAP_DAYS = 91

@Immutable
data class FocusUiState(
    /** Aktiver Modus der Fokus-Seite (Umschalter "Heute | Morgen"). */
    val mode: PlanDay = PlanDay.TODAY,
    /** Für heute geplant: offene zuerst, dahinter die heute erledigten. */
    val today: List<Todo> = emptyList(),
    /** Für morgen geplant (nur offene). */
    val tomorrow: List<Todo> = emptyList(),
    val suggestions: List<Todo> = emptyList(),
    /** Alle offenen einmaligen Todos aller Ordner; wird erst beim Öffnen von "Alle offenen" geladen. */
    val open: List<Todo> = emptyList(),
    val openLoaded: Boolean = false,
    val routines: List<Todo> = emptyList(),
    val isLoading: Boolean = true,
    /** Ruhiger Lade-Fehler (describeError), solange noch nichts geladen werden konnte. */
    val error: String? = null,
    /** Kurzlebige Fehlermeldung einer Aktion; wird nach Anzeige geleert. */
    val actionError: String? = null,
    /** Kurzer Hinweis (z. B. "von heute verschoben"); wird nach Anzeige geleert. */
    val notice: String? = null,
    /** Gesetzt, wenn für morgen schon [TOMORROW_SOFT_LIMIT] gewählt sind und ein weiteres folgt. */
    val limitPrompt: Todo? = null,
    /** Heatmap: Erledigungen je logischem Tag (nur Tage > 0); leer, solange nichts geladen ist. */
    val completions: Map<LocalDate, Int> = emptyMap(),
    /** Heutiger logischer Tag für die Heatmap; null = noch nicht geladen (Heatmap bleibt aus). */
    val heatmapToday: LocalDate? = null,
) {
    val openRoutineCount: Int get() = routines.count { !it.isDone }
}

/**
 * Fokus-Ansicht "Heute | Morgen" (spec-v1.md §4): Activity-scoped wie [MainViewModel]. Alle
 * Änderungen sind Optimistic Updates mit Rollback; geplant wird immer über `POST /todos/{id}/plan`,
 * das Backend rechnet "heute"/"morgen" in den logischen Tag um.
 */
class FocusViewModel(
    private val todoRepository: TodoRepository = TodoRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(FocusUiState())
    val state: StateFlow<FocusUiState> = _state.asStateFlow()

    /** Wie bei [MainViewModel.onTodosChanged]: Widgets nachziehen (gesetzt von MainActivity). */
    var onTodosChanged: (() -> Unit)? = null

    /** Deep-Link (Benachrichtigung): Fokus-Seite im gewünschten Modus öffnen; MainScreen leert ihn. */
    private val _focusRequest = MutableStateFlow<PlanDay?>(null)
    val focusRequest: StateFlow<PlanDay?> = _focusRequest.asStateFlow()

    fun requestFocus(day: PlanDay) {
        _state.update { it.copy(mode = day) }
        _focusRequest.value = day
    }

    fun consumeFocusRequest() {
        _focusRequest.value = null
    }

    /** Tag, für den die Rückfrage zum weichen Limit schon beantwortet wurde. */
    private var limitAnsweredFor: LocalDate? = null

    fun setMode(mode: PlanDay) {
        _state.update { it.copy(mode = mode) }
    }

    // ---------- Laden ----------

    private var lastLoadAt = 0L

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeExternalChanges() {
        // Todos außerhalb der App geändert: still neu laden, sobald die Seite einmal geladen war.
        viewModelScope.launch {
            TodoChanges.events.debounce(300).collect { if (lastLoadAt != 0L) refresh() }
        }
    }

    init {
        observeExternalChanges()
    }

    /** Beim Zurückkehren in den Vordergrund: still neu laden (höchstens alle 2 s, nicht vor dem ersten Laden). */
    fun refreshOnResume() {
        if (lastLoadAt == 0L || System.currentTimeMillis() - lastLoadAt < 2_000L) return
        refresh()
    }

    /** Lädt Heute, Morgen, Routinen und Vorschläge neu - still, die bisherige Anzeige bleibt stehen. */
    fun refresh() {
        lastLoadAt = System.currentTimeMillis()
        viewModelScope.launch {
            try {
                coroutineScope {
                    val today = async { todoRepository.getPlannedTodos(PlanDay.TODAY) }
                    val tomorrow = async { todoRepository.getPlannedTodos(PlanDay.TOMORROW) }
                    val routines = async { todoRepository.getRoutineTodos() }
                    val suggestions = async { todoRepository.getSuggestions() }
                    val open = if (_state.value.openLoaded) async { todoRepository.getOpenTodos() } else null
                    val openList = open?.await()
                    _state.update {
                        it.copy(
                            today = today.await(),
                            tomorrow = tomorrow.await(),
                            routines = routines.await(),
                            suggestions = suggestions.await(),
                            open = openList ?: it.open,
                            isLoading = false,
                            error = null,
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(isLoading = false, error = describeError(TAG, e)) }
            }
        }
        loadCompletions()
    }

    /**
     * Heatmap-Daten still nachladen; ein Fehler lässt den bisherigen Stand stehen (die Heatmap ist
     * nur Zugabe). Der heutige logische Tag kommt aus `reset_hour` des Servers (wie im Fokus-Widget).
     */
    private fun loadCompletions() {
        viewModelScope.launch {
            try {
                val resetHour = runCatching { SettingsRepository().getSettings().resetHour }.getOrDefault(PLANNING_DAY_RESET_HOUR.toInt())
                val today = LocalDateTime.now().minusHours(resetHour.toLong()).toLocalDate()
                val counts = todoRepository.getCompletionCounts(HEATMAP_DAYS)
                _state.update { it.copy(completions = counts, heatmapToday = today) }
            } catch (e: Exception) {
                describeError(TAG, e)
            }
        }
    }

    /** "Alle offenen": beim Öffnen des Sheets bzw. Aufklappen laden. */
    fun loadOpen() {
        viewModelScope.launch {
            try {
                val open = todoRepository.getOpenTodos()
                _state.update { it.copy(open = open, openLoaded = true) }
            } catch (e: Exception) {
                _state.update { it.copy(actionError = describeError(TAG, e)) }
            }
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    // ---------- Abhaken (Heute, Routinen) ----------

    fun toggleDone(todo: Todo) {
        val target = !todo.isDone
        _state.update { bumpToday(setDone(it, todo.id, target), if (target) 1 else -1) }
        viewModelScope.launch {
            try {
                val fresh = if (target) todoRepository.completeTodo(todo.id) else todoRepository.uncompleteTodo(todo.id)
                onTodosChanged?.invoke()
                _state.update { replaceStored(it, fresh) }
                loadCompletions() // der Server hat das letzte Wort (z. B. Rücknahme einer Erledigung von gestern)
            } catch (e: Exception) {
                _state.update { bumpToday(setDone(it, todo.id, todo.isDone), if (target) -1 else 1).copy(actionError = describeError(TAG, e)) }
                refresh() // "Für morgen geplant" wieder herstellen
            }
        }
    }

    /** Optimistisch: die Heatmap-Zelle von heute sofort um [delta] ändern (nie unter 0). */
    private fun bumpToday(s: FocusUiState, delta: Int): FocusUiState {
        val today = s.heatmapToday ?: return s
        val next = ((s.completions[today] ?: 0) + delta).coerceAtLeast(0)
        return s.copy(completions = if (next == 0) s.completions - today else s.completions + (today to next))
    }

    private fun setDone(s: FocusUiState, id: Int, done: Boolean): FocusUiState {
        fun List<Todo>.mark() = map { if (it.id == id) it.copy(isDone = done) else it }.sortedWith(todoDisplayOrder)
        return s.copy(
            today = s.today.mark(),
            // Erledigtes verlässt "Für morgen geplant" (dort stehen nur offene).
            tomorrow = if (done) s.tomorrow.filterNot { it.id == id } else s.tomorrow,
            routines = s.routines.mark(),
            // Erledigtes ist weder Vorschlag noch "offen"; beim Zurücknehmen lädt der nächste Refresh es wieder.
            suggestions = if (done) s.suggestions.filterNot { it.id == id } else s.suggestions,
            open = if (done) s.open.filterNot { it.id == id } else s.open,
        )
    }

    private fun replaceStored(s: FocusUiState, fresh: Todo): FocusUiState {
        fun List<Todo>.swap() = map { if (it.id == fresh.id) fresh else it }.sortedWith(todoDisplayOrder)
        return s.copy(today = s.today.swap(), routines = s.routines.swap())
    }

    // ---------- Einplanen ----------

    /** Heute: Todo ein- bzw. (bei erneutem Antippen im Sheet) wieder austragen. */
    fun toggleToday(todo: Todo) = plan(todo, if (todo.plannedDay == PlanDay.TODAY) null else PlanDay.TODAY)

    /** Morgen (Planungsmodus): wählt aus oder ab; beim weichen Limit erst Rückfrage. */
    fun toggleTomorrow(todo: Todo) {
        if (todo.plannedDay == PlanDay.TOMORROW) {
            plan(todo, null)
            return
        }
        if (_state.value.tomorrow.size >= TOMORROW_SOFT_LIMIT && limitAnsweredFor != planningDay()) {
            _state.update { it.copy(limitPrompt = todo) }
            return
        }
        chooseTomorrow(todo)
    }

    fun confirmLimit() {
        val todo = _state.value.limitPrompt ?: return
        limitAnsweredFor = planningDay()
        _state.update { it.copy(limitPrompt = null) }
        chooseTomorrow(todo)
    }

    fun dismissLimit() {
        _state.update { it.copy(limitPrompt = null) }
    }

    private fun chooseTomorrow(todo: Todo) {
        if (todo.plannedDay == PlanDay.TODAY) _state.update { it.copy(notice = "von heute verschoben") }
        plan(todo, PlanDay.TOMORROW)
    }

    private fun planningDay(): LocalDate = LocalDateTime.now().minusHours(PLANNING_DAY_RESET_HOUR).toLocalDate()

    /** Optimistic Update: erst lokal umhängen, dann `POST /todos/{id}/plan`; bei Fehler zurück. */
    fun plan(todo: Todo, day: PlanDay?) {
        _state.update { applyPlan(it, todo, day) }
        viewModelScope.launch {
            try {
                val fresh = todoRepository.planTodo(todo.id, day)
                onTodosChanged?.invoke()
                _state.update { applyPlan(it, fresh, fresh.plannedDay) }
            } catch (e: Exception) {
                _state.update { applyPlan(it, todo, todo.plannedDay).copy(actionError = describeError(TAG, e)) }
            }
        }
    }

    /** Hängt [todo] in alle Listen um, wie es zu [day] gehört (ein Todo ist nur an einem Tag geplant). */
    private fun applyPlan(s: FocusUiState, todo: Todo, day: PlanDay?): FocusUiState {
        val updated = todo.copy(plannedDay = day)
        fun List<Todo>.swap() = map { if (it.id == todo.id) updated else it }
        return s.copy(
            today = (s.today.filterNot { it.id == todo.id } + if (day == PlanDay.TODAY) listOf(updated) else emptyList())
                .sortedWith(todoDisplayOrder),
            tomorrow = (s.tomorrow.filterNot { it.id == todo.id } + if (day == PlanDay.TOMORROW && !todo.isDone) listOf(updated) else emptyList())
                .sortedWith(todoDisplayOrder),
            // Für heute Geplante gehören zu Heute und fehlen in Vorschlägen/"Alle offenen" (wie im Backend).
            suggestions = if (day == PlanDay.TODAY) s.suggestions.filterNot { it.id == todo.id } else s.suggestions.swap(),
            open = when {
                day == PlanDay.TODAY -> s.open.filterNot { it.id == todo.id }
                s.openLoaded && !todo.isDone && s.open.none { it.id == todo.id } -> s.open + updated
                else -> s.open.swap()
            },
        )
    }
}
