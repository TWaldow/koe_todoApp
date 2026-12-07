package com.twaldow.koe.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.twaldow.koe.data.repository.VoiceRepository
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.util.needsDarkText
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private fun parseColor(hex: String): Color = Color(android.graphics.Color.parseColor(hex))

/**
 * Hinzufügen-Button: Tippen -> manuelles Formular, gedrückt halten -> Aufnahme, Loslassen ->
 * senden, Hochschieben -> fixieren (zwei Kreise: Senden/Abbrechen). Siehe spec-v1.md Abschnitt 4.
 *
 * Entscheidung: Mikrofon-Berechtigung wird beim ersten Halten angefragt; wird sie gerade erst
 * erteilt, muss der Nutzer einmal erneut gedrückt halten (kein Auto-Start mitten im
 * Berechtigungsdialog) - für v1 bewusst einfach gehalten.
 */
@Composable
fun VoiceAddButton(
    folderId: Int?,
    folderColorHex: String,
    onManualAdd: () -> Unit,
    onCreated: () -> Unit,
    voiceRepository: VoiceRepository = VoiceRepository(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folderColor = parseColor(folderColorHex)
    val onColor = if (needsDarkText(folderColorHex)) Color.Black else Color.White

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
    }

    var state by remember { mutableStateOf<VoiceUiState>(VoiceUiState.Idle) }
    // Letztes onPartialResults, unabhängig vom aktuellen State - Absicherung für stopAndSend().
    var lastPartialText by remember { mutableStateOf("") }

    fun sendTranscript(text: String) {
        state = VoiceUiState.Sending(text)
        scope.launch {
            try {
                val result = voiceRepository.send(text = text, folderId = folderId)
                if (result.question != null) {
                    // question-Rückfrage ist im Backend noch nicht implementiert (TODO in voice.py);
                    // wir zeigen sie trotzdem an, statt sie zu verschlucken.
                    state = VoiceUiState.Error(text, "Rückfrage: ${result.question}")
                } else {
                    state = VoiceUiState.Result(result)
                    onCreated()
                }
            } catch (e: java.io.IOException) {
                state = VoiceUiState.Error(text, "${e.message ?: e.toString()} – Ist Tailscale aktiv?")
            } catch (e: Exception) {
                state = VoiceUiState.Error(text, e.message ?: e.toString())
            }
        }
    }

    // Nur wenn die Einstellung "Text nach Aufnahme bearbeiten" aktiv ist, wird der Text statt
    // sofort zu senden erst zur Bestätigung angezeigt (VoiceUiState.Confirming).
    fun showConfirmationOrSend(text: String, originalText: String?) {
        if (VoiceSettings.isEditAfterRecordingEnabled(context)) {
            state = VoiceUiState.Confirming(text, originalText)
        } else {
            sendTranscript(text)
        }
    }

    // Vor der Bestätigung korrigiert Haiku Spracherkennungsfehler im Transkript (siehe
    // spec-v1.md Abschnitt 3 "/voice-todos/correct"). Schlägt der Call fehl, bleibt das
    // Originaltranskript erhalten (Error-Zustand wie bisher, nie verloren).
    fun finishRecording(text: String) {
        state = VoiceUiState.Correcting(text)
        scope.launch {
            try {
                val result = voiceRepository.correct(text = text, folderId = folderId)
                showConfirmationOrSend(result.correctedText, if (result.changed) text else null)
            } catch (e: java.io.IOException) {
                state = VoiceUiState.Error(text, "${e.message ?: e.toString()} – Ist Tailscale aktiv?")
            } catch (e: Exception) {
                state = VoiceUiState.Error(text, e.message ?: e.toString())
            }
        }
    }

    val controller = remember {
        SpeechRecognizerController(
            context = context,
            onPartialResult = { text ->
                lastPartialText = text
                state = when (val s = state) {
                    is VoiceUiState.Recording -> VoiceUiState.Recording(text)
                    is VoiceUiState.Pinned -> VoiceUiState.Pinned(text)
                    else -> s
                }
            },
            onFinalResult = { text ->
                if (state is VoiceUiState.Recording || state is VoiceUiState.Pinned) {
                    finishRecording(text)
                }
            },
            onError = { message ->
                val partial = when (val s = state) {
                    is VoiceUiState.Recording -> s.partialText
                    is VoiceUiState.Pinned -> s.text
                    else -> null
                }
                state = if (!partial.isNullOrBlank()) VoiceUiState.Error(partial, message) else VoiceUiState.Idle
            },
        )
    }
    DisposableEffect(Unit) { onDispose { controller.destroy() } }

    // Loslassen/Senden ruft stop() auf, aber manche Geräte liefern danach nie onResults. Als
    // Absicherung fällt stopAndSend() nach kurzer Wartezeit auf lastPartialText zurück, damit
    // das Gesagte nie verloren geht (siehe spec-v1.md Fehlerfall).
    fun stopAndSend() {
        controller.stop()
        scope.launch {
            delay(1500)
            if (state is VoiceUiState.Recording || state is VoiceUiState.Pinned) {
                finishRecording(lastPartialText)
            }
        }
    }

    Column(horizontalAlignment = Alignment.End) {
        when (val s = state) {
            is VoiceUiState.Recording -> TranscriptBubble(s.partialText.ifBlank { "Höre zu…" })
            is VoiceUiState.Pinned -> TranscriptBubble(s.text.ifBlank { "Höre zu…" })
            is VoiceUiState.Correcting -> TranscriptBubble("Korrigiere …")
            is VoiceUiState.Error -> ErrorCard(
                message = s.message,
                transcript = s.transcript,
                onRetry = { sendTranscript(s.transcript) },
                onDismiss = { state = VoiceUiState.Idle },
            )
            is VoiceUiState.Confirming -> ConfirmCard(
                initialText = s.text,
                originalText = s.originalText,
                onSend = { editedText -> sendTranscript(editedText) },
                onCancel = { state = VoiceUiState.Idle },
            )
            else -> {}
        }

        // Confirming hat keinen Button (Bestätigungskarte ersetzt ihn); alle anderen Zustände
        // teilen sich EINEN Composable-Aufruf (VoiceButtonCluster), damit die laufende Geste
        // (der Finger ist ja noch unten) nicht durch einen Node-Wechsel abgebrochen wird - siehe
        // Kommentar dort.
        if (state !is VoiceUiState.Confirming) {
            VoiceButtonCluster(
                state = state,
                folderColor = folderColor,
                onColor = onColor,
                onTap = onManualAdd,
                onHoldStart = {
                    if (!hasAudioPermission) {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        false
                    } else if (!controller.isAvailable) {
                        state = VoiceUiState.Error("", "Spracherkennung auf diesem Gerät nicht verfügbar")
                        false
                    } else {
                        lastPartialText = ""
                        state = VoiceUiState.Recording("")
                        controller.start()
                        true
                    }
                },
                onPin = { state = VoiceUiState.Pinned((state as? VoiceUiState.Recording)?.partialText ?: "") },
                onReleaseWithoutPin = { stopAndSend() },
                onCancelPinned = {
                    controller.cancel()
                    state = VoiceUiState.Idle
                },
                onSendPinned = { stopAndSend() },
            )
        }

        (state as? VoiceUiState.Result)?.let { result ->
            VoiceResultDialog(result = result.result, onDismiss = { state = VoiceUiState.Idle })
        }
    }
}

