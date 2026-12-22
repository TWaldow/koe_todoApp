package com.twaldow.koe.ui.voice

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.viewModels
import com.twaldow.koe.notifications.NotificationBuilder
import com.twaldow.koe.util.UnsentRecording
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.twaldow.koe.ui.common.KoeLoadingIndicator

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.twaldow.koe.MainActivity
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.WidgetGlassStyle
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.domain.model.VoiceResult
import com.twaldow.koe.ui.common.floatingShadow
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.ui.theme.LocalKoeDarkTheme
import com.twaldow.koe.viewmodel.VoiceRecordingViewModel
import kotlinx.coroutines.delay

/**
 * Transparenter Aufnahme-Screen für Widget und App-Shortcut (spec-v1.md Abschnitt 4
 * "Aufnahme-Widget"): startet beim Öffnen sofort die Aufnahme, immer im Ordner "Allgemein"
 * (folderId = null - das Backend ordnet dann wie gewohnt dorthin zu). Eigener Task, nicht in
 * den Recents (siehe AndroidManifest.xml: excludeFromRecents, taskAffinity, singleInstance).
 * Die Aufnahme-/Korrektur-/Sende-Logik selbst kommt unverändert aus [VoiceRecordingViewModel]
 * - derselbe Ablauf wie beim Hinzufügen-Button in der App, keine Duplikation.
 */
class RecordActivity : ComponentActivity() {
    companion object {
        /** Glas-Design der Widget-Instanz, die den Screen geöffnet hat (Name von WidgetGlassStyle). */
        const val EXTRA_GLASS_STYLE = "glass_style"

        /** Ordner, in den aufgenommen wird (gesetzt von der "Planen"-Benachrichtigung). */
        const val EXTRA_FOLDER_ID = "folder_id"

        /** "today" | "tomorrow": angelegte Todos direkt einplanen (Planen-Benachrichtigung). */
        const val EXTRA_PLAN = "plan"

        /** Gesicherten, nicht gesendeten Text wiederherstellen ("Nicht gesendet"-Benachrichtigung). */
        const val EXTRA_RESTORE = "restore"
    }

    private val voiceViewModel: VoiceRecordingViewModel by viewModels()

    /** Wurde der Screen über dem gesperrten Gerät gestartet (Kachel, Widget, Shortcut, ...)? */
    var startedLocked = false
        private set

    /** Bewusst beendet (Senden fertig, Verwerfen, Abbrechen): dann nichts sichern. */
    private var closing = false

    fun closeScreen() {
        closing = true
        UnsentRecording.clear(this)
        NotificationBuilder.cancelRecordUnsent(this)
        finish()
    }

    override fun onStart() {
        super.onStart()
        NotificationBuilder.cancelRecordUnsent(this)
    }

    // Verlässt der Nutzer den Screen, ohne dass gesendet oder verworfen wurde (Bildschirm aus,
    // Home, System beendet die Activity): Text lokal sichern und "Nicht gesendet" melden.
    override fun onStop() {
        super.onStop()
        if (closing) return
        voiceViewModel.unsentText()?.let { text ->
            UnsentRecording.save(this, text)
            NotificationBuilder.postRecordUnsent(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ProfileStore.token() == null) {
            // Kein Profil-Code (z. B. alter Shortcut/Widget): zum Einstieg in die App.
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        startedLocked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        voiceViewModel.setNotifyResult(startedLocked)

        // Hintergrund (Homescreen/App dahinter) abdunkeln, ab Android 12 zusätzlich
        // weichgezeichnet (spec: Design "Glass"). Fällt das Gerät durch, bleibt nur die
        // Abdunkelung - kein Fehler, nur weniger Effekt.
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0.5f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && WidgetSettings.isBackgroundBlurEnabled(this)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = 48 }
        }

        val initialDarkTheme = ThemeSettings.isDarkThemeBlocking(this)
        val initialTheme = ThemeSettings.selectedThemeBlocking(this)
        setContent {
            KoeTheme(theme = initialTheme, darkTheme = initialDarkTheme) {
                RecordScreen(viewModel = voiceViewModel, onClose = { closeScreen() })
            }
        }
    }
}

private enum class MicPermissionState { Unknown, Granted, Denied, PermanentlyDenied }

private fun checkMicPermission(context: Context): MicPermissionState =
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
        MicPermissionState.Granted
    } else {
        MicPermissionState.Unknown
    }

