package com.twaldow.koe.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.twaldow.koe.widget.WidgetCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.profileDataStore by preferencesDataStore(name = "profile_settings")

/** Angemeldetes Profil dieses Geräts: der Profil-Code (Bearer-Token) und der Anzeigename. */
data class ProfileSession(val token: String, val name: String)

/**
 * Das Profil dieses Geräts (spec-v1.md §3 "Auth"). Der Token liegt im DataStore (nicht in
 * BuildConfig) und wird beim App-Start einmal gelesen ([init], aus [com.twaldow.koe.KoeApplication]),
 * danach steht er im Speicher - der OkHttp-Interceptor, Widgets, Kachel, Benachrichtigungen und
 * der Aufnahme-Screen lesen alle denselben Wert über [token]. Ohne Token ist [session] null.
 * Die Datei ist vom Backup ausgenommen (res/xml/backup_rules.xml, data_extraction_rules.xml).
 */
object ProfileStore {
    private val KEY_TOKEN = stringPreferencesKey("token")
    private val KEY_NAME = stringPreferencesKey("name")

    private lateinit var appContext: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _session = MutableStateFlow<ProfileSession?>(null)
    val session: StateFlow<ProfileSession?> = _session.asStateFlow()

    /** Einmaliger Hinweis für den Einstieg, z. B. nach abgelehntem Token (401 im Betrieb). */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** Einmal beim Prozessstart: liest den gespeicherten Token (kleine Datei, synchron). */
    fun init(context: Context) {
        appContext = context.applicationContext
        _session.value = runBlocking {
            val prefs = appContext.profileDataStore.data.first()
            val token = prefs[KEY_TOKEN]
            if (token.isNullOrBlank()) null else ProfileSession(token, prefs[KEY_NAME].orEmpty())
        }
    }

    fun token(): String? = _session.value?.token

    suspend fun save(token: String, name: String) {
        appContext.profileDataStore.edit {
            it[KEY_TOKEN] = token
            it[KEY_NAME] = name
        }
        _notice.value = null
        _session.value = ProfileSession(token, name)
        WidgetCache.clear(appContext)
    }

    /** Abmelden („Profil wechseln“): Token und Name löschen, zurück zum Einstieg. */
    suspend fun clear() {
        _session.value = null
        WidgetCache.clear(appContext)
        appContext.profileDataStore.edit { it.clear() }
    }

    /**
     * Der Server hat [sentToken] abgelehnt (401). Nur wenn das noch der gespeicherte Token ist
     * (eine späte Antwort auf einen alten Token darf ein neues Login nicht abmelden): löschen
     * und Hinweis setzen. Läuft aus dem Interceptor, daher ohne suspend.
     */
    fun onUnauthorized(sentToken: String) {
        if (_session.value?.token != sentToken) return
        _notice.value = "Profil-Code wird vom Server nicht mehr akzeptiert. Bitte neu eingeben."
        _session.value = null
        WidgetCache.clear(appContext)
        scope.launch { appContext.profileDataStore.edit { it.clear() } }
    }

    fun consumeNotice() {
        _notice.value = null
    }
}
