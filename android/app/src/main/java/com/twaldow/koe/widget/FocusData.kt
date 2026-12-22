package com.twaldow.koe.widget

import android.content.Context
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.SettingsRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Ergebnis des Ladens für das Fokus-Widget (spec-v1.md §4 "Widgets"). */
sealed interface FocusData {
    /**
     * [open] sind die offenen, für [page] eingeplanten einmaligen Todos (keine Routinen, keine
     * Vorschläge). [doneToday]/[totalToday] zählen bei Heute die heute erledigten Geplanten mit
     * (angezeigt werden nur die offenen), bei Morgen sind beide 0. [date] ist der logische Tag.
     */
    data class Loaded(
        val page: PlanDay,
        val open: List<Todo>,
        val folders: Map<Int, Folder>,
        val date: LocalDate,
        val doneToday: Int,
        val totalToday: Int,
        /** Zeitpunkt des Cache-Stands; nur gesetzt, wenn das Laden fehlschlug und der Cache gezeigt wird. */
        val staleSince: Long? = null,
    ) : FocusData

    /** Ruhiger Einzeiler aus [describeError] - nie Host/URL. */
    data class Failed(val message: String) : FocusData
}

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEE, dd.MM.", Locale.GERMAN)

/** "Mi, 16.12." - der Punkt hinter dem Wochentag (ICU) fällt weg. */
fun formatFocusDate(date: LocalDate): String = DATE_FORMAT.format(date).replace(".,", ",")

/**
 * Lädt `GET /todos/planned?day=today|tomorrow` (nur eingeplante einmalige Todos), die Ordner
 * (für Farbe/Name) und `reset_hour` (für den logischen Tag in der Kopfzeile; schlägt das fehl,
 * zählt der zuletzt bekannte Wert). Die Zeitzone ist die des Geräts - die App gleicht sie mit dem
 * Server ab (spec-v1.md §1).
 */
suspend fun loadFocusData(context: Context, page: PlanDay): FocusData {
    val tag = WidgetCache.tag()
    return try {
    coroutineScope {
        val planned = async { TodoRepository().getPlannedTodos(page) }
        val folders = async { FolderRepository().getFolders() }
        val resetHour = async {
            runCatching { SettingsRepository().getSettings().resetHour }
                .onSuccess { WidgetSettings.setResetHour(context, it) }
                .getOrDefault(WidgetSettings.resetHour(context))
        }
        val all = planned.await()
        val today = LocalDateTime.now().minusHours(resetHour.await().toLong()).toLocalDate()
        FocusData.Loaded(
            page = page,
            open = all.filter { !it.isDone },
            folders = folders.await().associateBy { it.id },
            date = if (page == PlanDay.TODAY) today else today.plusDays(1),
            doneToday = if (page == PlanDay.TODAY) all.count { it.isDone } else 0,
            totalToday = if (page == PlanDay.TODAY) all.size else 0,
        )
    }.also { WidgetCache.putFocus(context, tag, it) }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    val message = describeError("FocusWidget", e)
    WidgetRetry.onFailure(context, e)
    WidgetCache.focus(context, page) ?: FocusData.Failed(message)
}
}
