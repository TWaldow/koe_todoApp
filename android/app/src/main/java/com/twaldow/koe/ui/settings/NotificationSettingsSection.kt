package com.twaldow.koe.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.twaldow.koe.data.settings.NotificationSettings
import com.twaldow.koe.data.settings.NotificationType
import com.twaldow.koe.domain.model.Folder
import com.twaldow.koe.notifications.NotificationBuilder
import com.twaldow.koe.notifications.NotificationScheduler
import com.twaldow.koe.widget.resolveFolder

private fun title(type: NotificationType) = when (type) {
    NotificationType.URGENT_MORNING -> "Dringend morgens"
    NotificationType.URGENT_NOON -> "Dringend mittags"
    NotificationType.PLAN -> "Planen"
    NotificationType.TOMORROW -> "Morgen steht an"
}

private fun subtitle(type: NotificationType) = when (type) {
    NotificationType.URGENT_MORNING -> "Das dringendste Todo, mit „Erledigt“-Button"
    NotificationType.URGENT_NOON -> "Nochmal, nur wenn noch etwas offen ist"
    NotificationType.PLAN -> "Abends die Frage, ob morgen geplant ist"
    NotificationType.TOMORROW -> "Abends eine Übersicht über morgen"
}

private fun timeText(h: Int, m: Int) = "%02d:%02d".format(h, m)

/**
 * Gruppe "Benachrichtigungen" (spec-v1.md §4): je Benachrichtigung Schalter, darunter (wenn an)
 * die Uhrzeit; gemeinsamer Ordner für "Planen" und "Morgen steht an". Jede Änderung plant sofort neu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsSection(folders: List<Folder>) {
    val context = LocalContext.current
    // Einfacher Zähler, der die Zeilen nach jeder Änderung neu aus den Einstellungen liest.
    var version by remember { mutableIntStateOf(0) }
    var timeFor by remember { mutableStateOf<NotificationType?>(null) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showBlockedDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        version++
        if (!granted) showBlockedDialog = true
    }

    @Suppress("UNUSED_EXPRESSION") version
    val blocked = !NotificationBuilder.canPost(context)

    SettingsSection("Benachrichtigungen", badge = "nur auf diesem Gerät") {
        if (blocked) {
            ValueRow(
                icon = Icons.Filled.Warning,
                title = "Benachrichtigungen erlauben",
                subtitle = "Ohne Erlaubnis kann Koe dich nicht erinnern",
                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            )
        }
        NotificationType.entries.forEach { type ->
            val enabled = NotificationSettings.isEnabled(context, type)
            SwitchRow(
                icon = BELL_ICON,
                title = title(type),
                subtitle = subtitle(type),
                checked = enabled,
                onCheckedChange = {
                    NotificationSettings.setEnabled(context, type, it)
                    NotificationScheduler.scheduleAll(context)
                    version++
                    // Beim (ersten) Einschalten um die Erlaubnis bitten.
                    if (it && !NotificationBuilder.canPost(context)) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
            if (enabled) {
                ValueRow(
                    icon = SCHEDULE_ICON,
                    title = "Uhrzeit",
                    value = timeText(NotificationSettings.hour(context, type), NotificationSettings.minute(context, type)),
                    onClick = { timeFor = type },
                )
            }
        }
        val planUsed = NotificationSettings.isEnabled(context, NotificationType.PLAN) ||
            NotificationSettings.isEnabled(context, NotificationType.TOMORROW)
        if (planUsed) {
            val folder = resolveFolder(folders.sortedBy { it.position }, NotificationSettings.planFolderId(context))
            ValueRow(
                icon = BELL_ICON,
                title = "Ordner für die Planung",
                subtitle = "Für „Planen“ und „Morgen steht an“",
                value = folder?.name,
                onClick = { showFolderDialog = true },
            )
        }
    }

    timeFor?.let { type ->
        val state = rememberTimePickerState(
            initialHour = NotificationSettings.hour(context, type),
            initialMinute = NotificationSettings.minute(context, type),
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timeFor = null },
            title = { Text(title(type)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    NotificationSettings.setTime(context, type, state.hour, state.minute)
                    NotificationScheduler.scheduleAll(context)
                    timeFor = null
                    version++
                }) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { timeFor = null }) { Text("Abbrechen") } },
        )
    }

    if (showFolderDialog) {
        val current = resolveFolder(folders.sortedBy { it.position }, NotificationSettings.planFolderId(context))?.id
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("Ordner für die Planung") },
            text = {
                Column {
                    folders.sortedBy { it.position }.forEach { folder ->
                        ListItem(
                            modifier = Modifier.clickable {
                                NotificationSettings.setPlanFolderId(context, folder.id)
                                showFolderDialog = false
                                version++
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { RadioButton(selected = folder.id == current, onClick = null) },
                            headlineContent = { Text(folder.name) },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showFolderDialog = false }) { Text("Abbrechen") } },
        )
    }

    if (showBlockedDialog) {
        AlertDialog(
            onDismissRequest = { showBlockedDialog = false },
            title = { Text("Benachrichtigungen sind aus") },
            text = { Text("Android blockiert Benachrichtigungen für Koe. In den Systemeinstellungen kannst du sie erlauben.") },
            confirmButton = {
                TextButton(onClick = {
                    showBlockedDialog = false
                    openAppNotificationSettings(context)
                }) { Text("Einstellungen öffnen") }
            },
            dismissButton = { TextButton(onClick = { showBlockedDialog = false }) { Text("Später") } },
        )
    }
}

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
