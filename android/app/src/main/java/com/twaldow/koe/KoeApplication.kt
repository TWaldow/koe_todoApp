package com.twaldow.koe

import android.app.Application
import com.twaldow.koe.data.settings.ProfileStore

/** Lädt den gespeicherten Profil-Code, bevor Activities, Widgets, Kachel oder Worker Requests senden. */
class KoeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ProfileStore.init(this)
    }
}
