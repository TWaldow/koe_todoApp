package com.twaldow.koe.widget.config

import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** appWidgetId aus dem Konfigurations-Intent, oder [AppWidgetManager.INVALID_APPWIDGET_ID]. */
fun ComponentActivity.configuredAppWidgetId(): Int =
    intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        ?: AppWidgetManager.INVALID_APPWIDGET_ID

/** Schließt die Konfiguration mit RESULT_OK für genau dieses Widget. */
fun ComponentActivity.finishConfiguration(appWidgetId: Int) {
    setResult(
        android.app.Activity.RESULT_OK,
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
    )
    finish()
}

/**
 * Gemeinsamer Rahmen aller Widget-Konfigurationen (Aufnahme jetzt, später Listen- und
 * Dringend-Widget): App-Look (Theme-Farben), Titel, Optionen als [content] und ein
 * "Fertig"-Button. Jedes Widget liefert nur seine eigenen Optionen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetConfigScaffold(
    title: String,
    onDone: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { TopAppBar(title = { Text(title) }) },
        bottomBar = {
            Button(
                onClick = onDone,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) { Text("Fertig") }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}
