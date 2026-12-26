package com.twaldow.koe.domain.model

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/** @Immutable, weil der Compose-Compiler java.time.LocalDate nicht selbst als stabil erkennt -
 * ohne die Annotation würde jede Todo-Instanz die Liste neu rendern/animieren lassen, auch bei
 * gleichen Daten (spec-v1.md "Polish", Punkt 4: keine Recomposition ohne echte Änderung). */
@Immutable
data class Todo(
    val id: Int,
    val text: String,
    val folderId: Int,
    val important: Boolean,
    val recurrence: Recurrence,
    val dueType: DueType?,
    val dueDate: LocalDate?,
    val isDone: Boolean,
    val daysUntilDue: Int?,
    /** Fokus-Ansicht: heute/morgen eingeplant (vom Backend aus `planned_for` berechnet). */
    val plannedDay: PlanDay? = null,
    /** Gestern (oder früher) geplant, nicht geschafft, noch offen (Kennzeichen in den Vorschlägen). */
    val carriedOver: Boolean = false,
    /** Automatisch übernommen (Profil-Schalter): Tage seit dem ursprünglichen Plantag, sonst null. */
    val carriedDays: Int? = null,
)

/** Dezenter Hinweis für automatisch übernommene Todos: „von gestern“ bzw. „seit N Tagen“. */
fun Todo.carriedHint(): String? = when {
    carriedDays == null || carriedDays < 1 -> null
    carriedDays == 1 -> "von gestern"
    else -> "seit $carriedDays Tagen"
}
