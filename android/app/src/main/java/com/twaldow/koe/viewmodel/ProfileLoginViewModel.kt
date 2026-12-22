package com.twaldow.koe.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.ProfileRepository
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class ProfileLoginUiState(
    val code: String = "",
    val isChecking: Boolean = false,
    val error: String? = null,
)

private const val TAG = "ProfileLoginViewModel"

/** Einstieg ohne gespeicherten Profil-Code: prüft die Eingabe per `GET /profiles/me` und speichert sie. */
class ProfileLoginViewModel(
    private val repository: ProfileRepository = ProfileRepository(),
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileLoginUiState())
    val uiState: StateFlow<ProfileLoginUiState> = _uiState.asStateFlow()

    fun onCodeChange(value: String) = _uiState.update { it.copy(code = value, error = null) }

    /** Bei Erfolg ist der Code im ProfileStore gespeichert; die Activity reagiert darauf. */
    fun submit() {
        val code = _uiState.value.code.trim()
        if (code.isEmpty() || _uiState.value.isChecking) return
        _uiState.update { it.copy(isChecking = true, error = null) }
        viewModelScope.launch {
            try {
                repository.signIn(code)
                _uiState.update { it.copy(isChecking = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = if (e is HttpException && e.code() == 401) {
                    "Profil-Code ungültig. Bitte prüfen und erneut eingeben."
                } else {
                    describeError(TAG, e)
                }
                _uiState.update { it.copy(isChecking = false, error = message) }
            }
        }
    }
}
