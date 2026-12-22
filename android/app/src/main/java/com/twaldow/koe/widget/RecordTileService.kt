package com.twaldow.koe.widget

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.twaldow.koe.MainActivity
import com.twaldow.koe.R
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.ui.voice.RecordActivity

/**
 * Schnelleinstellungs-Kachel "Koe Aufnahme" (spec-v1.md §4 "Kachel"): öffnet den Aufnahme-Screen,
 * auch über dem Sperrbildschirm. Bewusst KEIN unlockAndRun - die [RecordActivity] zeigt sich selbst
 * über dem Sperrbildschirm (showWhenLocked), das Gerät bleibt gesperrt.
 */
class RecordTileService : TileService() {

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = getString(R.string.tile_label)
            icon = Icon.createWithResource(this@RecordTileService, R.drawable.ic_stat_koe)
            updateTile()
        }
    }

    override fun onClick() {
        // Ohne Profil-Code zuerst zum Einstieg in die App.
        val target = if (ProfileStore.token() == null) MainActivity::class.java else RecordActivity::class.java
        val intent = Intent(this, target).setAction(Intent.ACTION_VIEW)
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        startActivityAndCollapse(pending) // API 34+ (minSdk 34)
    }
}
