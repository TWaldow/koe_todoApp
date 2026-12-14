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
import com.twaldow.koe.ui.common.KoeLoadingIndicator
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.twaldow.koe.ui.common.spatialSpec
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.twaldow.koe.ui.common.floatingShadow
import com.twaldow.koe.ui.theme.LocalKoeDarkTheme
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.viewmodel.VoiceRecordingViewModel
import kotlin.math.roundToInt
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
    viewModel: VoiceRecordingViewModel = viewModel(),
) {
    val context = LocalContext.current
    val folderColor = parseColor(folderColorHex)
    val onColor = if (needsDarkText(folderColorHex)) Color.Black else Color.White
    val state by viewModel.state.collectAsState()

    LaunchedEffect(folderId) { viewModel.setFolderId(folderId) }
    // Aufnahme-/Korrektur-/Sende-Logik lebt im gemeinsamen VoiceRecordingViewModel (siehe dort),
    // damit der Hinzufügen-Button und der Aufnahme-Screen (Widget/App-Shortcut) denselben Ablauf
    // durchlaufen. onCreated() wird hier ausgelöst, statt im ViewModel, damit dieses keine
    // UI-Callback-Referenz halten muss.
    LaunchedEffect(state) {
        if (state is VoiceUiState.Result) onCreated()
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
    }

    Column(horizontalAlignment = Alignment.End) {
        when (val s = state) {
            is VoiceUiState.Recording -> TranscriptBubble(s.partialText.ifBlank { "Höre zu…" })
            is VoiceUiState.Pinned -> TranscriptBubble(s.text.ifBlank { "Höre zu…" })
            is VoiceUiState.Correcting -> TranscriptBubble("Korrigiere …")
            is VoiceUiState.Error -> ErrorCard(
                message = s.message,
                transcript = s.transcript,
                onRetry = { viewModel.retry(s.transcript) },
                onDismiss = { viewModel.dismiss() },
            )
            is VoiceUiState.Confirming -> ConfirmCard(
                initialText = s.text,
                originalText = s.originalText,
                onSend = { editedText -> viewModel.confirmSend(editedText) },
                onCancel = { viewModel.dismiss() },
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
                    } else if (!viewModel.isAvailable) {
                        viewModel.reportUnavailable()
                        false
                    } else {
                        viewModel.startRecording()
                        true
                    }
                },
                onPin = { viewModel.pin() },
                onReleaseWithoutPin = { viewModel.stopAndSend() },
                onCancelPinned = { viewModel.cancelRecording() },
                onSendPinned = { viewModel.stopAndSend() },
            )
        }

        (state as? VoiceUiState.Result)?.let { result ->
            VoiceResultDialog(result = result.result, onDismiss = { viewModel.dismiss() })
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
    // Expressive Spatial-Spring des Themes, bei "Animationen entfernen" ein kurzer Tween (ui/common/Motion.kt).
    val springSpec = spatialSpec<Float>()
    val isRecordingShape = state is VoiceUiState.Recording
    // FAB-Morph: rund (56x56) -> leicht gestreckte Aufnahme-Form; beim Fixieren zurück zum Kreis,
    // aus dem sich Senden/Abbrechen teilen. Reine Darstellung, die Gestenlogik bleibt unberührt.
    val buttonWidth by animateDpAsState(if (isRecordingShape) 84.dp else 56.dp, spatialSpec(), label = "voiceButtonWidth")
    val buttonCorner by animateDpAsState(if (isRecordingShape) 22.dp else 28.dp, spatialSpec(), label = "voiceButtonCorner")
    val buttonShape = RoundedCornerShape(buttonCorner.coerceAtLeast(0.dp))

    LaunchedEffect(isPinned) {
        pinProgress.animateTo(if (isPinned) 1f else 0f, springSpec)
    }

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spatialSpec(),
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
        // zum "Senden"-Kreis wird (Icon crossfaded Add -> Check). Schwebt mit weichem Schatten
        // statt flach auf der Fläche zu liegen (spec-v1.md §4 "Schwebender Look").
        Box(
            modifier = Modifier
                .size(width = buttonWidth, height = 56.dp)
                .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
                .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                .floatingShadow(shape = buttonShape, elevation = 8.dp, darkTheme = LocalKoeDarkTheme.current)
                .background(if (isFilled) folderColor else MaterialTheme.colorScheme.primaryContainer, buttonShape)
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
                // Expressive Ladeanzeige (morphende Form) statt Standard-Spinner, spec-v1.md §4 "Motion".
                KoeLoadingIndicator(color = onColor, size = 32.dp)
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
                result.createdSummary?.let { Text(it) }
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
