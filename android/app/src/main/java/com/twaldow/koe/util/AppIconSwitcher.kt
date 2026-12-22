package com.twaldow.koe.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.ui.theme.ArcticMountainsTheme
import com.twaldow.koe.ui.theme.KoeThemes

private const val TAG = "AppIconSwitcher"
private const val ALIAS_PACKAGE = "com.twaldow.koe"

/**
 * Schaltet das Launcher-Icon per `activity-alias` je Theme um (siehe AndroidManifest.xml,
 * spec-v1.md §4 "App-Icon"). Genau ein Alias ist aktiv; ist die Einstellung "App-Icon an Theme
 * anpassen" aus, immer das Arctic-Icon. Manche Launcher entfernen das Icon beim Umschalten kurz
 * vom Homescreen, deshalb ruft [KoeApplication] [sync] erst auf, wenn keine Activity mehr sichtbar ist.
 */
object AppIconSwitcher {
    /** Gleicht die Aliase mit Einstellung + Theme ab. Fängt alle Fehler ab, wirft nie. */
    fun sync(context: Context) {
        try {
            val target = if (ThemeSettings.isIconFollowsThemeBlocking(context)) {
                ThemeSettings.selectedThemeBlocking(context).iconAlias
            } else {
                ArcticMountainsTheme.iconAlias
            }
            val pm = context.packageManager
            val components = KoeThemes.associate { it.iconAlias to ComponentName(context.packageName, "$ALIAS_PACKAGE.${it.iconAlias}") }
            val targetComponent = components[target] ?: return
            // Erst den gewünschten Alias aktivieren, dann die anderen deaktivieren: es gibt nie keinen.
            setEnabled(pm, targetComponent, true)
            components.forEach { (alias, component) -> if (alias != target) setEnabled(pm, component, false) }
        } catch (e: Exception) {
            Log.w(TAG, "App-Icon konnte nicht umgeschaltet werden", e)
        }
    }

    private fun setEnabled(pm: PackageManager, component: ComponentName, enabled: Boolean) {
        val wanted = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        if (pm.getComponentEnabledSetting(component) == wanted) return
        pm.setComponentEnabledSetting(component, wanted, PackageManager.DONT_KILL_APP)
    }
}
