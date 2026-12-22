package com.twaldow.koe.ui.settings

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavHostController
import com.twaldow.koe.data.settings.NotificationSettings
import com.twaldow.koe.data.settings.NotificationType
import com.twaldow.koe.viewmodel.MainViewModel

/** Unterseite "Benachrichtigungen": alle Benachrichtigungs-Einstellungen (Inhalt unverändert). */
@Composable
fun NotificationSettingsScreen(navController: NavHostController, mainViewModel: MainViewModel) {
    val folders = mainViewModel.uiState.collectAsState().value.folders
    SettingsSubpage(title = "Benachrichtigungen", navController = navController) {
        NotificationSettingsSection(folders = folders)
    }
}

/** Zusammenfassung für die Hauptseite, z. B. "4 aktiv · 9:00, 13:00, 20:00, 21:30". */
fun notificationSummary(context: Context): String {
    val times = NotificationType.entries
        .filter { NotificationSettings.isEnabled(context, it) }
        .map { NotificationSettings.hour(context, it) * 60 + NotificationSettings.minute(context, it) }
        .sorted()
    if (times.isEmpty()) return "Alle aus"
    return "${times.size} aktiv · " + times.joinToString(", ") { "%d:%02d".format(it / 60, it % 60) }
}
