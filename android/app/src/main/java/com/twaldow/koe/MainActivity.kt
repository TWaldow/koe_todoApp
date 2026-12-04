package com.twaldow.koe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.twaldow.koe.ui.edit.EditTodoScreen
import com.twaldow.koe.ui.folders.FolderManagementScreen
import com.twaldow.koe.ui.main.MainScreen
import com.twaldow.koe.ui.settings.SettingsScreen
import com.twaldow.koe.ui.theme.KoeTheme
import com.twaldow.koe.viewmodel.MainViewModel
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
        setContent {
            KoeTheme {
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
                        SettingsScreen(navController = navController)
                    }
                }
            }
        }
    }
}

