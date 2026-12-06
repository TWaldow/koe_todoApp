package com.twaldow.koe.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.themeDataStore by preferencesDataStore(name = "theme_settings")

/**
 * Theme-Wahl (hell/dunkel, Standard hell, siehe spec-v1.md Abschnitt 1 "Settings/Gerät").
 * Kein "System"-Modus in v1. [isDarkThemeBlocking] wird einmal synchron beim App-Start
 * gelesen (siehe MainActivity), damit das Theme beim ersten Frame schon stimmt und es
 * nicht zwischen hell und dunkel flackert.
 */
object ThemeSettings {
    private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")

    fun isDarkThemeBlocking(context: Context): Boolean = runBlocking {
        context.themeDataStore.data.map { it[KEY_DARK_THEME] ?: false }.first()
    }

    suspend fun setDarkTheme(context: Context, enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_DARK_THEME] = enabled }
    }
}
