package com.twaldow.koe.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.VoiceRepository
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.ui.voice.SpeechRecognizerController
import com.twaldow.koe.ui.voice.VoiceUiState
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Gemeinsame Aufnahme-/Korrektur-/Sende-Logik für den Hinzufügen-Button
 * ([com.twaldow.koe.ui.voice.VoiceAddButton]) und den Aufnahme-Screen
 * ([com.twaldow.koe.ui.voice.RecordActivity], über Widget/App-Shortcut) - ein
 * Zustandsautomat (VoiceUiState), damit beide Einstiegspunkte exakt denselben Ablauf
 * durchlaufen (Aufnahme -> Korrektur -> Bestätigung -> Senden), siehe spec-v1.md §3/§4.
 */
class VoiceRecordingViewModel(application: Application) : AndroidViewModel(application) {

    private val voiceRepository = VoiceRepository()
    private var folderId: Int? = null
    private var lastPartialText = ""

    private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val controller = SpeechRecognizerController(
        context = application,
        onPartialResult = { text ->
            lastPartialText = text
            _state.value = when (val s = _state.value) {
                is VoiceUiState.Recording -> VoiceUiState.Recording(text)
                is VoiceUiState.Pinned -> VoiceUiState.Pinned(text)
                else -> s
            }
        },
        onFinalResult = { text ->
            if (_state.value is VoiceUiState.Recording || _state.value is VoiceUiState.Pinned) {
                finishRecording(text)
            }
        },
        onError = { message ->
            val partial = when (val s = _state.value) {
                is VoiceUiState.Recording -> s.partialText
                is VoiceUiState.Pinned -> s.text
                else -> null
            }
            _state.value = if (!partial.isNullOrBlank()) VoiceUiState.Error(partial, message) else VoiceUiState.Idle
        },
        onRmsChanged = { rms -> _rmsLevel.value = rms },
    )

    val isAvailable: Boolean get() = controller.isAvailable

    fun setFolderId(id: Int?) {
        folderId = id
    }

    fun startRecording() {
        lastPartialText = ""
        _state.value = VoiceUiState.Recording("")
        controller.start()
    }

    fun pin() {
        _state.value = VoiceUiState.Pinned((_state.value as? VoiceUiState.Recording)?.partialText ?: "")
    }

    /** Bricht eine laufende Aufnahme ab (ohne Ergebnis) und geht zurück auf Idle. */
    fun cancelRecording() {
        controller.cancel()
        _state.value = VoiceUiState.Idle
    }

    fun reportUnavailable() {
        _state.value = VoiceUiState.Error("", "Spracherkennung auf diesem Gerät nicht verfügbar")
    }

    // Loslassen/Senden ruft stop() auf, aber manche Geräte liefern danach nie onResults. Als
    // Absicherung fällt stopAndSend() nach kurzer Wartezeit auf lastPartialText zurück, damit
    // das Gesagte nie verloren geht (siehe spec-v1.md Fehlerfall).
    fun stopAndSend() {
        controller.stop()
        viewModelScope.launch {
            delay(1500)
            if (_state.value is VoiceUiState.Recording || _state.value is VoiceUiState.Pinned) {
                finishRecording(lastPartialText)
            }
        }
    }

    fun dismiss() {
        _state.value = VoiceUiState.Idle
    }

    fun retry(transcript: String) = sendTranscript(transcript)

    fun confirmSend(text: String) = sendTranscript(text)

    private fun sendTranscript(text: String) {
        _state.value = VoiceUiState.Sending(text)
        viewModelScope.launch {
            try {
                val result = voiceRepository.send(text = text, folderId = folderId)
                if (result.question != null) {
                    // question-Rückfrage ist im Backend noch nicht implementiert (TODO in voice.py);
                    // wir zeigen sie trotzdem an, statt sie zu verschlucken.
                    _state.value = VoiceUiState.Error(text, "Rückfrage: ${result.question}")
                } else {
                    _state.value = VoiceUiState.Result(result)
                }
            } catch (e: IOException) {
                _state.value = VoiceUiState.Error(text, "${e.message ?: e.toString()} – Ist Tailscale aktiv?")
            } catch (e: Exception) {
                _state.value = VoiceUiState.Error(text, e.message ?: e.toString())
            }
        }
    }

    // Nur wenn die Einstellung "Text nach Aufnahme bearbeiten" aktiv ist, wird der Text statt
    // sofort zu senden erst zur Bestätigung angezeigt (VoiceUiState.Confirming).
    private fun showConfirmationOrSend(text: String, originalText: String?) {
        if (VoiceSettings.isEditAfterRecordingEnabled(getApplication())) {
            _state.value = VoiceUiState.Confirming(text, originalText)
        } else {
            sendTranscript(text)
        }
    }

    // Vor der Bestätigung korrigiert Haiku Spracherkennungsfehler im Transkript (siehe
    // spec-v1.md Abschnitt 3 "/voice-todos/correct"). Schlägt der Call fehl, bleibt das
    // Originaltranskript erhalten (Error-Zustand wie bisher, nie verloren).
    private fun finishRecording(text: String) {
        _state.value = VoiceUiState.Correcting(text)
        viewModelScope.launch {
            try {
                val result = voiceRepository.correct(text = text, folderId = folderId)
                showConfirmationOrSend(result.correctedText, if (result.changed) text else null)
            } catch (e: IOException) {
                _state.value = VoiceUiState.Error(text, "${e.message ?: e.toString()} – Ist Tailscale aktiv?")
            } catch (e: Exception) {
                _state.value = VoiceUiState.Error(text, e.message ?: e.toString())
            }
        }
    }

    override fun onCleared() {
        controller.destroy()
    }
}
