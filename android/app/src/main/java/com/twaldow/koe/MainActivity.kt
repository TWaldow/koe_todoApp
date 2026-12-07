package com.twaldow.koe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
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
import com.twaldow.koe.data.settings.ShortcutSettings
import com.twaldow.koe.data.settings.ThemeSettings
import com.twaldow.koe.ui.edit.EditTodoScreen
import com.twaldow.koe.ui.folders.FolderManagementScreen
import com.twaldow.koe.ui.main.MainScreen
import com.twaldow.koe.ui.settings.SettingsScreen
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.util.RecordShortcut
import com.twaldow.koe.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    private val localNetLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) localNetLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        // Zustand des App-Shortcuts "Aufnahme" mit der Einstellung abgleichen (spec-v1.md §4).
        RecordShortcut.sync(this, ShortcutSettings.isRecordShortcutEnabled(this))
        // Synchron gelesen, bevor der erste Frame komponiert wird, damit das Theme nicht
        // kurz hell aufblitzt, wenn Dunkel eingestellt ist (siehe ThemeSettings).
        val initialDarkTheme = ThemeSettings.isDarkThemeBlocking(this)
        setContent {
            var isDarkTheme by remember { mutableStateOf(initialDarkTheme) }
            val context = LocalContext.current
            val themeScope = rememberCoroutineScope()

            KoeTheme(darkTheme = isDarkTheme) {
                // Eine MainViewModel-Instanz fuer die ganze Activity, damit    Edit-/Ordner-Screen
                // denselben Zustand sehen und per refresh() aktualisieren koennen.
                val mainViewModel: MainViewModel = viewModel()
                val navController = rememberNavController()

                NavHost(navController = navController, startDestination = "main", modifier = Modifier.fillMaxSize()) {
                    composable("main") {
                        MainScreen(navController = navController, viewModel = mainViewModel)
                    }
                    composable("edit_todo") {
                        EditTodoScreen(navController = navController, mainViewModel = mainViewModel)
                    }
                    composable("folders") {
                        FolderManagementScreen(navController = navController, mainViewModel = mainViewModel)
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
                        )
                    }
                }
            }
        }
    }
}

