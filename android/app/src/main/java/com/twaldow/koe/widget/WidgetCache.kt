package com.twaldow.koe.widget

import android.content.Context
import com.twaldow.koe.data.remote.NotSignedInException
import com.twaldow.koe.data.repository.FolderRepository
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.domain.model.DueType
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.domain.model.Recurrence
import com.twaldow.koe.domain.model.Todo
import com.twaldow.koe.util.TodoSections
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.LocalDate
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import retrofit2.HttpException
import java.util.concurrent.TimeUnit

// Letzter erfolgreicher Stand der Daten-Widgets (Fokus, Liste, Dringend, Heatmap) und das automatische
// Nachladen, wenn das Backend nicht erreichbar war (siehe ARCHITECTURE.md, "Widgets").

/**
 * Lokaler Cache der zuletzt erfolgreich geladenen Widget-Daten, je Datenschlüssel samt Zeitstempel.
 * Er gehört zum aktuellen Profil: Jeder Eintrag trägt eine Kennung des Tokens, ein Eintrag eines
 * anderen Profils wird nie gelesen; [clear] räumt bei Login, „Profil wechseln“ und 401 alles ab.
 * Eigene, schmale Serialisierungs-Klassen halten das Domänenmodell frei von Annotationen.
 */
internal object WidgetCache {
    private const val PREFS_NAME = "widget_cache"
    private val json = Json { ignoreUnknownKeys = true }

    /** Kennung des aktuellen Profils (aus dem Token); gleicher Wert über die ganze Ladung halten. */
    fun tag(): Int = ProfileStore.token()?.hashCode() ?: 0

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    @Serializable
    private class Envelope(val savedAt: Long, val profile: Int, val data: String)

    private fun <T> write(context: Context, key: String, tag: Int, serializer: KSerializer<T>, value: T) {
        // Das Profil hat inzwischen gewechselt: das Ergebnis gehört nicht mehr in den Cache.
        if (tag != tag()) return
        runCatching {
            val envelope = Envelope(System.currentTimeMillis(), tag, json.encodeToString(serializer, value))
            prefs(context).edit().putString(key, json.encodeToString(Envelope.serializer(), envelope)).apply()
        }
    }

    private fun <T> read(context: Context, key: String, serializer: KSerializer<T>): Pair<T, Long>? = runCatching {
        val raw = prefs(context).getString(key, null) ?: return null
        val envelope = json.decodeFromString(Envelope.serializer(), raw)
        if (envelope.profile != tag()) return null
        json.decodeFromString(serializer, envelope.data) to envelope.savedAt
    }.getOrNull()

    // --- Fokus ---------------------------------------------------------------------------

    @Serializable
    private class FocusDto(
        val open: List<TodoDto>,
        val folders: List<FolderDto>,
        val date: String,
        val doneToday: Int,
        val totalToday: Int,
    )

    private fun focusKey(page: PlanDay) = "focus_${page.key}"

    fun putFocus(context: Context, tag: Int, data: FocusData.Loaded) = write(
        context, focusKey(data.page), tag, FocusDto.serializer(),
        FocusDto(
            open = data.open.map(TodoDto::of),
            folders = data.folders.values.map(FolderDto::of),
            date = data.date.toString(),
            doneToday = data.doneToday,
            totalToday = data.totalToday,
        ),
    )

    fun focus(context: Context, page: PlanDay): FocusData.Loaded? =
        read(context, focusKey(page), FocusDto.serializer())?.let { (dto, savedAt) ->
            runCatching {
                FocusData.Loaded(
                    page = page,
                    open = dto.open.map { it.toModel() },
                    folders = dto.folders.map { it.toModel() }.associateBy { it.id },
                    date = LocalDate.parse(dto.date),
                    doneToday = dto.doneToday,
                    totalToday = dto.totalToday,
                    staleSince = savedAt,
                )
            }.getOrNull()
        }

    // --- Liste ---------------------------------------------------------------------------

    @Serializable
    private class ListDto(
        val folders: List<FolderDto>,
        val folderId: Int,
        val daily: List<TodoDto>,
        val weekly: List<TodoDto>,
        val monthly: List<TodoDto>,
        val oneTime: List<TodoDto>,
    )

    private fun listKey(preferredFolderId: Int?) = "list_${preferredFolderId ?: "default"}"

    fun putList(context: Context, tag: Int, preferredFolderId: Int?, data: ListData.Loaded) = write(
        context, listKey(preferredFolderId), tag, ListDto.serializer(),
        ListDto(
            folders = data.folders.map(FolderDto::of),
            folderId = data.folder.id,
            daily = data.open.daily.map(TodoDto::of),
            weekly = data.open.weekly.map(TodoDto::of),
            monthly = data.open.monthly.map(TodoDto::of),
            oneTime = data.open.oneTime.map(TodoDto::of),
        ),
    )

    fun list(context: Context, preferredFolderId: Int?): ListData.Loaded? =
        read(context, listKey(preferredFolderId), ListDto.serializer())?.let { (dto, savedAt) ->
            runCatching {
                val folders = dto.folders.map { it.toModel() }
                ListData.Loaded(
                    folders = folders,
                    folder = folders.first { it.id == dto.folderId },
                    open = TodoSections(
                        daily = dto.daily.map { it.toModel() },
                        weekly = dto.weekly.map { it.toModel() },
                        monthly = dto.monthly.map { it.toModel() },
                        oneTime = dto.oneTime.map { it.toModel() },
                    ),
                    staleSince = savedAt,
                )
            }.getOrNull()
        }

