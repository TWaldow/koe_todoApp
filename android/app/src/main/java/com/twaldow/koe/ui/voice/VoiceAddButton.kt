package com.twaldow.koe.ui.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import com.twaldow.koe.ui.common.WAVE_COUNT
import com.twaldow.koe.ui.common.WAVE_ROTATION_SECONDS
import com.twaldow.koe.ui.common.WavyShape
import com.twaldow.koe.ui.common.waveInSpec
import com.twaldow.koe.ui.common.waveOutSpec
import com.twaldow.koe.ui.common.wavesEnabled
import com.twaldow.koe.ui.common.wavyPath
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import com.twaldow.koe.ui.common.bubblySpec
import com.twaldow.koe.ui.common.effectsSpec
import com.twaldow.koe.ui.common.suckSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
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
    /** Fokus-Seite: Todos direkt für diesen Tag einplanen (sonst null). */
    plan: com.twaldow.koe.domain.model.PlanDay? = null,
    viewModel: VoiceRecordingViewModel = viewModel(),
) {
    val context = LocalContext.current
    val folderColor = parseColor(folderColorHex)
    val onColor = if (needsDarkText(folderColorHex)) Color.Black else Color.White
    val state by viewModel.state.collectAsState()

    LaunchedEffect(folderId) { viewModel.setFolderId(folderId) }
    LaunchedEffect(plan) { viewModel.setPlan(plan) }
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

    // Hochgeschoben-Versatz: gemeinsam für Button und Live-Text-Blase, damit die Blase beim
    // Hochschieben mitwandert und immer über dem Button bleibt (auch über den zwei Kreisen).
    val dragOffsetY = remember { Animatable(0f) }
    val bubbleModifier = Modifier.offset { IntOffset(0, dragOffsetY.value.roundToInt()) }

    Column(horizontalAlignment = Alignment.End) {
        when (val s = state) {
            is VoiceUiState.Recording -> TranscriptBubble(s.partialText.ifBlank { "Höre zu…" }, bubbleModifier)
            is VoiceUiState.Pinned -> TranscriptBubble(s.text.ifBlank { "Höre zu…" }, bubbleModifier)
            is VoiceUiState.Correcting -> TranscriptBubble("Korrigiere …", bubbleModifier)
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
                dragOffsetY = dragOffsetY,
                rmsLevel = viewModel.rmsLevel,
                onTap = onManualAdd,
                onHoldStart = {
                    if (!hasAudioPermission) {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        false
                    } else if (!viewModel.isAvailable) {
                        viewModel.reportUnavailable()
                        false
                    } else {
                        // continuous: Sprechpausen beenden die Aufnahme nicht (nur Button-Modus).
                        viewModel.startRecording(continuous = true)
                        true
                    }
                },
                onPin = { viewModel.pin() },
                onReleaseWithoutPin = { viewModel.stopAndSend() },
                onDiscard = { viewModel.cancelRecording() },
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
    dragOffsetY: Animatable<Float, AnimationVector1D>,
    rmsLevel: StateFlow<Float>,
    onTap: () -> Unit,
    onHoldStart: () -> Boolean,
    onPin: () -> Unit,
    onReleaseWithoutPin: () -> Unit,
    onDiscard: () -> Unit,
    onCancelPinned: () -> Unit,
    onSendPinned: () -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val pinThresholdPx = with(density) { 64.dp.toPx() }
    val splitGapPx = with(density) { 72.dp.toPx() }
    // Mülleimer-Ziel: ca. 2/3 der Strecke vom Button (unten rechts) zum linken Bildschirmrand.
    val trashTravelPx = with(density) { ((screenWidthDp - 56).coerceAtLeast(120).dp.toPx()) * 2f / 3f }
    val animScope = rememberCoroutineScope()

    // dragOffsetY: px, 0 (Ruheposition) bis -pinThresholdPx (Lock-Schwelle) - folgt beim Ziehen
    // 1:1 dem Finger (snapTo), federt danach zurück (animateTo). dragOffsetX: nach links bis zum
    // Mülleimer-Ziel. pinProgress: 0 = ein Kreis, 1 = voll aufgeteilt in Senden/Abbrechen
    // (federt mit Überschwingen über 1 hinaus - das gibt die "bubbly" Bewegung).
    val dragOffsetX = remember { Animatable(0f) }
    val pinProgress = remember { Animatable(0f) }
    val buttonScale = remember { Animatable(1f) }
    val trashPulse = remember { Animatable(0f) }
    var isPressed by remember { mutableStateOf(false) }
    var armed by remember { mutableStateOf(false) }
    var sucking by remember { mutableStateOf(false) }

    val isPinned = state is VoiceUiState.Pinned
    val isSending = state is VoiceUiState.Sending || state is VoiceUiState.Correcting
    val isFilled = state is VoiceUiState.Recording || isPinned || isSending
    val springSpec = spatialSpec<Float>()
    val bubbly = bubblySpec<Float>()
    val suck = suckSpec<Float>()
    val isRecordingShape = state is VoiceUiState.Recording
    // FAB-Morph: rund (56x56) -> leicht gestreckte Aufnahme-Form; beim Fixieren zurück zum Kreis,
    // aus dem sich Senden/Abbrechen teilen. Reine Darstellung, die Gestenlogik bleibt unberührt.
    val buttonWidth by animateDpAsState(if (isRecordingShape) 84.dp else 56.dp, spatialSpec(), label = "voiceButtonWidth")
    val buttonCorner by animateDpAsState(if (isRecordingShape) 22.dp else 28.dp, spatialSpec(), label = "voiceButtonCorner")
    val cornerPx = with(density) { buttonCorner.coerceAtLeast(0.dp).toPx() }
    val isRecording = state is VoiceUiState.Recording
    val wavesOn = wavesEnabled()
    val waveIn = waveInSpec<Float>()
    val waveOut = waveOutSpec<Float>()

    // Wellen-Rand (spec-v1.md §4 "Wellen-Rand"): waveGate blendet die Wellen ein/aus (0..1),
    // waveLevel ist der weich geglättete Pegel, wavePhase läuft nur, solange Wellen sichtbar sind.
    // Alles wird erst in Layer-/Draw-Blöcken gelesen - keine Recomposition pro Frame.
    val waveGate = remember { Animatable(0f) }
    val waveLevel = remember { Animatable(0f) }
    val wavePhase = remember { mutableFloatStateOf(0f) }
    val armedBoost = animateFloatAsState(if (armed) 1f else 0f, effectsSpec(), label = "waveArmedBoost")
    val minAmpPx = with(density) { 1.5.dp.toPx() }
    val maxAmpPx = with(density) { 4.5.dp.toPx() }

    LaunchedEffect(rmsLevel) {
        rmsLevel.collectLatest { rms ->
            // SpeechRecognizer liefert rmsdB etwa im Bereich -2..10 (siehe RecordActivity.LevelMeter).
            waveLevel.animateTo(((rms + 2f) / 12f).coerceIn(0f, 1f), spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow))
        }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { waveGate.value > 0.001f }.collectLatest { visible ->
            if (!visible) return@collectLatest
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    if (last != 0L) {
                        val dt = (now - last) / 1_000_000_000f
                        val speed = 2f * PI.toFloat() * WAVE_COUNT / WAVE_ROTATION_SECONDS * (1f + armedBoost.value)
                        wavePhase.floatValue += dt * speed
                    }
                    last = now
                }
            }
        }
    }
    fun waveAmplitudePx(): Float =
        waveGate.value * (minAmpPx + (maxAmpPx - minAmpPx) * waveLevel.value) * (1f + 0.6f * armedBoost.value)

    // Übergänge: Aufnahme -> Wellen ein; Fixieren: erst beruhigen, DANN bubbly teilen, danach
    // bekommt der Senden-Kreis die Wellen wieder; alles andere (Loslassen/Senden/Abbrechen/
    // Verwerfen): Wellen glätten sich zurück zum Kreis.
    LaunchedEffect(isPinned, isRecording, wavesOn) {
        if (isPinned) {
            waveGate.animateTo(0f, waveOut)
            launch { pinProgress.animateTo(1f, bubbly) }
            if (wavesOn) {
                delay(350)
                waveGate.animateTo(1f, waveIn)
            }
        } else {
            launch { pinProgress.animateTo(0f, bubbly) }
            val on = isRecording && wavesOn
            waveGate.animateTo(if (on) 1f else 0f, if (on) waveIn else waveOut)
        }
    }

    val showTrash = (isPressed && state is VoiceUiState.Recording) || sucking
    val trashVisible = remember { Animatable(0f) }
    LaunchedEffect(showTrash) {
        trashVisible.animateTo(if (showTrash) 1f else 0f, bubbly)
    }
    val trashScale by animateFloatAsState(if (armed) 1.4f else 1f, bubbly, label = "trashScale")
    val trashColor by animateColorAsState(
        if (armed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceVariant,
        effectsSpec(),
        label = "trashColor",
    )
    val trashIconColor = if (armed) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurfaceVariant

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = spatialSpec(),
        label = "voiceButtonPressScale",
    )

    val darkThemeNow = LocalKoeDarkTheme.current
    val fillColor = when {
        armed -> MaterialTheme.colorScheme.error
        isFilled -> folderColor
        else -> MaterialTheme.colorScheme.primaryContainer
    }

    Box(contentAlignment = Alignment.Center) {
        // Mülleimer-Ziel (nur beim Halten sichtbar, links).
        Box(
            modifier = Modifier
                .size(48.dp)
                .offset { IntOffset(-trashTravelPx.roundToInt(), 0) }
                .graphicsLayer {
                    val s = (0.4f + 0.6f * trashVisible.value) * trashScale * (1f + 0.25f * trashPulse.value)
                    scaleX = s
                    scaleY = s
                    alpha = trashVisible.value.coerceIn(0f, 1f)
                }
                .background(trashColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Delete, contentDescription = "Verwerfen", tint = trashIconColor)
        }

        // Abbrechen-Kreis: fährt beim Fixieren nach links raus (mit Überschwingen), beim
        // Entsperren zurück in den Hauptkreis (gemeinsame vertikale Position mit dragOffsetY).
        Box(
            modifier = Modifier
                .size(56.dp)
                .offset { IntOffset((-pinProgress.value * splitGapPx).roundToInt(), dragOffsetY.value.roundToInt()) }
                .graphicsLayer {
                    val s = (0.55f + 0.45f * pinProgress.value).coerceAtLeast(0f)
                    scaleX = s
                    scaleY = s
                    alpha = pinProgress.value.coerceIn(0f, 1f)
                }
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
        // statt flach auf der Fläche zu liegen (spec-v1.md §4 "Schwebender Look"). Beim Teilen
        // wird er kurz breiter/flacher (Squash), beim Verwerfen vom Mülleimer eingesaugt.
        Box(
            modifier = Modifier
                .size(width = buttonWidth, height = 56.dp)
                .offset { IntOffset(dragOffsetX.value.roundToInt(), dragOffsetY.value.roundToInt()) }
                .graphicsLayer {
                    val pulse = sin(PI.toFloat() * pinProgress.value.coerceIn(-0.5f, 1.5f))
                    val base = pressScale * buttonScale.value.coerceAtLeast(0f)
                    scaleX = base * (1f + 0.18f * pulse)
                    scaleY = base * (1f - 0.12f * pulse)
                }
                // Schatten wie floatingShadow, aber mit der aktuellen Wellenform (neue Shape pro
                // Layer-Update, damit sich der Schatten mitbewegt) - nur Layer-Phase, keine Recomposition.
                .graphicsLayer {
                    shadowElevation = 8.dp.toPx()
                    val shadowColor = if (darkThemeNow) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.18f)
                    ambientShadowColor = shadowColor
                    spotShadowColor = shadowColor
                    shape = WavyShape(cornerPx, waveAmplitudePx(), wavePhase.floatValue)
                    clip = false
                }
                .drawBehind {
                    drawPath(wavyPath(size, cornerPx, waveAmplitudePx(), wavePhase.floatValue), fillColor)
                }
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

                                    // Richtungswahl: die erste deutliche Richtung gewinnt, die andere
                                    // Geste ist danach gesperrt. 0 = offen, 1 = hoch (fixieren),
                                    // 2 = links (verwerfen), 3 = nach unten (ignoriert).
                                    var mode = 0
                                    val decideSlopPx = viewConfiguration.touchSlop * 1.5f
                                    var pinned = false
                                    var totalDragX = 0f
                                    var totalDragY = 0f
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            if (!pinned) {
                                                if (mode == 2 && armed) {
                                                    onDiscard()
                                                    animScope.launch {
                                                        sucking = true
                                                        launch {
                                                            trashPulse.animateTo(1f, tween(140))
                                                            trashPulse.animateTo(0f, bubbly)
                                                        }
                                                        buttonScale.animateTo(0f, suck)
                                                        dragOffsetX.snapTo(0f)
                                                        dragOffsetY.snapTo(0f)
                                                        sucking = false
                                                        armed = false
                                                        buttonScale.animateTo(1f, bubbly)
                                                    }
                                                } else {
                                                    onReleaseWithoutPin()
                                                    armed = false
                                                    animScope.launch { dragOffsetY.animateTo(0f, springSpec) }
                                                    animScope.launch { dragOffsetX.animateTo(0f, springSpec) }
                                                }
                                            }
                                            break
                                        }
                                        val delta = change.positionChange()
                                        totalDragX += delta.x
                                        totalDragY += delta.y
                                        change.consume()
                                        if (mode == 0 && max(abs(totalDragX), abs(totalDragY)) > decideSlopPx) {
                                            mode = when {
                                                abs(totalDragX) > abs(totalDragY) -> if (totalDragX < 0f) 2 else 3
                                                totalDragY < 0f -> 1
                                                else -> 3
                                            }
                                        }
                                        // snapTo ist eine normale suspend fun, die der restricted
                                        // Coroutine-Scope von awaitPointerEvent() nicht direkt
                                        // aufrufen darf - deshalb über eine eigene Coroutine.
                                        if (mode == 2) {
                                            val clampedX = totalDragX.coerceIn(-trashTravelPx, 0f)
                                            animScope.launch { dragOffsetX.snapTo(clampedX) }
                                            val nowArmed = clampedX <= -trashTravelPx * 0.9f
                                            if (nowArmed != armed) {
                                                armed = nowArmed
                                                if (nowArmed) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        } else if (mode == 1 && !pinned) {
                                            val clamped = totalDragY.coerceIn(-pinThresholdPx, 0f)
                                            animScope.launch { dragOffsetY.snapTo(clamped) }
                                            if (totalDragY < -pinThresholdPx) {
                                                pinned = true
                                                onPin()
                                                animScope.launch { dragOffsetY.snapTo(-pinThresholdPx) }
                                            }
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
                    imageVector = if (armed) Icons.Filled.Delete else Icons.Filled.Add,
                    contentDescription = "Todo anlegen (tippen) oder aufnehmen (halten)",
                    tint = if (armed) MaterialTheme.colorScheme.onError else if (isFilled) onColor else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.graphicsLayer { alpha = (1f - pinProgress.value).coerceIn(0f, 1f) },
                )
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Senden",
                    tint = onColor,
                    modifier = Modifier.graphicsLayer { alpha = pinProgress.value.coerceIn(0f, 1f) },
                )
            }
        }
    }
}

@Composable
private fun TranscriptBubble(text: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier.padding(bottom = 8.dp).widthIn(max = 260.dp)) {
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