@Composable
private fun RecordScreen(
    viewModel: VoiceRecordingViewModel = viewModel(),
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as Activity
    val state by viewModel.state.collectAsState()
    val rmsLevel by viewModel.rmsLevel.collectAsState()
    var permissionState by remember { mutableStateOf(checkMicPermission(context)) }
    var showCancelConfirm by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionState = when {
            granted -> MicPermissionState.Granted
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO) ->
                MicPermissionState.Denied
            else -> MicPermissionState.PermanentlyDenied
        }
    }

    LaunchedEffect(Unit) {
        // Ohne Extra "Allgemein" (null); die Planen-Benachrichtigung übergibt den gewählten Ordner.
        val requested = activity.intent.getIntExtra(RecordActivity.EXTRA_FOLDER_ID, -1)
        viewModel.setFolderId(requested.takeIf { it >= 0 })
        viewModel.setPlan(com.twaldow.koe.domain.model.PlanDay.fromKey(activity.intent.getStringExtra(RecordActivity.EXTRA_PLAN)))
        val saved = if (activity.intent.getBooleanExtra(RecordActivity.EXTRA_RESTORE, false)) UnsentRecording.load(context) else null
        if (saved != null) {
            // Gesicherter Text aus einer früheren Aufnahme: nicht neu aufnehmen, "Erneut senden" anbieten.
            if (state is VoiceUiState.Idle) viewModel.restoreUnsent(saved)
        } else if (permissionState == MicPermissionState.Granted) {
            if (viewModel.isAvailable) viewModel.startRecording() else viewModel.reportUnavailable()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Kurzes Ergebnis anzeigen, dann automatisch schließen (spec: "schließt sich nach ca. 2 s").
    LaunchedEffect(state) {
        if (state is VoiceUiState.Result) {
            delay(2000)
            onClose()
        }
    }

    fun hasUnsentText(): Boolean = when (val s = state) {
        is VoiceUiState.Recording -> s.partialText.isNotBlank()
        is VoiceUiState.Pinned -> s.text.isNotBlank()
        is VoiceUiState.Confirming -> true
        is VoiceUiState.Error -> s.transcript.isNotBlank()
        else -> false
    }

    fun requestClose() {
        if (hasUnsentText()) {
            showCancelConfirm = true
        } else {
            viewModel.cancelRecording()
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { requestClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        GlassCard(
            modifier = Modifier
                .padding(bottom = 48.dp)
                .navigationBarsPadding()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    // Tippen auf die Karte selbst soll nicht den Screen schließen.
                },
        ) {
            when (permissionState) {
                MicPermissionState.Denied -> PermissionBody(
                    message = "Ohne Mikrofon-Berechtigung keine Aufnahme möglich.",
                    buttonLabel = "Erlauben",
                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                )
                MicPermissionState.PermanentlyDenied -> PermissionBody(
                    message = "Die Mikrofon-Berechtigung wurde dauerhaft abgelehnt.",
                    // Gesperrt kein Button: die System-Einstellungen würden zum Entsperren zwingen.
                    buttonLabel = if ((activity as RecordActivity).startedLocked) null else "Einstellungen öffnen",
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                        )
                    },
                )
                else -> RecordingBody(
                    state = state,
                    rmsLevel = rmsLevel,
                    onSend = { viewModel.stopAndSend() },
                    onCancel = { viewModel.cancelRecording(); onClose() },
                    onRetry = { s -> viewModel.retry(s) },
                    onDismiss = { onClose() },
                    onConfirmSend = { text -> viewModel.confirmSend(text) },
                    onConfirmCancel = { onClose() },
                )
            }
        }
    }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text("Aufnahme abbrechen?") },
            text = { Text("Das Gesagte geht dabei verloren.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.cancelRecording()
                    onClose()
                }) { Text("Abbrechen") }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) { Text("Weiter") }
            },
        )
    }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Dieselbe Glas-Variante wie die Widgets (spec-v1.md §4 "Aufnahme-Screen"), unabhängig
    // vom App-Theme - siehe WidgetSettings.glassStyle. Einfarbig, kein Verlauf, kein Rand
    // (Stroke) mehr - schwebt stattdessen mit weichem Schatten wie der Rest der App (siehe
    // spec-v1.md §4 "Schwebender Look"). Dieselben Alpha-Werte wie widget_glass_white.xml /
    // widget_glass_black.xml.
    val context = LocalContext.current
    val isBlackGlass = remember {
        // Design der Widget-Instanz, über die der Screen geöffnet wurde (Intent-Extra); sonst
        // (App-Shortcut) das Standard-Design.
        val fromWidget = (context as? Activity)?.intent?.getStringExtra(RecordActivity.EXTRA_GLASS_STYLE)
        val style = WidgetGlassStyle.entries.firstOrNull { it.name == fromWidget }
            ?: WidgetSettings.defaultGlassStyle(context)
        style == WidgetGlassStyle.BLACK
    }
    // Alle Texte/Icons/Pegel richten sich nach der Glas-Variante, nicht nach dem App-Theme
    // (sonst dunkler Text auf Schwarzem Glas): eigenes ColorScheme + Inhaltsfarbe für den Karteninhalt.
    val theme = remember { ThemeSettings.selectedThemeBlocking(context) }
    val roles = if (isBlackGlass) theme.dark else theme.light
    fun hex(h: String) = Color(android.graphics.Color.parseColor(h))
    val base = MaterialTheme.colorScheme
    val glassScheme = if (isBlackGlass) {
        base.copy(
            onSurface = Color.White, onBackground = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.72f),
            surfaceVariant = Color.White.copy(alpha = 0.18f),
            primary = hex(roles.accent), onPrimary = hex(roles.onAccent),
            error = hex(roles.error), onError = hex(roles.onError),
            outline = Color.White.copy(alpha = 0.5f),
        )
    } else {
        base.copy(
            onSurface = hex(roles.onSurface), onBackground = hex(roles.onSurface),
            onSurfaceVariant = hex(roles.onSurfaceVariant),
            surfaceVariant = hex(roles.surfaceVariant),
            primary = hex(roles.accent), onPrimary = hex(roles.onAccent),
            error = hex(roles.error), onError = hex(roles.onError),
            outline = hex(roles.onSurfaceVariant).copy(alpha = 0.5f),
        )
    }
    val glassColor = if (isBlackGlass) Color.Black.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.90f)
    val cardShape = RoundedCornerShape(28.dp)
    Box(
        modifier = modifier
            .widthIn(max = 320.dp)
            .floatingShadow(shape = cardShape, elevation = 10.dp, darkTheme = LocalKoeDarkTheme.current)
            .clip(cardShape)
            .background(glassColor)
            .padding(20.dp),
    ) {
        MaterialTheme(colorScheme = glassScheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            CompositionLocalProvider(LocalContentColor provides glassScheme.onSurface) { content() }
        }
    }
}