/**
 * Vereint Hinzufügen-/Senden-Kreis und Abbrechen-Kreis in EINEM Composable (siehe Aufrufer),
 * damit die Press-Hold-Drag-Geste über Idle→Recording→Pinned→Sending hinweg an derselben
 * Node bleibt. Die eigentliche Gestenerkennung (Tippen vs. Halten vs. Hochziehen-zum-Fixieren)
 * ist unverändert aus PressToRecordButton übernommen - [dragOffsetY]/[pinProgress]/[isPressed]
 * sind reine Darstellung und ändern keine der bestehenden Entscheidungen (onTap/onHoldStart/
 * onPin/onReleaseWithoutPin werden exakt wie bisher und an denselben Stellen aufgerufen).
 */
@Composable
private fun VoiceButtonCluster(
    state: VoiceUiState,
    folderColor: Color,
    onColor: Color,
    onTap: () -> Unit,
    onHoldStart: () -> Boolean,
    onPin: () -> Unit,
    onReleaseWithoutPin: () -> Unit,
    onCancelPinned: () -> Unit,
    onSendPinned: () -> Unit,
) {
    val density = LocalDensity.current
    val pinThresholdPx = with(density) { 64.dp.toPx() }
    val splitGapPx = with(density) { 72.dp.toPx() }
    val animScope = rememberCoroutineScope()

    // dragOffsetY: px, 0 (Ruheposition) bis -pinThresholdPx (Lock-Schwelle) - folgt beim Ziehen
    // 1:1 dem Finger (snapTo), federt danach zurück (animateTo). pinProgress: 0 = ein Kreis,
    // 1 = voll aufgeteilt in Senden/Abbrechen.
    val dragOffsetY = remember { Animatable(0f) }
    val pinProgress = remember { Animatable(0f) }
    var isPressed by remember { mutableStateOf(false) }

    val isPinned = state is VoiceUiState.Pinned
    val isSending = state is VoiceUiState.Sending || state is VoiceUiState.Correcting
    val isFilled = state is VoiceUiState.Recording || isPinned || isSending
    val springSpec = spring<Float>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)

    LaunchedEffect(isPinned) {
        pinProgress.animateTo(if (isPinned) 1f else 0f, springSpec)
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "voiceButtonPressScale",
    )

    Box(contentAlignment = Alignment.Center) {
        // Abbrechen-Kreis: fährt beim Fixieren nach links raus, beim Entsperren zurück in den
        // Hauptkreis (gemeinsame vertikale Position mit dragOffsetY).
        Box(
            modifier = Modifier
                .size(56.dp)
                .offset { IntOffset((-pinProgress.value * splitGapPx).roundToInt(), dragOffsetY.value.roundToInt()) }
                .graphicsLayer { alpha = pinProgress.value }
                .border(width = 2.dp, color = folderColor, shape = CircleShape)
                .then(
                    if (isPinned) {
                        Modifier.clickable {
                            animScope.launch { dragOffsetY.animateTo(0f, springSpec) }
                            onCancelPinned()
                        }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Abbrechen", tint = folderColor)
        }

        // Hauptkreis: Hinzufügen-Button, der beim Hochschieben nach oben folgt und am Lock-Punkt
        // zum "Senden"-Kreis wird (Icon crossfaded Add -> Check).
        Box(
            modifier = Modifier
                .size(56.dp)
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                .background(if (isFilled) folderColor else MaterialTheme.colorScheme.primaryContainer, CircleShape)
                .then(
                    if (isPinned) {
                        Modifier.clickable {
                            animScope.launch { dragOffsetY.animateTo(0f, springSpec) }
                            onSendPinned()
                        }
                    } else {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                isPressed = true
                                try {
                                    val longPressMillis = viewConfiguration.longPressTimeoutMillis
                                    val upBeforeLongPress = withTimeoutOrNull(longPressMillis) { waitForUpOrCancellation() }
                                    if (upBeforeLongPress != null) {
                                        onTap()
                                        return@awaitEachGesture
                                    }
                                    val started = onHoldStart()
                                    if (!started) return@awaitEachGesture

                                    var pinned = false
                                    var totalDragY = 0f
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            if (!pinned) {
                                                onReleaseWithoutPin()
                                                animScope.launch { dragOffsetY.animateTo(0f, springSpec) }
                                            }
                                            break
                                        }
                                        totalDragY += change.positionChange().y
                                        change.consume()
                                        // snapTo ist eine normale suspend fun, die der restricted
                                        // Coroutine-Scope von awaitPointerEvent() nicht direkt
                                        // aufrufen darf - deshalb über eine eigene Coroutine.
                                        if (!pinned) {
                                            val clamped = totalDragY.coerceIn(-pinThresholdPx, 0f)
                                            animScope.launch { dragOffsetY.snapTo(clamped) }
                                        }
                                        if (!pinned && totalDragY < -pinThresholdPx) {
                                            pinned = true
                                            onPin()
                                            animScope.launch { dragOffsetY.snapTo(-pinThresholdPx) }
                                        }
                                    }
                                } finally {
                                    isPressed = false
                                }
                            }
                        }
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isSending) {
                CircularProgressIndicator(color = onColor, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Todo anlegen (tippen) oder aufnehmen (halten)",
                    tint = if (isFilled) onColor else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.graphicsLayer { alpha = 1f - pinProgress.value },
                )
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Senden",
                    tint = onColor,
                    modifier = Modifier.graphicsLayer { alpha = pinProgress.value },
                )
            }
        }
    }
}

