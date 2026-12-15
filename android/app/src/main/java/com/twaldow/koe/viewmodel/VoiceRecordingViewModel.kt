package com.twaldow.koe.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.twaldow.koe.data.repository.VoiceRepository
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.ui.voice.SpeechRecognizerController
import com.twaldow.koe.ui.voice.VoiceUiState
import com.twaldow.koe.notifications.NotificationBuilder
import com.twaldow.koe.util.TodoChanges
import com.twaldow.koe.util.UnsentRecording
import com.twaldow.koe.util.describeError
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "VoiceRecordingViewModel"
private const val MAX_ERROR_RETRIES = 5
private const val ABORT_GRACE_MS = 1_000L
private const val LOG = "KoeVoice"

private fun errorName(code: Int): String = when (code) {
    1 -> "NETWORK_TIMEOUT"; 2 -> "NETWORK"; 3 -> "AUDIO"; 4 -> "SERVER"; 5 -> "CLIENT"
    6 -> "SPEECH_TIMEOUT"; 7 -> "NO_MATCH"; 8 -> "RECOGNIZER_BUSY"; 9 -> "INSUFFICIENT_PERMISSIONS"
    10 -> "TOO_MANY_REQUESTS"; 11 -> "SERVER_DISCONNECTED"; 12 -> "LANGUAGE_NOT_SUPPORTED"
    13 -> "LANGUAGE_UNAVAILABLE"; 14 -> "CANNOT_CHECK_SUPPORT"; else -> "UNBEKANNT"
}

