package com.twaldow.koe.ui.voice

import com.twaldow.koe.domain.model.VoiceResult

/** Zustandsautomat für den Hinzufügen-Button (spec-v1.md Abschnitt 4). */
sealed interface VoiceUiState {
    data object Idle : VoiceUiState
    /** [paused]: gerade Sprechpause, die Erkennung startet neu (Text bleibt erhalten). */
    data class Recording(val partialText: String, val paused: Boolean = false) : VoiceUiState
    /** Hochgeschoben: Aufnahme läuft weiter, Button ist in Senden/Abbrechen geteilt. */
    data class Pinned(val text: String) : VoiceUiState
    /** Ruft /voice-todos/correct auf, bevor die Bestätigung (oder das Senden) folgt. */
    data class Correcting(val text: String) : VoiceUiState
    /**
     * Nur wenn die Einstellung "Text nach Aufnahme bearbeiten" aktiv ist.
     * [originalText] ist gesetzt, wenn die Korrektur den Text verändert hat (zum Zurückholen).
     */
    data class Confirming(val text: String, val originalText: String? = null) : VoiceUiState
    data class Sending(val text: String) : VoiceUiState
    data class Result(val result: VoiceResult) : VoiceUiState
    /** Schlägt der Request fehl, bleibt das Transkript erhalten (spec: nie verloren gehen). */
    data class Error(val transcript: String, val message: String) : VoiceUiState
}