@Composable
private fun RecordingBody(
    state: VoiceUiState,
    rmsLevel: Float,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onRetry: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmSend: (String) -> Unit,
    onConfirmCancel: () -> Unit,
) {
    when (state) {
        is VoiceUiState.Recording -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.partialText.ifBlank { "Höre zu…" },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            if (state.paused && state.partialText.isNotBlank()) {
                Text(
                    "Ich höre weiter zu …",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            LevelMeter(rmsLevel)
            Row(modifier = Modifier.padding(top = 20.dp).fillMaxWidth()) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Abbrechen") }
                Button(
                    onClick = onSend,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Text("Senden") }
            }
        }
        is VoiceUiState.Pinned -> RecordingBody(
            VoiceUiState.Recording(state.text), rmsLevel, onSend, onCancel, onRetry, onDismiss, onConfirmSend, onConfirmCancel,
        )
        is VoiceUiState.Correcting -> LoadingBody("Korrigiere …")
        is VoiceUiState.Sending -> LoadingBody("Sende …")
        is VoiceUiState.Confirming -> Column {
            var text by remember(state.text) { mutableStateOf(state.text) }
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Erkannter Text") })
            if (state.originalText != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Erkannt: „${state.originalText}“",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { text = state.originalText }) { Text("Übernehmen") }
                }
            }
            Row(modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onConfirmCancel) { Text("Abbrechen") }
                TextButton(onClick = { onConfirmSend(text) }, enabled = text.isNotBlank()) { Text("Abschicken") }
            }
        }
        is VoiceUiState.Error -> Column {
            if (state.transcript.isNotBlank()) {
                Text("„${state.transcript}“", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                state.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(modifier = Modifier.padding(top = 8.dp)) {
                TextButton(onClick = onDismiss) { Text("Verwerfen") }
                if (state.transcript.isNotBlank()) {
                    TextButton(onClick = { onRetry(state.transcript) }) { Text("Erneut senden") }
                }
            }
        }
        is VoiceUiState.Result -> ResultBody(state.result)
        VoiceUiState.Idle -> LoadingBody("Starte …")
    }
}

@Composable
private fun LoadingBody(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        KoeLoadingIndicator(modifier = Modifier.padding(end = 12.dp), size = 32.dp)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ResultBody(result: VoiceResult) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val count = result.created.size
        Text(
            when {
                count == 0 && result.skipped.isEmpty() -> "Nichts erkannt"
                else -> result.createdSummary ?: "$count Todos angelegt"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        result.createdFolders.forEach { Text("📁 Ordner „${it.name}“ angelegt", style = MaterialTheme.typography.bodySmall) }
        result.skipped.forEach {
            Text("– ${it.text} (${it.reason})", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PermissionBody(message: String, buttonLabel: String?, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))
        if (buttonLabel != null) Button(onClick = onClick) { Text(buttonLabel) }
    }
}

@Composable
private fun LevelMeter(rmsLevel: Float) {
    // SpeechRecognizer liefert rmsdB etwa im Bereich -2..10 - grob normiert, reicht für eine
    // einfache Pegel-Anzeige (kein Anspruch auf echte dB-Genauigkeit).
    val normalized = ((rmsLevel + 2f) / 12f).coerceIn(0f, 1f)
    val animated by animateFloatAsState(targetValue = 0.15f + normalized * 0.85f, label = "levelMeter")
    Box(
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
