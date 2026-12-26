package com.twaldow.koe.ui.settings

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.twaldow.koe.BuildConfig
import com.twaldow.koe.data.settings.HeatmapSettings
import com.twaldow.koe.data.settings.LabSettings
import com.twaldow.koe.data.settings.ShortcutSettings
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.data.settings.VoiceSettings
import com.twaldow.koe.data.settings.WidgetSettings
import com.twaldow.koe.ui.common.DevBadge
import com.twaldow.koe.ui.common.IS_DEV_ENV
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.ui.theme.KoeThemeDefinition
import com.twaldow.koe.ui.theme.KoeThemes
import com.twaldow.koe.util.RecordShortcut
import com.twaldow.koe.util.needsDarkText
import com.twaldow.koe.viewmodel.MainViewModel
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.viewmodel.ServerStatus
import com.twaldow.koe.viewmodel.SettingsViewModel
import androidx.core.content.ContextCompat
import com.twaldow.koe.widget.RecordTileService
import com.twaldow.koe.widget.RecordWidgetReceiver
import com.twaldow.koe.widget.FocusWidgetReceiver
import com.twaldow.koe.widget.HeatmapMiniWidgetReceiver
import com.twaldow.koe.widget.HeatmapWidgetReceiver
import com.twaldow.koe.widget.ListWidgetReceiver
import com.twaldow.koe.widget.UrgentWidgetReceiver
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import com.twaldow.koe.data.settings.NotificationType
import com.twaldow.koe.notifications.NotificationRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private fun colorToHex(color: Color): String = "#%06X".format(color.toArgb() and 0xFFFFFF)

private val SERVER_OK_COLOR = Color(0xFF3FA34D)

