package com.twaldow.koe

import android.app.Application
import com.twaldow.koe.data.remote.ServerSelector

class KoeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) ServerSelector.init(this) // Spike LAN-Fallback
    }
}
