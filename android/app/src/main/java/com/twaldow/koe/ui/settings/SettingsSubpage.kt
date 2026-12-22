package com.twaldow.koe.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.twaldow.koe.ui.common.SystemBarIcons
import com.twaldow.koe.util.needsDarkText

/**
 * Wiederverwendbares Muster für Unterseiten der Einstellungen: gleiche Kopfzeile wie die
 * Hauptseite (großer Titel, Zurück-Pfeil; die Back-Geste geht über die Navigation), darunter der
 * scrollbare Inhalt. Neue Unterseite = Route im NavHost + diese Hülle + eine [SettingsLinkRow] auf
 * der Hauptseite.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSubpage(
    title: String,
    navController: NavHostController,
    content: @Composable () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    SystemBarIcons(useDarkIcons = needsDarkText("#%06X".format(MaterialTheme.colorScheme.background.toArgb() and 0xFFFFFF)))
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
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
            content()
        }
    }
}

/** Zeile der Hauptseite, die eine Unterseite öffnet: Titel, kurze Zusammenfassung des Werts, Chevron. */
@Composable
fun SettingsLinkRow(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    ValueRow(icon = icon, title = title, subtitle = summary, onClick = onClick)
}