/** Tippen auf die Versionszeile, bis das Labor freigeschaltet wird (spec-v1.md §4). */
private const val LAB_UNLOCK_TAPS = 7
private const val LAB_TAP_GAP_MS = 2_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    isDarkTheme: Boolean,
    onDarkThemeChange: (Boolean) -> Unit,
    selectedTheme: KoeThemeDefinition,
    onThemeChange: (KoeThemeDefinition) -> Unit,
    settingsViewModel: SettingsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by settingsViewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var editBeforeSaving by remember { mutableStateOf(VoiceSettings.isEditAfterRecordingEnabled(context)) }
    var recordShortcutEnabled by remember { mutableStateOf(ShortcutSettings.isRecordShortcutEnabled(context)) }
    var backgroundBlurEnabled by remember { mutableStateOf(WidgetSettings.isBackgroundBlurEnabled(context)) }
    var iconFollowsTheme by remember { mutableStateOf(ThemeSettings.isIconFollowsThemeBlocking(context)) }
    var labUnlocked by remember { mutableStateOf(LabSettings.isUnlocked(context)) }
    var showHourPicker by remember { mutableStateOf(false) }
    var showSwitchProfileDialog by remember { mutableStateOf(false) }
    val profileSession by ProfileStore.session.collectAsState()
    var showWidgetSheet by remember { mutableStateOf(false) }
    var versionTaps by remember { mutableIntStateOf(0) }
    var lastVersionTap by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            settingsViewModel.clearMessage()
        }
    }

    // Kein farbiger Header hier - Statusleisten-Icons richten sich nach dem Theme-Hintergrund.
    SystemBarIcons(useDarkIcons = needsDarkText(colorToHex(MaterialTheme.colorScheme.background)))

    val roles = if (isDarkTheme) selectedTheme.dark else selectedTheme.light
    val warningColor = Color(android.graphics.Color.parseColor(roles.warningStrong))

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LargeTopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (navController.previousBackStackEntry != null) navController.popBackStack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            SettingsSection("Aussehen", modifier = Modifier.padding(top = 0.dp)) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    headlineContent = { Text("Farbthema", style = MaterialTheme.typography.titleMedium) },
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    items(KoeThemes, key = { it.name }) { theme ->
                        ThemeCard(
                            theme = theme,
                            selected = theme.name == selectedTheme.name,
                            onClick = { onThemeChange(theme) },
                        )
                    }
                }
                SwitchRow(
                    icon = Icons.Filled.Star,
                    title = "App-Icon an Theme anpassen",
                    subtitle = "Wechselt, sobald die App im Hintergrund ist. Manche Launcher entfernen das Icon dabei vom Homescreen.",
                    checked = iconFollowsTheme,
                    onCheckedChange = {
                        iconFollowsTheme = it
                        scope.launch { ThemeSettings.setIconFollowsTheme(context, it) }
                    },
                )
                SegmentedRow(
                    icon = DARK_MODE_ICON,
                    title = "Darstellung",
                    options = listOf("Hell", "Dunkel"),
                    selectedIndex = if (isDarkTheme) 1 else 0,
                    onSelect = { onDarkThemeChange(it == 1) },
                )
                SettingsLinkRow(
                    icon = Icons.Filled.Star,
                    title = "Heatmap",
                    summary = heatmapSummary(HeatmapSettings.isEnabled(context), HeatmapSettings.thresholds(context)),
                    onClick = { navController.navigate("settings/heatmap") },
                )
            }

            SettingsSection("Aufnahme") {
                SwitchRow(
                    icon = Icons.Filled.CheckCircle,
                    title = "Text vor dem Speichern prüfen",
                    subtitle = "Nach der Aufnahme erst den Text zeigen, statt sofort zu speichern",
                    checked = editBeforeSaving,
                    onCheckedChange = {
                        editBeforeSaving = it
                        VoiceSettings.setEditAfterRecordingEnabled(context, it)
                    },
                )
                SwitchRow(
                    icon = MIC_ICON,
                    title = "Aufnahme im App-Icon-Menü",
                    checked = recordShortcutEnabled,
                    onCheckedChange = {
                        recordShortcutEnabled = it
                        ShortcutSettings.setRecordShortcutEnabled(context, it)
                        RecordShortcut.sync(context, it)
                    },
                )
            }

            SettingsSection("Tag & Fristen", badge = "auf dem Server") {
                StepperRow(
                    icon = Icons.Filled.Warning,
                    title = "Dringend ab ${state.urgentDays} ${if (state.urgentDays == 1) "Tag" else "Tagen"}",
                    subtitle = urgentPreview(state.urgentDays, state.resetHour, state.timezone),
                    onDecrement = { settingsViewModel.setUrgentDays(state.urgentDays - 1, mainViewModel::onUrgentDaysChanged) },
                    onIncrement = { settingsViewModel.setUrgentDays(state.urgentDays + 1, mainViewModel::onUrgentDaysChanged) },
                    canDecrement = state.urgentDays > 0,
                    canIncrement = state.urgentDays < 14,
                )
                ValueRow(
                    icon = SCHEDULE_ICON,
                    title = "Neuer Tag beginnt um",
                    value = "%02d:00".format(state.resetHour),
                    onClick = { showHourPicker = true },
                )
                ValueRow(
                    icon = Icons.Filled.LocationOn,
                    title = "Zeitzone",
                    subtitle = "${state.timezone} (automatisch)",
                )
                SwitchRow(
                    icon = Icons.Filled.Refresh,
                    title = "Unerledigtes automatisch übernehmen",
                    subtitle = "Offene Todos von Heute bleiben nach dem Tageswechsel für den neuen Tag geplant, statt zurückzufallen. Sie zeigen „von gestern“ bzw. „seit N Tagen“.",
                    checked = state.autoCarryOver,
                    onCheckedChange = { settingsViewModel.setAutoCarryOver(it) { mainViewModel.onUrgentDaysChanged(state.urgentDays) } },
                )
            }

            SettingsSection("Benachrichtigungen", badge = "nur auf diesem Gerät") {
                SettingsLinkRow(
                    icon = BELL_ICON,
                    title = "Benachrichtigungen",
                    summary = notificationSummary(context),
                    onClick = { navController.navigate("settings/notifications") },
                )
            }

            SettingsSection("Widgets") {
                ValueRow(
                    icon = Icons.Filled.Add,
                    title = "Widget hinzufügen",
                    onClick = { showWidgetSheet = true },
                )
                ValueRow(
                    icon = Icons.Filled.Add,
                    title = "Kachel zum Quick Panel hinzufügen",
                    subtitle = "Aufnahme auch vom Sperrbildschirm",
                    onClick = {
                        val manager = context.getSystemService(StatusBarManager::class.java)
                        val hint = {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    "Das ging nicht automatisch. Ziehe das Quick Panel herunter, tippe auf „Bearbeiten“ " +
                                        "und ziehe „Koe Aufnahme“ in die Kacheln.",
                                    duration = SnackbarDuration.Long,
                                )
                            }
                        }
                        if (manager == null) {
                            hint()
                        } else {
                            manager.requestAddTileService(
                                ComponentName(context, RecordTileService::class.java),
                                "Koe Aufnahme",
                                android.graphics.drawable.Icon.createWithResource(context, com.twaldow.koe.R.drawable.ic_stat_koe),
                                ContextCompat.getMainExecutor(context),
                            ) { result ->
                                // Fehlercodes (nicht öffentlich benannt) -> Hinweis; "abgelehnt" ist eine bewusste Entscheidung.
                                if (result != StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED &&
                                    result != StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED &&
                                    result != StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED
                                ) hint()
                            }
                        }
                    },
                )
            }

            SettingsSection("Verbindung & Info") {
                val status = state.serverStatus
                ValueRow(
                    icon = Icons.Filled.Person,
                    title = "Profil: ${profileSession?.name.orEmpty()}",
                    trailingExtra = if (IS_DEV_ENV) ({ DevBadge() }) else null,
                    showChevron = false,
                )
                ValueRow(
                    icon = Icons.Filled.Person,
                    title = "Profil wechseln",
                    onClick = { showSwitchProfileDialog = true },
                )
                ValueRow(
                    icon = Icons.Filled.Refresh,
                    title = "Server",
                    subtitle = when (status) {
                        ServerStatus.Checking -> "Wird geprüft …"
                        is ServerStatus.Reachable -> "Erreichbar"
                        ServerStatus.Unreachable -> "Nicht erreichbar – Tailscale aktiv?"
                    },
                    subtitleColor = if (status == ServerStatus.Unreachable) warningColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    leadingOverride = {
                        StatusDot(
                            when (status) {
                                ServerStatus.Checking -> MaterialTheme.colorScheme.outline
                                is ServerStatus.Reachable -> SERVER_OK_COLOR
                                ServerStatus.Unreachable -> warningColor
                            },
                        )
                    },
                    onClick = { settingsViewModel.checkServer() },
                    showChevron = false,
                )
                val serverVersion = (status as? ServerStatus.Reachable)?.version
                ValueRow(
                    icon = Icons.Filled.Info,
                    title = "Version",
                    subtitle = buildString {
                        append("App ${BuildConfig.VERSION_NAME}")
                        if (serverVersion != null) append(" · Server $serverVersion")
                    },
                    trailingExtra = if (IS_DEV_ENV) ({ DevBadge() }) else null,
                    onClick = {
                        val now = System.currentTimeMillis()
                        versionTaps = if (now - lastVersionTap > LAB_TAP_GAP_MS) 1 else versionTaps + 1
                        lastVersionTap = now
                        if (versionTaps >= LAB_UNLOCK_TAPS && !labUnlocked) {
                            labUnlocked = true
                            LabSettings.setUnlocked(context, true)
                            Toast.makeText(context, "Labor freigeschaltet", Toast.LENGTH_SHORT).show()
                        }
                    },
                    showChevron = false,
                )
            }

            if (labUnlocked) {
                SettingsSection("Labor") {
                    SwitchRow(
                        icon = Icons.Filled.Build,
                        title = "Hintergrund weichzeichnen",
                        subtitle = "Beim Aufnahme-Fenster",
                        checked = backgroundBlurEnabled,
                        onCheckedChange = {
                            backgroundBlurEnabled = it
                            WidgetSettings.setBackgroundBlurEnabled(context, it)
                        },
                    )
                    ValueRow(
                        icon = BELL_ICON,
                        title = "Benachrichtigungen jetzt testen",
                        subtitle = "Sendet alle vier sofort (wenn es etwas zu sagen gibt)",
                        onClick = {
                            scope.launch {
                                val sent = withContext(Dispatchers.IO) {
                                    NotificationType.entries.count { NotificationRunner.run(context, it) }
                                }
                                Toast.makeText(context, "$sent von 4 gesendet", Toast.LENGTH_SHORT).show()
                            }
                        },
                        showChevron = false,
                    )
                    if (BuildConfig.DEBUG) {
                        ValueRow(icon = Icons.Filled.Info, title = "Debug-Build")
                    }
                    ValueRow(
                        icon = Icons.Filled.Check,
                        title = "Labor ausblenden",
                        onClick = {
                            labUnlocked = false
                            LabSettings.setUnlocked(context, false)
                        },
                        showChevron = false,
                    )
                }
            }
        }
    }

    if (showHourPicker) {
        ResetHourDialog(
            currentHour = state.resetHour,
            onDismiss = { showHourPicker = false },
            onPick = { hour ->
                showHourPicker = false
                settingsViewModel.setResetHour(hour)
            },
        )
    }

    if (showSwitchProfileDialog) {
        AlertDialog(
            onDismissRequest = { showSwitchProfileDialog = false },
            title = { Text("Profil wechseln?") },
            text = {
                Text("Der Profil-Code wird von diesem Gerät gelöscht. Zum erneuten Anmelden brauchst du ihn wieder.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showSwitchProfileDialog = false
                    // Die Activity startet danach neu und zeigt den Einstieg (MainActivity).
                    scope.launch { ProfileStore.clear() }
                }) { Text("Wechseln") }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchProfileDialog = false }) { Text("Abbrechen") }
            },
        )
    }

    if (showWidgetSheet) {
        WidgetSheet(
            onDismiss = { showWidgetSheet = false },
            onPick = { receiver ->
                showWidgetSheet = false
                val manager = AppWidgetManager.getInstance(context)
                val requested = manager.isRequestPinAppWidgetSupported &&
                    manager.requestPinAppWidget(ComponentName(context, receiver), null, null)
                if (!requested) {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            "Dein Startbildschirm kann das nicht automatisch. Halte eine freie Stelle gedrückt, " +
                                "wähle „Widgets“ und dann „Koe“.",
                            duration = SnackbarDuration.Long,
                        )
                    }
                }
            },
        )
    }
}