private const val ERROR_SPEECH_TIMEOUT = android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT
private const val ERROR_NO_MATCH = android.speech.SpeechRecognizer.ERROR_NO_MATCH
private const val ERROR_CLIENT = android.speech.SpeechRecognizer.ERROR_CLIENT
/** Nicht behebbar durch erneutes Starten (Berechtigung, Sprache nicht verfügbar). */
private val FATAL_ERRORS = setOf(
    android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
    android.speech.SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
    android.speech.SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
    android.speech.SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT,
)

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
    private var notifyResult = false

    // Eine Aufnahme sammelt ALLEN Text, bis Senden/Abbrechen/Loslassen (spec-v1.md §4):
    // [committed] = bestätigter Text aus beendeten Erkennungs-Sitzungen, [currentPartial] =
    // Teiltext der laufenden Sitzung. Angezeigt wird beides zusammen ([liveText]). Endet eine
    // Sitzung (Ergebnis, Stille, Fehler), wandert das Beste (final, sonst letzter Teiltext) in
    // [committed] - nie verworfen. Stille beendet die Aufnahme nie; solange sie aktiv ist, startet
    // der Recognizer automatisch neu.
    private var committed = ""
    private var currentPartial = ""
    private var stopping = false
    /** Läuft gerade eine Erkennungs-Sitzung (false in Pausen zwischen zwei Sitzungen)? */
    private var listening = false
    private var session = 0
    /** Nur fürs Logging: laufende Nummer der Erkennungs-Sitzungen dieser Aufnahme. */
    private var sessionNo = 0
    private var restartToken = 0
    private var silenceStreak = 0
    private var errorStreak = 0
    private var lastAbortAt = 0L

    private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val controller = SpeechRecognizerController(
        context = application,
        onPartialResult = { text ->
            if (isRecordingState() && listening) {
                silenceStreak = 0
                errorStreak = 0
                // Der Recognizer setzt den Teiltext nach einer Pause innerhalb derselben Sitzung
                // zurück (Samsung): den bisherigen Abschnitt vorher in den Puffer retten.
                if (partialWasReset(currentPartial, text)) commitSegment("ABSCHNITT", currentPartial)
                currentPartial = text
                publishLiveText(paused = false)
            }
        },
        onSegmentResult = { text ->
            if (isRecordingState() && listening) {
                // Segmentierte Sitzung: der Abschnitt ist fertig, der nächste beginnt leer.
                commitSegment("SEGMENT", text.takeIf { it.isNotBlank() } ?: currentPartial)
                currentPartial = ""
                publishLiveText(paused = true)
            }
        },
        onEndOfSegmentedSession = {
            if (isRecordingState()) {
                silenceStreak = 0
                errorStreak = 0
                endSession("onEndOfSegmentedSession", null)
                if (stopping) sendCollected() else resumeAfterSession()
            }
        },
        onFinalResult = { text ->
            if (isRecordingState()) {
                silenceStreak = 0
                errorStreak = 0
                endSession("onResults", text)
                if (stopping) sendCollected() else resumeAfterSession()
            }
        },
        onError = { message, code ->
            if (isRecordingState()) handleError(message, code)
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

    /** Vom Sperrbildschirm gestartet: Ergebnis zusätzlich als Benachrichtigung melden. */
    fun setNotifyResult(enabled: Boolean) {
        notifyResult = enabled
    }

    /** Text, der gerade noch nicht gesendet ist (für die lokale Sicherung), sonst null. */
    fun unsentText(): String? = when (val s = _state.value) {
        is VoiceUiState.Recording -> s.partialText
        is VoiceUiState.Pinned -> s.text
        is VoiceUiState.Correcting -> s.text
        is VoiceUiState.Confirming -> s.text
        is VoiceUiState.Sending -> s.text
        is VoiceUiState.Error -> s.transcript
        else -> null
    }?.takeIf { it.isNotBlank() }

    private fun isRecordingState() = _state.value is VoiceUiState.Recording || _state.value is VoiceUiState.Pinned

    /** Setzt Textstücke mit genau einem Leerzeichen zusammen (nichts Leeres, kein Doppelleerzeichen). */
    private fun join(vararg parts: String) =
        parts.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    private fun liveText() = join(committed, currentPartial)

    private fun publishLiveText(paused: Boolean) {
        val text = liveText()
        _state.value = when (val s = _state.value) {
            is VoiceUiState.Recording -> VoiceUiState.Recording(text, paused)
            is VoiceUiState.Pinned -> VoiceUiState.Pinned(text)
            else -> s
        }
    }

    /**
     * Hat der Recognizer den Teiltext zurückgesetzt? Ja, wenn der neue leer ist oder kürzer wird
     * und nicht mehr mit dem Anfang des vorherigen beginnt. Gewöhnliche Korrekturen mitten im
     * Satz (gleicher Anfang, Groß-/Kleinschreibung) zählen nicht.
     */
    private fun partialWasReset(previous: String, new: String): Boolean {
        if (previous.isBlank()) return false
        if (new.isBlank()) return true
        return new.length < previous.length &&
            !new.startsWith(previous.take(minOf(5, previous.length)), ignoreCase = true)
    }

    /** Hängt einen fertigen Abschnitt an den Puffer (Segment oder weggerollter Teiltext). */
    private fun commitSegment(kind: String, text: String) {
        val adopted = text.trim()
        if (adopted.isEmpty()) return
        if (committed.endsWith(adopted, ignoreCase = true)) {
            // Schon übernommen (Teiltext wurde vor dem Segment-Ergebnis zurückgesetzt): nicht doppelt.
            Log.d(LOG, "$kind schon im Puffer, nicht doppelt übernommen")
            return
        }
        committed = join(committed, adopted)
        Log.d(LOG, "$kind übernommen ${adopted.length} Zeichen")
    }

    /** Beendet die laufende Sitzung: das Beste (final, sonst letzter Teiltext) kommt in den Puffer. */
    private fun endSession(reason: String, finalText: String?) {
        val adopted = finalText?.takeIf { it.isNotBlank() } ?: currentPartial
        Log.i(LOG, "SITZUNG #$sessionNo ENDE: $reason, übernommen ${adopted.trim().length} Zeichen")
        committed = join(committed, adopted)
        currentPartial = ""
        listening = false
    }

    /** Nach einer Pause (Ergebnis oder Stille): Text zeigen und die nächste Sitzung starten. */
    private fun resumeAfterSession() {
        publishLiveText(paused = true)
        scheduleRestart(delayMs = (150L + 100L * silenceStreak).coerceAtMost(1_000L))
    }

    private fun scheduleRestart(delayMs: Long) {
        val mySession = session
        val myToken = ++restartToken
        viewModelScope.launch {
            delay(delayMs)
            if (mySession == session && myToken == restartToken && !stopping && isRecordingState()) {
                listening = true
                Log.i(LOG, "SITZUNG #${++sessionNo} START")
                controller.start()
            }
        }
    }

    private fun handleError(message: String, code: Int) {
        // Ein späteres ERROR_CLIENT nach unserem eigenen stop()/cancel() ist kein echter Fehler.
        if (code == ERROR_CLIENT && System.currentTimeMillis() - lastAbortAt < ABORT_GRACE_MS) {
            Log.i(LOG, "ERROR_CLIENT nach eigenem Stopp ignoriert")
            return
        }
        val silence = code == ERROR_SPEECH_TIMEOUT || code == ERROR_NO_MATCH
        endSession("Fehler code=$code ${errorName(code)}", null)
        when {
            stopping -> {
                // Loslassen/Senden: das bisher Gesagte senden, nicht verwerfen.
                if (committed.isNotBlank()) finishRecording(committed)
                else {
                    if (!silence) Log.e(LOG, "Fehler beim Beenden code=$code ${errorName(code)}: $message")
                    _state.value = if (silence) VoiceUiState.Idle else VoiceUiState.Error("", message)
                }
            }
            silence -> {
                // Pause: weiter zuhören, Text bleibt erhalten.
                silenceStreak++
                resumeAfterSession()
            }
            code !in FATAL_ERRORS && ++errorStreak <= MAX_ERROR_RETRIES -> {
                // Vorübergehend (Mikrofon belegt, Netz, Server): ein paar Mal erneut versuchen.
                publishLiveText(paused = true)
                scheduleRestart(delayMs = 500L * errorStreak)
            }
            else -> {
                // Echter Fehler: Text behalten, Hinweis zeigen; Senden bleibt möglich.
                Log.e(LOG, "Echter Fehler code=$code ${errorName(code)}: $message (Puffer ${committed.length} Zeichen bleibt erhalten)")
                _state.value = VoiceUiState.Error(committed, message)
            }
        }
    }

    /** Startet eine neue Aufnahme. Sprechpausen beenden sie nie (siehe Kommentar oben). */
    fun startRecording() {
        Log.i(LOG, "AUFNAHME START")
        sessionNo = 0
        session++
        stopping = false
        committed = ""
        currentPartial = ""
        silenceStreak = 0
        errorStreak = 0
        listening = true
        _state.value = VoiceUiState.Recording("")
        Log.i(LOG, "SITZUNG #${++sessionNo} START")
        controller.start()
    }

    fun pin() {
        _state.value = VoiceUiState.Pinned((_state.value as? VoiceUiState.Recording)?.partialText ?: "")
    }

    /** Bricht eine laufende Aufnahme ab (ohne Ergebnis) und geht zurück auf Idle. */
    fun cancelRecording() {
        if (isRecordingState()) Log.i(LOG, "AUFNAHME ENDE (abgebrochen)")
        session++
        stopping = true
        committed = ""
        currentPartial = ""
        listening = false
        lastAbortAt = System.currentTimeMillis()
        controller.cancel()
        _state.value = VoiceUiState.Idle
    }

    /** Gesicherten, nicht gesendeten Text wiederherstellen: Fehlerzustand mit "Erneut senden". */
    fun restoreUnsent(text: String) {
        _state.value = VoiceUiState.Error(text, "Nicht gesendet")
    }

    fun reportUnavailable() {
        _state.value = VoiceUiState.Error("", "Spracherkennung auf diesem Gerät nicht verfügbar")
    }

    // Loslassen/Senden. Läuft gerade keine Sitzung (Pause zwischen zwei Sitzungen), wird sofort
    // mit dem Puffer weitergemacht. Sonst ruft stop() das Ergebnis ab; manche Geräte liefern
    // danach nie onResults, deshalb fällt es nach kurzer Wartezeit auf Puffer + letzten Teiltext
    // zurück, damit das Gesagte nie verloren geht (siehe spec-v1.md Fehlerfall).
    fun stopAndSend() {
        if (!isRecordingState() || stopping) return
        stopping = true
        restartToken++
        if (!listening) {
            sendCollected()
            return
        }
        lastAbortAt = System.currentTimeMillis()
        controller.stop()
        viewModelScope.launch {
            delay(1500)
            if (isRecordingState()) {
                endSession("kein Ergebnis nach stop()", null)
                sendCollected()
            }
        }
    }

    private fun sendCollected() {
        if (committed.isNotBlank()) {
            finishRecording(committed)
        } else {
            Log.i(LOG, "AUFNAHME ENDE (leer, nichts gesendet)")
            _state.value = VoiceUiState.Idle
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
                    TodoChanges.changedOutsideApp(getApplication())
                    // Gesendet: gesicherter Text und "Nicht gesendet"-Hinweis sind erledigt.
                    UnsentRecording.clear(getApplication())
                    NotificationBuilder.cancelRecordUnsent(getApplication())
                    if (notifyResult) {
                        NotificationBuilder.postRecordResult(getApplication(), result.created.map { it.text }, result.skipped.size)
                    }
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
        Log.i(LOG, "AUFNAHME ENDE (gesendet), ${text.length} Zeichen")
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
