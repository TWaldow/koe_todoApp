package com.twaldow.koe.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.notifications.NotificationScheduler

class FocusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FocusWidget()

    /** Beim ersten Fokus-Widget das Tageswechsel-Update einplanen. */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        FocusRollover.schedule(context)
    }

    /** Räumt das Design dieser Instanzen auf, wenn ein Widget entfernt wird. */
    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WidgetSettings.clearInstance(context, it) }
    }
}

/**
 * Lädt die Fokus-Widgets kurz nach `reset_hour` neu, damit "Morgen" zu "Heute" wird, ohne dass
 * die App geöffnet wird. Gleiches Muster wie [NotificationScheduler] (WorkManager, OneTimeWork,
 * plant sich neu, zwei Slots), ±15 min Ungenauigkeit ist ok.
 */
object FocusRollover {
    private const val KEY_SLOT = "slot"
    private const val MINUTE_AFTER_RESET = 5

    private fun workName(slot: Int) = "koe_focus_rollover_$slot"

    /** Setzt den Plan neu (App-Start, Widget hinzugefügt); idempotent. */
    fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(workName(0))
        work.cancelUniqueWork(workName(1))
        enqueue(context, 0)
    }

    internal fun enqueue(context: Context, slot: Int) {
        val delay = NotificationScheduler.delayUntilNext(WidgetSettings.resetHour(context), MINUTE_AFTER_RESET)
        val request = OneTimeWorkRequestBuilder<FocusRolloverWorker>()
            .setInitialDelay(delay)
            .setInputData(androidx.work.Data.Builder().putInt(KEY_SLOT, slot).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(slot), ExistingWorkPolicy.REPLACE, request)
    }

    internal fun slotOf(worker: FocusRolloverWorker) = worker.inputData.getInt(KEY_SLOT, 0)
}

class FocusRolloverWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Zuerst neu planen: auch ein Fehlschlag unten unterbricht die Kette nicht.
        FocusRollover.enqueue(applicationContext, 1 - FocusRollover.slotOf(this))
        runCatching { FocusWidget().reloadAll(applicationContext) }
        runCatching { HeatmapWidget().reloadAll(applicationContext) }
        runCatching { HeatmapMiniWidget().reloadAll(applicationContext) }
        return Result.success()
    }
}
