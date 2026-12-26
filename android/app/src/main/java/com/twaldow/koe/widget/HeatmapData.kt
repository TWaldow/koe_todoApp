package com.twaldow.koe.widget

import android.content.Context
import com.twaldow.koe.data.repository.SettingsRepository
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.LocalDateTime

/** Ergebnis des Ladens für das Heatmap-Widget (spec-v1.md §4 "Widgets"). */
sealed interface HeatmapData {
    /** [counts] sind Erledigungen je logischem Tag (nur Tage > 0), [today] der heutige logische Tag. */
    data class Loaded(
        val counts: Map<LocalDate, Int>,
        val today: LocalDate,
        /** Zeitpunkt des Cache-Stands; nur gesetzt, wenn das Laden fehlschlug und der Cache gezeigt wird. */
        val staleSince: Long? = null,
    ) : HeatmapData

    /** Ruhiger Einzeiler aus [describeError] - nie Host/URL. */
    data class Failed(val message: String) : HeatmapData
}

/**
 * Lädt `GET /stats/completions?days=<days>` und `reset_hour` (für den heutigen logischen Tag;
 * schlägt das fehl, zählt der zuletzt bekannte Wert, wie im Fokus-Widget). Bei einem Fehler: der
 * Cache-Stand (je [variant] getrennt, da die Widgets verschieden viele Tage laden), sonst ein
 * ruhiger Einzeiler.
 */
suspend fun loadHeatmapData(context: Context, days: Int, variant: String = "heatmap"): HeatmapData {
    val tag = WidgetCache.tag()
    return try {
        val resetHour = runCatching { SettingsRepository().getSettings().resetHour }
            .onSuccess { WidgetSettings.setResetHour(context, it) }
            .getOrDefault(WidgetSettings.resetHour(context))
        val today = LocalDateTime.now().minusHours(resetHour.toLong()).toLocalDate()
        val counts = TodoRepository().getCompletionCounts(days)
        HeatmapData.Loaded(counts, today).also { WidgetCache.putHeatmap(context, tag, variant, it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val message = describeError("HeatmapWidget", e)
        WidgetRetry.onFailure(context, e)
        WidgetCache.heatmap(context, variant) ?: HeatmapData.Failed(message)
    }
}
