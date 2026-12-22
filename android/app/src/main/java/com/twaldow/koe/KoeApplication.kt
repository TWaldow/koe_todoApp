package com.twaldow.koe

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.util.AppIconSwitcher

/** Lädt den gespeicherten Profil-Code, bevor Activities, Widgets, Kachel oder Worker Requests senden. */
class KoeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ProfileStore.init(this)
        registerIconSyncOnBackground()
    }

    /** Das Launcher-Icon wird erst umgeschaltet, wenn keine Activity mehr sichtbar ist
     * (Hintergrund), siehe [AppIconSwitcher]. */
    private fun registerIconSyncOnBackground() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0

            override fun onActivityStarted(activity: Activity) { started++ }

            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                if (started == 0 && !activity.isChangingConfigurations) AppIconSwitcher.sync(applicationContext)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
