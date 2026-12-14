package com.twaldow.koe.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.twaldow.koe.data.settings.NotificationSettings
import com.twaldow.koe.data.settings.NotificationType

/** Läuft zur geplanten Uhrzeit (±15 min), plant sofort den nächsten Lauf und sendet dann. */
class NotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val type = NotificationType.entries.firstOrNull { it.key == inputData.getString(NotificationScheduler.KEY_TYPE) }
            ?: return Result.success()
        val slot = inputData.getInt(NotificationScheduler.KEY_SLOT, 0)
        // Zuerst neu planen: Auch ein Fehlschlag unten unterbricht die Kette nicht.
        if (NotificationSettings.isEnabled(applicationContext, type)) {
            NotificationScheduler.scheduleNext(applicationContext, type, slot)
            NotificationRunner.run(applicationContext, type)
        }
        return Result.success()
    }
}