@Composable
private fun TranscriptBubble(text: String) {
    Card(modifier = Modifier.padding(bottom = 8.dp).widthIn(max = 260.dp)) {
        Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ConfirmCard(
    initialText: String,
    originalText: String?,
    onSend: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    Card(modifier = Modifier.padding(bottom = 8.dp).widthIn(max = 280.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Erkannter Text") },
            )
            if (originalText != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Erkannt: „$originalText“",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { text = originalText }) { Text("Übernehmen") }
                }
            }
            Row {
                TextButton(onClick = onCancel) { Text("Abbrechen") }
                TextButton(onClick = { onSend(text) }, enabled = text.isNotBlank()) { Text("Abschicken") }
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, transcript: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Card(modifier = Modifier.padding(bottom = 8.dp).widthIn(max = 280.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            if (transcript.isNotBlank()) {
                Text("„$transcript“", style = MaterialTheme.typography.bodyMedium)
            }
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Row {
                TextButton(onClick = onDismiss) { Text("Verwerfen") }
                if (transcript.isNotBlank()) {
                    TextButton(onClick = onRetry) { Text("Erneut senden") }
                }
            }
        }
    }
}

@Composable
private fun VoiceResultDialog(result: com.twaldow.koe.domain.model.VoiceResult, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sprach-Todos") },
        text = {
            Column {
                if (result.created.isEmpty() && result.skipped.isEmpty()) {
                    Text("Nichts erkannt.")
                }
                result.createdFolders.forEach { folder -> Text("📁 Ordner „${folder.name}“ angelegt") }
                result.created.forEach { todo -> Text("✓ ${todo.text}") }
                result.skipped.forEach { skipped ->
                    Text("– ${skipped.text} (${skipped.reason})", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        },
    )
}
