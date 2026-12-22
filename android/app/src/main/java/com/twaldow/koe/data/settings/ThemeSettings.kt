package com.twaldow.koe.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.twaldow.koe.ui.theme.ArcticMountainsTheme
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.ui.theme.KoeThemes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.themeDataStore by preferencesDataStore(name = "theme_settings")

/**
 * Theme-Wahl (Farbthema + hell/dunkel, Standard "Arctic Mountains"/hell, siehe spec-v1.md
 * Abschnitt 1 "Settings/Gerät"). Kein "System"-Modus in v1. [isDarkThemeBlocking]/
 * [selectedThemeBlocking] werden einmal synchron beim App-Start gelesen (siehe MainActivity,
 * RecordActivity), damit das Theme beim ersten Frame schon stimmt und es nicht kurz im
 * falschen Theme aufblitzt.
 */
object ThemeSettings {
    private val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
    private val KEY_THEME_NAME = stringPreferencesKey("theme_name")

    fun isDarkThemeBlocking(context: Context): Boolean = runBlocking {
        context.themeDataStore.data.map { it[KEY_DARK_THEME] ?: false }.first()
    }

    private val KEY_ICON_FOLLOWS_THEME = booleanPreferencesKey("icon_follows_theme")

    /** "App-Icon an Theme anpassen" (Standard aus), siehe [com.twaldow.koe.util.AppIconSwitcher]. */
    fun isIconFollowsThemeBlocking(context: Context): Boolean = runBlocking {
        context.themeDataStore.data.map { it[KEY_ICON_FOLLOWS_THEME] ?: false }.first()
    }

    suspend fun setIconFollowsTheme(context: Context, enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_ICON_FOLLOWS_THEME] = enabled }
    }

    suspend fun setDarkTheme(context: Context, enabled: Boolean) {
        context.themeDataStore.edit { it[KEY_DARK_THEME] = enabled }
    }

    /** Fällt auf [ArcticMountainsTheme] zurück, falls der gespeicherte Name kein bekanntes
     * Theme (mehr) ist - nichts gespeichert = erster Start = ebenfalls der Standard. */
    fun selectedThemeBlocking(context: Context): KoeThemeDefinition = runBlocking { selectedTheme(context) }

    /** Wie [selectedThemeBlocking], aber als normale suspend fun für Aufrufer, die schon in
     * einer Coroutine laufen (z. B. Glance-Widgets' `provideGlance`). */
    suspend fun selectedTheme(context: Context): KoeThemeDefinition {
        val name = context.themeDataStore.data.map { it[KEY_THEME_NAME] }.first()
        return KoeThemes.find { it.name == name } ?: ArcticMountainsTheme
    }

    suspend fun setSelectedTheme(context: Context, theme: KoeThemeDefinition) {
        context.themeDataStore.edit { it[KEY_THEME_NAME] = theme.name }
    }
}
