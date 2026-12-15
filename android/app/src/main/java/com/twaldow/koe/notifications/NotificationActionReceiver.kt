package com.twaldow.koe.notifications

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.twaldow.koe.data.repository.TodoRepository
import com.twaldow.koe.util.TodoChanges
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Button "Erledigt" der Dringend-Benachrichtigungen: `POST /todos/{id}/complete`. */
class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_COMPLETE = "com.twaldow.koe.action.COMPLETE_TODO"
        const val EXTRA_TODO_ID = "todo_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_COMPLETE) return
        val todoId = intent.getIntExtra(EXTRA_TODO_ID, -1)
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (todoId < 0) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                TodoRepository().completeTodo(todoId)
                app.getSystemService(NotificationManager::class.java).cancel(notificationId)
                TodoChanges.changedOutsideApp(app)
            } catch (e: Exception) {
                // Benachrichtigung bleibt, nur ein kurzer Hinweis.
                Log.e("Notifications", "Erledigt fehlgeschlagen", e)
                CoroutineScope(Dispatchers.Main).launch {
                    Toast.makeText(app, "Konnte nicht abgehakt werden. Später erneut versuchen.", Toast.LENGTH_SHORT).show()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
