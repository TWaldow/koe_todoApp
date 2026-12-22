package com.twaldow.koe.notifications

import android.content.Context
import android.util.Log
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.data.settings.NotificationSettings
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.data.settings.NotificationType
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.widget.resolveFolder
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

private const val TAG = "Notifications"

/**
 * Holt die Daten und sendet die Benachrichtigung eines Typs. Fällt still aus (nur Log.e), wenn
 * der Server nicht erreichbar ist; sendet nichts, wenn es nichts zu sagen gibt.
 */
internal object NotificationRunner {
    /** @return `true`, wenn eine Benachrichtigung gesendet wurde. */
    suspend fun run(context: Context, type: NotificationType): Boolean = try {
        NotificationBuilder.ensureChannels(context)
        // Ohne Profil-Code gibt es nichts zu sagen (und kein Request ginge raus).
        if (ProfileStore.token() == null) false else when (type) {
            NotificationType.URGENT_MORNING, NotificationType.URGENT_NOON -> urgent(context, type)
            NotificationType.PLAN -> plan(context)
            NotificationType.TOMORROW -> tomorrow(context)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Benachrichtigung $type fehlgeschlagen", e)
        false
    }

    private suspend fun urgent(context: Context, type: NotificationType): Boolean {
        val todos = TodoRepository().getUrgentTodos(withinDays = 14).filter { !it.isDone && it.dueDate != null }
        if (todos.isEmpty()) return false
        val sorted = todos.sortedWith(compareBy<Todo>({ it.dueDate }, { !it.important }))
        // Gleichstand (gleiche Deadline und Wichtigkeit): nicht dasselbe wie beim letzten Mal.
        val top = sorted.first()
        val ties = sorted.takeWhile { it.dueDate == top.dueDate && it.important == top.important }
        val last = NotificationSettings.lastUrgentTodoId(context)
        val chosen = ties.firstOrNull { it.id != last } ?: ties.first()
        NotificationSettings.setLastUrgentTodoId(context, chosen.id)

        val pool = if (type == NotificationType.URGENT_MORNING) NotificationPhrases.URGENT_MORNING else NotificationPhrases.URGENT_NOON
        val phrase = NotificationPhrases.pick(context, type.key, pool).format("„${chosen.text}“")
        val more = todos.size - 1
        val body = buildString {
            append(phrase)
            deadlinePhrase(chosen.daysUntilDue)?.let { append(' ').append(it) }
            if (more > 0) append(" +$more weitere")
        }
        NotificationBuilder.postUrgent(context, type, body, chosen.id, chosen.folderId)
        return true
    }

    private fun deadlinePhrase(days: Int?): String? = when {
        days == null -> null
        days < -1 -> "Seit ${-days} Tagen überfällig."
        days == -1 -> "Seit 1 Tag überfällig."
        days == 0 -> "Heute fällig."
        days == 1 -> "Noch 1 Tag."
        else -> "Noch $days Tage."
    }

    private suspend fun planFolderId(context: Context): Int? {
        val folders = FolderRepository().getFolders()
        return resolveFolder(folders.sortedBy { it.position }, NotificationSettings.planFolderId(context))?.id
    }

    private fun plan(context: Context): Boolean {
        NotificationBuilder.postPlan(context, NotificationPhrases.pick(context, "plan", NotificationPhrases.PLAN))
        return true
    }

    private suspend fun tomorrow(context: Context): Boolean {
        val repo = TodoRepository()
        // Zuerst Dringende mit Deadline <= morgen (inkl. überfällig), dann der Rest des Ordners.
        val urgent = repo.getUrgentTodos(withinDays = 1)
            .filter { !it.isDone }
            .sortedWith(compareBy<Todo>({ it.dueDate ?: LocalDate.MAX }, { !it.important }))
        // Dahinter die für morgen Geplanten; nur wenn nichts geplant ist, wie bisher die offenen
        // Todos des Planungsordners.
        val planned = repo.getPlannedTodos(PlanDay.TOMORROW).filter { !it.isDone }
        val rest = if (planned.isNotEmpty()) {
            planned
        } else {
            val folderId = planFolderId(context)
            if (folderId != null) repo.getTodosForFolder(folderId).filter { !it.isDone } else emptyList()
        }
        val items = (urgent + rest).distinctBy { it.id }
        if (items.isEmpty()) return false
        NotificationBuilder.postTomorrow(
            context,
            NotificationPhrases.pick(context, "tomorrow", NotificationPhrases.TOMORROW_TITLE),
            items.map { it.text },
        )
        return true
    }
}
