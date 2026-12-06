package com.twaldow.koe.util

import com.twaldow.koe.domain.model.DueType
import com.twaldow.koe.domain.model.Recurrence
import com.twaldow.koe.domain.model.Todo
import java.time.LocalDate

/** Abschnitte des Hauptscreens fuer einen Ordner (spec-v1.md Abschnitt 4), ohne Dringend -
 * das kommt aus einem eigenen, nach Ordner gefilterten Endpoint (/todos/urgent?folder_id=). */
data class TodoSections(
    val daily: List<Todo>,
    val weekly: List<Todo>,
    val monthly: List<Todo>,
    val oneTime: List<Todo>,
)

fun List<Todo>.toSections(): TodoSections = TodoSections(
    daily = filter { it.recurrence == Recurrence.DAILY },
    weekly = filter { it.recurrence == Recurrence.WEEKLY },
    monthly = filter { it.recurrence == Recurrence.MONTHLY },
    oneTime = filter { it.recurrence == Recurrence.NONE },
)

/** Ob ein offenes Todo im Dringend-Bereich laeuft (spec-v1.md Abschnitt 2: einmalig, Deadline,
 * wichtig, <= 2 Tage bis faellig) - fuer das Optimistic Update beim Abhaken/Rueckgaengig, das
 * ein Todo zwischen Dringend und seinem normalen Abschnitt verschieben kann. */
fun isUrgentCandidate(todo: Todo): Boolean =
    todo.recurrence == Recurrence.NONE &&
        todo.dueType == DueType.DEADLINE &&
        todo.important &&
        (todo.daysUntilDue ?: Int.MAX_VALUE) <= 2

/** Entspricht der Backend-Sortierung in `GET /todos` (wichtig vor nicht wichtig, Deadline
 * aufsteigend mit Nulls zuletzt, erledigte ans Ende) fuer das lokale Neueinsortieren nach
 * einem Optimistic Update. `id` steht ersatzweise fuer `created_at`, das die App nicht haelt;
 * beim naechsten echten Laden stimmt die Reihenfolge ohnehin wieder exakt. */
val todoDisplayOrder: Comparator<Todo> = compareBy(
    { it.isDone },
    { !it.important },
    { it.dueDate ?: LocalDate.MAX },
    { it.id },
)