    // --- Dringend ------------------------------------------------------------------------

    @Serializable
    private class UrgentItemDto(val todo: TodoDto, val folder: FolderDto)

    @Serializable
    private class UrgentDto(val folder: FolderDto?, val items: List<UrgentItemDto>)

    private fun urgentKey(folderId: Int?) = "urgent_${folderId ?: "all"}"

    fun putUrgent(context: Context, tag: Int, folderId: Int?, data: UrgentData.Loaded) = write(
        context, urgentKey(folderId), tag, UrgentDto.serializer(),
        UrgentDto(
            folder = data.folder?.let(FolderDto::of),
            items = data.items.map { UrgentItemDto(TodoDto.of(it.todo), FolderDto.of(it.folder)) },
        ),
    )

    fun urgent(context: Context, folderId: Int?): UrgentData.Loaded? =
        read(context, urgentKey(folderId), UrgentDto.serializer())?.let { (dto, savedAt) ->
            runCatching {
                UrgentData.Loaded(
                    folder = dto.folder?.toModel(),
                    items = dto.items.map { UrgentItem(it.todo.toModel(), it.folder.toModel()) },
                    staleSince = savedAt,
                )
            }.getOrNull()
        }

    // --- Heatmap -------------------------------------------------------------------------

    @Serializable
    private class HeatmapDto(val counts: Map<String, Int>, val today: String)

    fun putHeatmap(context: Context, tag: Int, variant: String, data: HeatmapData.Loaded) = write(
        context, variant, tag, HeatmapDto.serializer(),
        HeatmapDto(data.counts.mapKeys { it.key.toString() }, data.today.toString()),
    )

    fun heatmap(context: Context, variant: String): HeatmapData.Loaded? =
        read(context, variant, HeatmapDto.serializer())?.let { (dto, savedAt) ->
            runCatching {
                HeatmapData.Loaded(
                    counts = dto.counts.mapKeys { LocalDate.parse(it.key) },
                    today = LocalDate.parse(dto.today),
                    staleSince = savedAt,
                )
            }.getOrNull()
        }

    // --- Modelle -------------------------------------------------------------------------

    @Serializable
    private class FolderDto(
        val id: Int,
        val name: String,
        val colorSlot: Int,
        val colorShade: Int,
        val isSystem: Boolean,
        val position: Int,
    ) {
        fun toModel() = Folder(id, name, colorSlot, colorShade, isSystem, position)

        companion object {
            fun of(f: Folder) = FolderDto(f.id, f.name, f.colorSlot, f.colorShade, f.isSystem, f.position)
        }
    }

    @Serializable
    private class TodoDto(
        val id: Int,
        val text: String,
        val folderId: Int,
        val important: Boolean,
        val recurrence: Recurrence,
        val dueType: DueType?,
        val dueDate: String?,
        val isDone: Boolean,
        val daysUntilDue: Int?,
        val plannedDay: PlanDay?,
        val carriedOver: Boolean,
        val carriedDays: Int? = null,
    ) {
        fun toModel() = Todo(
            id, text, folderId, important, recurrence, dueType, dueDate?.let(LocalDate::parse),
            isDone, daysUntilDue, plannedDay, carriedOver, carriedDays,
        )

        companion object {
            fun of(t: Todo) = TodoDto(
                t.id, t.text, t.folderId, t.important, t.recurrence, t.dueType, t.dueDate?.toString(),
                t.isDone, t.daysUntilDue, t.plannedDay, t.carriedOver, t.carriedDays,
            )
        }
    }
}

/**
 * Automatisches Nachladen nach einem Ladefehler: eine eindeutige One-Time-Work (KEEP, es läuft
 * höchstens eine), die erst bei Netz startet und mit exponentiellem Backoff (ab 1 min) wiederholt.
 * Gleiches Muster wie [FocusRollover] und der NotificationScheduler.
 */
internal object WidgetRetry {
    private const val WORK_NAME = "koe_widget_retry"

    /** Aus den Lade-Funktionen bei jedem Fehler: plant das Nachladen, wenn es sich lohnt. */
    fun onFailure(context: Context, error: Throwable) {
        if (isRetryable(error)) enqueue(context)
    }

    /** Netzwerk- und Serverfehler lohnen ein Nachladen; fehlende Anmeldung/401/403 nicht. */
    fun isRetryable(error: Throwable): Boolean = when (error) {
        is NotSignedInException -> false
        is HttpException -> error.code() in 500..599
        is IOException -> true
        else -> false
    }

    private fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<WidgetRetryWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        runCatching {
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}

/**
 * Prüft mit einem kleinen Aufruf, ob das Backend antwortet. Nein (Netz-/Serverfehler) → `retry()`
 * (Backoff). Ja → [WidgetRefresh.all] lädt alle Widgets neu, die Work endet. Ohne Anmeldung endet
 * sie sofort (der Cache ist dann ohnehin gelöscht).
 */
class WidgetRetryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (ProfileStore.token() == null) return Result.success()
        try {
            FolderRepository().getFolders()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return if (WidgetRetry.isRetryable(e)) Result.retry() else Result.success()
        }
        WidgetRefresh.all(applicationContext)
        return Result.success()
    }
}
