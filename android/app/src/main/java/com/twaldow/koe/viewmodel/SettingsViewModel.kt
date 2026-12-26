package com.twaldow.koe.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.SettingsRepository
import com.twaldow.koe.util.describeError
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ServerStatus {
    data object Checking : ServerStatus

    /** [version] ist null bei älteren Backends ohne Versionsfeld in `/health`. */
    data class Reachable(val version: String?) : ServerStatus

    data object Unreachable : ServerStatus
}

data class SettingsUiState(
    val urgentDays: Int = 2,
    val resetHour: Int = 4,
    /** Zeitzone, wie sie auf dem Server steht (nach dem Abgleich mit dem Gerät). */
    val timezone: String = ZoneId.systemDefault().id,
    /** Profil-Schalter „Unerledigtes automatisch übernehmen“ (`/profiles/me`). */
    val autoCarryOver: Boolean = false,
    val serverStatus: ServerStatus = ServerStatus.Checking,
    /** Kurzlebige Fehlermeldung (Snackbar), wird per [SettingsViewModel.clearMessage] geleert. */
    val message: String? = null,
)

private const val TAG = "SettingsViewModel"
private const val URGENT_DAYS_SAVE_DELAY_MS = 400L

/**
 * Server-Settings (Dringend-Schwelle, Tagesbeginn, Zeitzone) und Server-Status für die
 * Einstellungsseite (spec-v1.md §4 "Einstellungen"). Änderungen gelten sofort in der UI und
 * werden gespeichert; schlägt das fehl, wird auf den zuletzt gespeicherten Wert zurückgesetzt
 * und der Fehler über [describeError] gemeldet.
 */
class SettingsViewModel(
    private val repository: SettingsRepository = SettingsRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var savedUrgentDays = _uiState.value.urgentDays
    private var urgentDaysJob: Job? = null

    init {
        loadSettings()
        checkServer()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            try {
                val autoCarry = repository.getAutoCarryOver()
                _uiState.update { it.copy(autoCarryOver = autoCarry) }
                val settings = repository.getSettingsSyncingTimezone(ZoneId.systemDefault().id)
                savedUrgentDays = settings.urgentDays
                _uiState.update {
                    it.copy(
                        urgentDays = settings.urgentDays,
                        resetHour = settings.resetHour,
                        timezone = settings.timezone,
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(message = describeError(TAG, e)) }
            }
        }
    }

    /** Fragt `/health` ab; Tippen auf die Statuszeile ruft das erneut auf. */
    fun checkServer() {
        _uiState.update { it.copy(serverStatus = ServerStatus.Checking) }
        viewModelScope.launch {
            val status = try {
                ServerStatus.Reachable(repository.getHealth().version?.takeIf { it.isNotBlank() })
            } catch (e: Exception) {
                android.util.Log.e(TAG, "Health-Check fehlgeschlagen", e)
                ServerStatus.Unreachable
            }
            _uiState.update { it.copy(serverStatus = status) }
        }
    }

    /**
     * Stepper: der Wert ändert sich sofort, gespeichert wird erst, wenn kurz nicht mehr
     * getippt wurde (mehrfaches Tippen = ein Request). [onSaved] meldet den gespeicherten Wert
     * (damit die Listen im Hauptbildschirm neu laden können).
     */
    fun setUrgentDays(days: Int, onSaved: (Int) -> Unit) {
        val value = days.coerceIn(0, 14)
        _uiState.update { it.copy(urgentDays = value) }
        urgentDaysJob?.cancel()
        urgentDaysJob = viewModelScope.launch {
            delay(URGENT_DAYS_SAVE_DELAY_MS)
            try {
                val saved = repository.setUrgentDays(value).urgentDays
                savedUrgentDays = saved
                _uiState.update { it.copy(urgentDays = saved) }
                onSaved(saved)
            } catch (e: Exception) {
                _uiState.update { it.copy(urgentDays = savedUrgentDays, message = describeError(TAG, e)) }
            }
        }
    }

    fun setResetHour(hour: Int) {
        val previous = _uiState.value.resetHour
        val value = hour.coerceIn(0, 23)
        if (value == previous) return
        _uiState.update { it.copy(resetHour = value) }
        viewModelScope.launch {
            try {
                val saved = repository.setResetHour(value).resetHour
                _uiState.update { it.copy(resetHour = saved) }
            } catch (e: Exception) {
                _uiState.update { it.copy(resetHour = previous, message = describeError(TAG, e)) }
            }
        }
    }

    fun setAutoCarryOver(enabled: Boolean, onSaved: () -> Unit) {
        val previous = _uiState.value.autoCarryOver
        if (enabled == previous) return
        _uiState.update { it.copy(autoCarryOver = enabled) }
        viewModelScope.launch {
            try {
                val saved = repository.setAutoCarryOver(enabled)
                _uiState.update { it.copy(autoCarryOver = saved) }
                onSaved()
            } catch (e: Exception) {
                _uiState.update { it.copy(autoCarryOver = previous, message = describeError(TAG, e)) }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
