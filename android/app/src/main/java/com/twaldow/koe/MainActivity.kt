package com.twaldow.koe

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import com.twaldow.koe.notifications.NotificationScheduler
import com.twaldow.koe.widget.FocusRollover
import com.twaldow.koe.widget.WidgetRefresh
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.twaldow.koe.data.settings.ProfileStore
import com.twaldow.koe.data.settings.ShortcutSettings
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.ui.edit.EditTodoScreen
import com.twaldow.koe.ui.folders.FolderManagementScreen
import com.twaldow.koe.ui.login.ProfileLoginScreen
import com.twaldow.koe.ui.main.MainScreen
import com.twaldow.koe.ui.settings.HeatmapSettingsScreen
import com.twaldow.koe.ui.settings.NotificationSettingsScreen
import com.twaldow.koe.ui.settings.SettingsScreen
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.util.RecordShortcut
import com.twaldow.koe.domain.model.PlanDay
import com.twaldow.koe.viewmodel.FocusViewModel
import com.twaldow.koe.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    companion object {
        /** Ordner, in dem die App geöffnet werden soll (gesetzt von den Widgets). */
        const val EXTRA_FOLDER_ID = "folder_id"

        /** "today" | "tomorrow": Fokus-Seite im gewünschten Modus öffnen (Benachrichtigungen). */
        const val EXTRA_FOCUS = "focus"
    }

    // Dieselbe Instanz wie viewModel() im Compose-Inhalt (gleicher Store, gleicher Schlüssel).
    private val mainViewModel: MainViewModel by viewModels()
    private val focusViewModel: FocusViewModel by viewModels()

    private val localNetLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onStart() {
        super.onStart()
        // Zurück im Vordergrund: Änderungen außerhalb der App (Kachel, Widget, Benachrichtigung) nachladen.
        mainViewModel.refreshOnResume()
        focusViewModel.refreshOnResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetIntent(intent)
    }

    /**
     * Neustart der Activity mit leerem Task, wenn sich das Profil ändert (Einstieg, Wechsel, 401):
     * so entstehen die ViewModels neu und zeigen nie Daten des vorigen Profils.
     */
    private fun restartForProfileChange() {
        WidgetRefresh.all(applicationContext)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
    }

    private fun handleWidgetIntent(intent: Intent?) {
        val folderId = intent?.getIntExtra(EXTRA_FOLDER_ID, -1) ?: -1
        if (folderId >= 0) mainViewModel.requestFolder(folderId)
        PlanDay.fromKey(intent?.getStringExtra(EXTRA_FOCUS))?.let { focusViewModel.requestFocus(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        mainViewModel.onTodosChanged = { WidgetRefresh.all(applicationContext) }
        focusViewModel.onTodosChanged = { WidgetRefresh.all(applicationContext) }
        handleWidgetIntent(intent)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) localNetLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        // Zustand des App-Shortcuts "Aufnahme" mit der Einstellung abgleichen (spec-v1.md §4).
        RecordShortcut.sync(this, ShortcutSettings.isRecordShortcutEnabled(this))
        // Benachrichtigungen nach den Einstellungen (neu) planen; idempotent.
        NotificationScheduler.scheduleAll(this)
        // Tageswechsel-Update des Fokus-Widgets (nach reset_hour); idempotent.
        FocusRollover.schedule(this)
        // Synchron gelesen, bevor der erste Frame komponiert wird, damit das Theme nicht
        // kurz im falschen Theme/hell aufblitzt (siehe ThemeSettings).
        val initialDarkTheme = ThemeSettings.isDarkThemeBlocking(this)
        val initialTheme = ThemeSettings.selectedThemeBlocking(this)
        val startedSignedIn = ProfileStore.token() != null
        setContent {
            var isDarkTheme by remember { mutableStateOf(initialDarkTheme) }
            var selectedTheme by remember { mutableStateOf(initialTheme) }
            val context = LocalContext.current
            val themeScope = rememberCoroutineScope()

            val session by ProfileStore.session.collectAsState()
            val notice by ProfileStore.notice.collectAsState()
            val signedIn = session != null
            LaunchedEffect(signedIn) {
                if (signedIn != startedSignedIn) restartForProfileChange()
            }

            KoeTheme(theme = selectedTheme, darkTheme = isDarkTheme) {
                if (!signedIn) {
                    // Kein Profil-Code (erster Start, Profilwechsel oder 401): Einstieg statt App.
                    ProfileLoginScreen(notice = notice)
                    return@KoeTheme
                }
                // Eine MainViewModel-Instanz fuer die ganze Activity, damit    Edit-/Ordner-Screen
                // denselben Zustand sehen und per refresh() aktualisieren koennen.
                val mainViewModel: MainViewModel = viewModel()
                val focusViewModel: FocusViewModel = viewModel()
                val navController = rememberNavController()

                NavHost(navController = navController, startDestination = "main", modifier = Modifier.fillMaxSize()) {
                    composable("main") {
                        MainScreen(navController = navController, viewModel = mainViewModel, focusViewModel = focusViewModel)
                    }
                    composable("edit_todo") {
                        EditTodoScreen(navController = navController, mainViewModel = mainViewModel, focusViewModel = focusViewModel)
                    }
                    composable("folders") {
                        FolderManagementScreen(navController = navController, mainViewModel = mainViewModel)
                    }
                    composable("settings/notifications") {
                        NotificationSettingsScreen(navController = navController, mainViewModel = mainViewModel)
                    }
                    composable("settings/heatmap") {
                        HeatmapSettingsScreen(navController = navController)
                    }
                    composable("settings") {
                        SettingsScreen(
                            navController = navController,
                            mainViewModel = mainViewModel,
                            isDarkTheme = isDarkTheme,
                            onDarkThemeChange = { enabled ->
                                isDarkTheme = enabled
                                themeScope.launch { ThemeSettings.setDarkTheme(context, enabled) }
                            },
                            selectedTheme = selectedTheme,
                            onThemeChange = { theme ->
                                selectedTheme = theme
                                themeScope.launch {
                                    ThemeSettings.setSelectedTheme(context, theme)
                                    WidgetRefresh.all(context)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

