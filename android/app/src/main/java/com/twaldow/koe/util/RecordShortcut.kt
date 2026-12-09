package com.twaldow.koe.util

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.twaldow.koe.R
import com.twaldow.koe.ui.voice.RecordActivity

private const val SHORTCUT_ID = "record"

/**
 * Dynamischer App-Shortcut "Aufnahme" (Gedrückthalten des App-Icons), siehe spec-v1.md §4
 * "App-Shortcut". [sync] gleicht den tatsächlichen Shortcut mit der Einstellung ab (an/aus) -
 * aufgerufen beim App-Start und beim Umschalten in den Einstellungen.
 */
object RecordShortcut {
    fun sync(context: Context, enabled: Boolean) {
        if (enabled) {
            val intent = Intent(context, RecordActivity::class.java).setAction(Intent.ACTION_VIEW)
            val shortcut = ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
                .setShortLabel("Aufnahme")
                .setLongLabel("Aufnahme starten")
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_mic))
                .setIntent(intent)
                .build()
            ShortcutManagerCompat.addDynamicShortcuts(context, listOf(shortcut))
        } else {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(SHORTCUT_ID))
        }
    }
}