/** Live-Vorschau zur Dringend-Schwelle: bis wann Todos mit Deadline als dringend zählen.
 * Der heutige Tag richtet sich nach dem Tagesbeginn (02:30 gehört noch zum Vortag). */
private fun urgentPreview(urgentDays: Int, resetHour: Int, timezone: String): String {
    val zone = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.systemDefault())
    val today: LocalDate = ZonedDateTime.now(zone).minusHours(resetHour.toLong()).toLocalDate()
    if (urgentDays == 0) return "Nur heute fällige und überfällige Todos"
    val until = today.plusDays(urgentDays.toLong())
    val weekday = until.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN).trimEnd('.')
    return "Todos mit Deadline bis $weekday, ${until.dayOfMonth}.${until.monthValue}."
}

@Composable
private fun StatusDot(color: Color) {
    Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.size(12.dp).background(color, CircleShape))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResetHourDialog(currentHour: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Neuer Tag beginnt um") },
        text = {
            FlowRow(
                maxItemsInEachRow = 4,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (hour in 0..23) {
                    val selected = hour == currentHour
                    Surface(
                        onClick = { onPick(hour) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("%02d:00".format(hour), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetSheet(onDismiss: () -> Unit, onPick: (Class<*>) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                "Widget hinzufügen",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            ListItem(
                modifier = Modifier.clickable { onPick(RecordWidgetReceiver::class.java) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(MIC_ICON, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text("Aufnahme", style = MaterialTheme.typography.titleMedium) },
            )
            ListItem(
                modifier = Modifier.clickable { onPick(UrgentWidgetReceiver::class.java) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text("Dringend", style = MaterialTheme.typography.titleMedium) },
            )
            ListItem(
                modifier = Modifier.clickable { onPick(ListWidgetReceiver::class.java) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.AutoMirrored.Filled.List, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text("Liste", style = MaterialTheme.typography.titleMedium) },
            )
            ListItem(
                modifier = Modifier.clickable { onPick(FocusWidgetReceiver::class.java) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Filled.Star, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text("Heute", style = MaterialTheme.typography.titleMedium) },
            )
            ListItem(
                modifier = Modifier.clickable { onPick(HeatmapWidgetReceiver::class.java) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text("Heatmap", style = MaterialTheme.typography.titleMedium) },
            )
            ListItem(
                modifier = Modifier.clickable { onPick(HeatmapMiniWidgetReceiver::class.java) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text("Heatmap (klein)", style = MaterialTheme.typography.titleMedium) },
            )
        }
    }
}

/**
 * Theme-Karte der horizontalen Galerie: Foto, Name, Name in Landessprache; das gewählte Theme
 * mit Rand + Haken. Ohne [KoeThemeDefinition.imageRes] bleibt die Fläche einfarbig in der
 * Akzentfarbe des Themes.
 */
@Composable
private fun ThemeCard(theme: KoeThemeDefinition, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .width(160.dp)
            .height(96.dp)
            .clip(shape)
            .then(
                if (theme.imageRes == null) {
                    Modifier.background(Color(android.graphics.Color.parseColor(theme.light.accent)))
                } else Modifier
            )
            .clickable(onClick = onClick)
            .then(
                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
            ),
    ) {
        theme.imageRes?.let { res ->
            Image(
                painter = painterResource(res),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(96.dp),
            )
            // Abdunkeln, damit Name und Schriftzug auf dem Foto lesbar bleiben.
            Box(modifier = Modifier.fillMaxWidth().height(96.dp).background(Color.Black.copy(alpha = 0.3f)))
        }
        Column(modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            theme.nativeLabel?.let {
                Text(it, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
            }
            Text(
                theme.name,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Ausgewählt",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
