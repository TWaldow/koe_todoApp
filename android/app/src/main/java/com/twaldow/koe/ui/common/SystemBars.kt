package com.twaldow.koe.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private tailrec fun Context.findActivity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> error("Kein Activity-Context gefunden")
}

/**
 * Setzt die Icon-Farbe von Status- und Navigationsleiste passend zum tatsächlichen Hintergrund
 * (siehe spec-v1.md §4 "Statusleiste"): [useDarkIcons] = true für helle Flächen (dunkle Icons),
 * false für dunkle Flächen (helle Icons). SideEffect statt LaunchedEffect, weil das reines
 * View-System-Interop ist, kein Suspend-Vorgang - läuft nach jeder Recomposition, bei der sich
 * der Wert geändert haben könnte (Ordnerwechsel, Theme-Wechsel, Bildschirm ohne Header).
 */
@Composable
fun SystemBarIcons(useDarkIcons: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = view.context.findActivity().window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = useDarkIcons
        controller.isAppearanceLightNavigationBars = useDarkIcons
    }
}
