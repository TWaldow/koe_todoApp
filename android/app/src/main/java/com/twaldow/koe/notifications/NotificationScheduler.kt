package com.twaldow.koe.notifications

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.twaldow.koe.data.settings.NotificationSettings
import com.twaldow.koe.data.settings.NotificationType
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Plant die Benachrichtigungen mit WorkManager: je Typ ein OneTimeWork mit berechneter
 * Verzögerung bis zur nächsten lokalen Uhrzeit, der sich nach jedem Lauf neu plant. WorkManager
 * übersteht Neustart und App-Update und braucht keine Exact-Alarm-Berechtigung; die inexakte
 * Zustellung (±15 min) ist hier gewollt. Zwei Slots je Typ, weil ein Worker sich unter seinem
 * eigenen eindeutigen Namen nicht selbst ersetzen kann.
 */
object NotificationScheduler {
    internal const val KEY_TYPE = "type"
    internal const val KEY_SLOT = "slot"

    private fun workName(type: NotificationType, slot: Int) = "koe_notification_${type.key}_$slot"

    /** Setzt alle Pläne nach den aktuellen Einstellungen neu (App-Start, Änderung in den Einstellungen). */
    fun scheduleAll(context: Context) {
        val work = WorkManager.getInstance(context)
        NotificationType.entries.forEach { type ->
            work.cancelUniqueWork(workName(type, 0))
            work.cancelUniqueWork(workName(type, 1))
            if (NotificationSettings.isEnabled(context, type)) enqueue(context, type, 0)
        }
    }

    internal fun scheduleNext(context: Context, type: NotificationType, currentSlot: Int) =
        enqueue(context, type, 1 - currentSlot)

    private fun enqueue(context: Context, type: NotificationType, slot: Int) {
        val delay = delayUntilNext(NotificationSettings.hour(context, type), NotificationSettings.minute(context, type))
        val request = OneTimeWorkRequestBuilder<NotificationWorker>()
            .setInitialDelay(delay)
            .setInputData(Data.Builder().putString(KEY_TYPE, type.key).putInt(KEY_SLOT, slot).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(type, slot), ExistingWorkPolicy.REPLACE, request)
    }

    /** Dauer bis zur nächsten lokalen Uhrzeit (mind. eine Minute in der Zukunft). */
    internal fun delayUntilNext(hour: Int, minute: Int, now: LocalDateTime = LocalDateTime.now()): Duration {
        var target = now.toLocalDate().atTime(LocalTime.of(hour, minute))
        if (!target.isAfter(now.plusMinutes(1))) target = target.plusDays(1)
        return Duration.between(now, target)
    }
}
