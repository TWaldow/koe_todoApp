package com.twaldow.koe.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.twaldow.koe.MainActivity
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.NotificationType
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.ui.voice.RecordActivity

/** Kanäle, Benachrichtigungs-IDs und das Bauen/Senden der vier Benachrichtigungen. */
internal object NotificationBuilder {
    const val CHANNEL_URGENT = "urgent"
    const val CHANNEL_PLAN = "plan"
    const val CHANNEL_SUMMARY = "summary"
    const val CHANNEL_RECORD = "record"

    /** Ergebnis-/Fehler-Benachrichtigung der Aufnahme (feste IDs, jede ersetzt die vorige). */
    const val ID_RECORD_RESULT = 1100
    const val ID_RECORD_UNSENT = 1101
    private const val RESULT_TIMEOUT_MS = 60_000L

    fun notificationId(type: NotificationType) = 1000 + type.ordinal

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_URGENT, "Dringend", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Erinnerung an das dringendste Todo (morgens und mittags)" },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PLAN, "Planen", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Abendliche Frage, ob der nächste Tag geplant ist" },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARY, "Zusammenfassung", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Was morgen ansteht" },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RECORD, "Aufnahme", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "Ergebnis einer Aufnahme vom Sperrbildschirm" },
        )
    }

    fun canPost(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Öffnet die App, wenn möglich im Ordner bzw. auf der Fokus-Seite im Modus [focus]; die
     * data-Uri macht jeden PendingIntent eindeutig. */
    private fun openApp(context: Context, folderId: Int?, requestCode: Int, focus: PlanDay? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        if (focus != null) {
            intent.putExtra(MainActivity.EXTRA_FOCUS, focus.key)
            intent.data = Uri.parse("koe://focus/${focus.key}")
        } else if (folderId != null) {
            intent.putExtra(MainActivity.EXTRA_FOLDER_ID, folderId)
            intent.data = Uri.parse("koe://folder/$folderId")
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun base(context: Context, channel: String, id: Int, contentIntent: PendingIntent) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_koe)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)

    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        if (!canPost(context)) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** "Dringend morgens/mittags": ein Todo, Button "Erledigt". */
    fun postUrgent(context: Context, type: NotificationType, body: String, todoId: Int, folderId: Int) {
        val id = notificationId(type)
        val done = Intent(context, NotificationActionReceiver::class.java)
            .setAction(NotificationActionReceiver.ACTION_COMPLETE)
            .putExtra(NotificationActionReceiver.EXTRA_TODO_ID, todoId)
            .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, id)
        done.data = Uri.parse("koe://notification/$id/$todoId")
        val donePending = PendingIntent.getBroadcast(context, id, done, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = base(context, CHANNEL_URGENT, id, openApp(context, folderId, id))
            .setContentTitle("Dringend")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .addAction(0, "Erledigt", donePending)
            .build()
        post(context, id, n)
    }

    /** "Planen": Frage; Tippen öffnet die Fokus-Seite im Modus Morgen, "Aufnehmen" die Aufnahme, die
     * angelegte Todos direkt für morgen einplant. */
    fun postPlan(context: Context, question: String) {
        val id = notificationId(NotificationType.PLAN)
        val record = Intent(context, RecordActivity::class.java).putExtra(RecordActivity.EXTRA_PLAN, PlanDay.TOMORROW.key)
        record.data = Uri.parse("koe://record/tomorrow")
        val recordPending = PendingIntent.getActivity(context, id, record, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = base(context, CHANNEL_PLAN, id, openApp(context, null, id, PlanDay.TOMORROW))
            .setContentTitle("Planen")
            .setContentText(question)
            .setStyle(NotificationCompat.BigTextStyle().bigText(question))
            .addAction(0, "Aufnehmen", recordPending)
            .build()
        post(context, id, n)
    }

    /** "Morgen steht an": höchstens 5 Zeilen (InboxStyle), Rest als "und N weitere". */
    fun postTomorrow(context: Context, title: String, items: List<String>) {
        val id = notificationId(NotificationType.TOMORROW)
        val shown = items.take(MAX_LINES)
        val more = items.size - shown.size
        val style = NotificationCompat.InboxStyle().also { s ->
            shown.forEach { s.addLine(it) }
            if (more > 0) s.setSummaryText("und $more weitere")
        }
        val n = base(context, CHANNEL_SUMMARY, id, openApp(context, null, id, PlanDay.TOMORROW))
            .setContentTitle(title)
            .setContentText(if (more > 0) "${shown.first()} und ${items.size - 1} weitere" else shown.joinToString(", "))
            .setStyle(style)
            .build()
        post(context, id, n)
    }

    /**
     * Ergebnis einer Aufnahme, die vom Sperrbildschirm gestartet wurde: gesperrt nur die Anzahl
     * (öffentliche Version ohne Todo-Texte), entsperrt mit Texten. Verschwindet nach ca. 1 min.
     */
    fun postRecordResult(context: Context, created: List<String>, skipped: Int) {
        ensureChannels(context)
        val title = when (created.size) {
            0 -> "Nichts angelegt"
            1 -> "1 Todo angelegt"
            else -> "${created.size} Todos angelegt"
        }
        val skippedText = when (skipped) {
            0 -> null
            1 -> "1 Termin übersprungen"
            else -> "$skipped Termine übersprungen"
        }
        val body = (created + listOfNotNull(skippedText)).joinToString("\n")
        val public = NotificationCompat.Builder(context, CHANNEL_RECORD)
            .setSmallIcon(R.drawable.ic_stat_koe)
            .setContentTitle(title)
            .setContentText(skippedText)
            .build()
        val n = base(context, CHANNEL_RECORD, ID_RECORD_RESULT, openApp(context, null, ID_RECORD_RESULT))
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setTimeoutAfter(RESULT_TIMEOUT_MS)
            .build()
        post(context, ID_RECORD_RESULT, n)
    }

    /** Aufnahme nicht gesendet: Tippen öffnet den Aufnahme-Screen mit dem gesicherten Text. */
    fun postRecordUnsent(context: Context) {
        ensureChannels(context)
        val intent = Intent(context, RecordActivity::class.java).putExtra(RecordActivity.EXTRA_RESTORE, true)
        intent.data = Uri.parse("koe://record/restore")
        val pending = PendingIntent.getActivity(context, ID_RECORD_UNSENT, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val public = NotificationCompat.Builder(context, CHANNEL_RECORD)
            .setSmallIcon(R.drawable.ic_stat_koe)
            .setContentTitle("Nicht gesendet")
            .build()
        val n = base(context, CHANNEL_RECORD, ID_RECORD_UNSENT, pending)
            .setContentTitle("Nicht gesendet")
            .setContentText("Tippen zum erneut Senden")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .build()
        post(context, ID_RECORD_UNSENT, n)
    }

    fun cancelRecordUnsent(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_RECORD_UNSENT)
    }

    private const val MAX_LINES = 5
}
