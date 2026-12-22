package com.twaldow.koe.data.repository

import com.twaldow.koe.data.remote.KoeApi
import com.twaldow.koe.data.remote.NetworkModule
import com.twaldow.koe.data.remote.dto.PlanRequest
import com.twaldow.koe.data.remote.dto.TodoCreateRequest
import com.twaldow.koe.data.remote.dto.TodoUpdateRequest
import com.twaldow.koe.domain.mapper.toDomain
import com.twaldow.koe.domain.model.DueType
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.Recurrence
import com.twaldow.koe.domain.model.Todo
import java.time.LocalDate

class TodoRepository(private val api: KoeApi = NetworkModule.api) {

    /** Erledigungen je logischem Tag der letzten [days] Tage (`GET /stats/completions`), nur Tage > 0. */
    suspend fun getCompletionCounts(days: Int): Map<LocalDate, Int> =
        api.getCompletionCounts(days).associate { LocalDate.parse(it.day) to it.count }

    suspend fun getTodosForFolder(folderId: Int): List<Todo> =
        api.getTodosForFolder(folderId).map { it.toDomain() }

    suspend fun getUrgentTodos(folderId: Int? = null, withinDays: Int? = null): List<Todo> =
        api.getUrgentTodos(folderId, withinDays).map { it.toDomain() }

    suspend fun createTodo(
        text: String,
        folderId: Int?,
        important: Boolean,
        recurrence: Recurrence,
        dueType: DueType?,
        dueDate: LocalDate?,
    ): Todo = api.createTodo(
        TodoCreateRequest(
            text = text,
            folderId = folderId,
            important = important,
            recurrence = recurrence,
            dueType = dueType,
            dueDate = dueDate?.toString(),
        )
    ).toDomain()

    suspend fun updateTodo(
        id: Int,
        text: String,
        folderId: Int,
        important: Boolean,
        recurrence: Recurrence,
        dueType: DueType?,
        dueDate: LocalDate?,
    ): Todo = api.updateTodo(
        id,
        TodoUpdateRequest(
            text = text,
            folderId = folderId,
            important = important,
            recurrence = recurrence,
            dueType = dueType,
            dueDate = dueDate?.toString(),
        )
    ).toDomain()

    suspend fun getRoutineTodos(): List<Todo> = api.getRoutineTodos().map { it.toDomain() }

    /** Fokus-Ansicht: für [day] eingeplante Todos (offene zuerst, bei heute dahinter die erledigten). */
    suspend fun getPlannedTodos(day: PlanDay): List<Todo> = api.getPlannedTodos(day.key).map { it.toDomain() }

    suspend fun getSuggestions(): List<Todo> = api.getSuggestions().map { it.toDomain() }

    /** Alle offenen einmaligen Todos aller Ordner (nach Ordner-Position, dann Standardsortierung). */
    suspend fun getOpenTodos(): List<Todo> = api.getOpenTodos().map { it.toDomain() }

    /** [day] = null trägt das Todo wieder aus. */
    suspend fun planTodo(id: Int, day: PlanDay?): Todo = api.planTodo(id, PlanRequest(day)).toDomain()

    suspend fun deleteTodo(id: Int) = api.deleteTodo(id)

    suspend fun completeTodo(id: Int): Todo = api.completeTodo(id).toDomain()

    suspend fun uncompleteTodo(id: Int): Todo = api.uncompleteTodo(id).toDomain()
}
