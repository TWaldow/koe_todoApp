package com.twaldow.koe.viewmodel

import com.twaldow.koe.widget.WidgetRefresh
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.VoiceRepository
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.ui.voice.SpeechRecognizerController
import com.twaldow.koe.ui.voice.VoiceUiState
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "VoiceRecordingViewModel"
private const val MAX_RESTART_FAILURES = 5
private const val ERROR_SPEECH_TIMEOUT = android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
private const val ERROR_NO_MATCH = android.speech.SpeechRecognizer.ERROR_NO_MATCH
private const val ERROR_RECOGNIZER_BUSY = android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY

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
    /** Fokus-Ansicht: angelegte Todos direkt für heute/morgen einplanen (null = nicht einplanen). */
    private var plan: PlanDay? = null
    private var lastPartialText = ""

    // Button-Modus (Hinzufügen-Button in der App): Eine Sprechpause beendet die Aufnahme NICHT.
    // Liefert der Recognizer bei Stille ein Ergebnis/"nichts verstanden", wird der bisherige Text
    // in [accumulated] übernommen und der Recognizer neu gestartet; neuer Text wird angehängt.
    // Aufnahme-Screen (Widget) bleibt im alten Modus (continuous = false).
    private var continuous = false
    private var stopping = false
    private var accumulated = ""
    private var session = 0
    private var restartFailures = 0

    private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val controller = SpeechRecognizerController(
        context = application,
        onPartialResult = { text ->
            restartFailures = 0
            setLiveText(combined(text))
        },
        onFinalResult = { text ->
            if (isRecordingState()) {
                restartFailures = 0
                if (continuous && !stopping) {
                    accumulated = combined(text)
                    setLiveText(accumulated)
                    restartRecognizer()
                } else {
                    finishRecording(combined(text))
                }
            }
        },
        onError = { message, code ->
            if (isRecordingState()) {
                val silence = code == ERROR_SPEECH_TIMEOUT || code == ERROR_NO_MATCH
                val busy = code == ERROR_RECOGNIZER_BUSY
                if (continuous && !stopping && (silence || busy) && restartFailures < MAX_RESTART_FAILURES) {
                    // Pause: weiter aufnehmen, bisherigen Text behalten.
                    restartFailures++
                    restartRecognizer()
                } else if (stopping && silence && combined("").isNotBlank()) {
                    // Loslassen/Senden nach einer Pause: das bisher Gesagte senden, nicht verwerfen.
                    finishRecording(combined(""))
                } else {
                    val partial = when (val s = _state.value) {
                        is VoiceUiState.Recording -> s.partialText
                        is VoiceUiState.Pinned -> s.text
                        else -> null
                    }
                    _state.value = if (!partial.isNullOrBlank()) VoiceUiState.Error(partial, message) else VoiceUiState.Idle
                }
            }
        },
        onRmsChanged = { rms -> _rmsLevel.value = rms },
    )

    val isAvailable: Boolean get() = controller.isAvailable

    fun setFolderId(id: Int?) {
        folderId = id
    }

    fun setPlan(day: PlanDay?) {
        plan = day
    }

    private fun isRecordingState() = _state.value is VoiceUiState.Recording || _state.value is VoiceUiState.Pinned

    private fun combined(partial: String) =
        listOf(accumulated, partial).filter { it.isNotBlank() }.joinToString(" ")

    private fun setLiveText(text: String) {
        lastPartialText = text
        _state.value = when (val s = _state.value) {
            is VoiceUiState.Recording -> VoiceUiState.Recording(text)
            is VoiceUiState.Pinned -> VoiceUiState.Pinned(text)
            else -> s
        }
    }

    private fun restartRecognizer() {
        val mySession = session
        viewModelScope.launch {
            delay(150)
            if (mySession == session && !stopping && isRecordingState()) controller.start()
        }
    }

    /** [continuous] = true für den Hinzufügen-Button: Sprechpausen beenden die Aufnahme nicht. */
    fun startRecording(continuous: Boolean = false) {
        session++
        this.continuous = continuous
        stopping = false
        accumulated = ""
        restartFailures = 0
        lastPartialText = ""
        _state.value = VoiceUiState.Recording("")
        controller.start()
    }

    fun pin() {
        _state.value = VoiceUiState.Pinned((_state.value as? VoiceUiState.Recording)?.partialText ?: "")
    }

    /** Bricht eine laufende Aufnahme ab (ohne Ergebnis) und geht zurück auf Idle. */
    fun cancelRecording() {
        session++
        stopping = true
        accumulated = ""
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
        stopping = true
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
                val result = voiceRepository.send(text = text, folderId = folderId, plan = plan)
                if (result.question != null) {
                    // question-Rückfrage ist im Backend noch nicht implementiert (TODO in voice.py);
                    // wir zeigen sie trotzdem an, statt sie zu verschlucken.
                    _state.value = VoiceUiState.Error(text, "Rückfrage: ${result.question}")
                } else {
                    _state.value = VoiceUiState.Result(result)
                    WidgetRefresh.all(getApplication())
                }
            } catch (e: Exception) {
                _state.value = VoiceUiState.Error(text, describeError(TAG, e))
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
            } catch (e: Exception) {
                _state.value = VoiceUiState.Error(text, describeError(TAG, e))
            }
        }
    }

    override fun onCleared() {
        controller.destroy()
    }
}
