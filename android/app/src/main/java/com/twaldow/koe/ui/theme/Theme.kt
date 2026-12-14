package com.twaldow.koe.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** Ob gerade Dark Mode aktiv ist (siehe [KoeTheme]) - für Stellen, die mehr als nur
 * `MaterialTheme.colorScheme`-Rollen brauchen, z. B. [com.twaldow.koe.ui.common.floatingShadow]. */
val LocalKoeDarkTheme = compositionLocalOf { false }

private fun ThemeRoles.toColorScheme(dark: Boolean) = if (dark) {
    darkColorScheme(
        background = Color(android.graphics.Color.parseColor(background)),
        onBackground = Color(android.graphics.Color.parseColor(onBackground)),
        surface = Color(android.graphics.Color.parseColor(surface)),
        onSurface = Color(android.graphics.Color.parseColor(onSurface)),
        surfaceVariant = Color(android.graphics.Color.parseColor(surfaceVariant)),
        onSurfaceVariant = Color(android.graphics.Color.parseColor(onSurfaceVariant)),
        primary = Color(android.graphics.Color.parseColor(accent)),
        onPrimary = Color(android.graphics.Color.parseColor(onAccent)),
        primaryContainer = Color(android.graphics.Color.parseColor(accentContainer)),
        onPrimaryContainer = Color(android.graphics.Color.parseColor(onAccentContainer)),
        error = Color(android.graphics.Color.parseColor(error)),
        onError = Color(android.graphics.Color.parseColor(onError)),
    )
} else {
    lightColorScheme(
        background = Color(android.graphics.Color.parseColor(background)),
        onBackground = Color(android.graphics.Color.parseColor(onBackground)),
        surface = Color(android.graphics.Color.parseColor(surface)),
        onSurface = Color(android.graphics.Color.parseColor(onSurface)),
        surfaceVariant = Color(android.graphics.Color.parseColor(surfaceVariant)),
        onSurfaceVariant = Color(android.graphics.Color.parseColor(onSurfaceVariant)),
        primary = Color(android.graphics.Color.parseColor(accent)),
        onPrimary = Color(android.graphics.Color.parseColor(onAccent)),
        primaryContainer = Color(android.graphics.Color.parseColor(accentContainer)),
        onPrimaryContainer = Color(android.graphics.Color.parseColor(onAccentContainer)),
        error = Color(android.graphics.Color.parseColor(error)),
        onError = Color(android.graphics.Color.parseColor(onError)),
    )
}

/**
 * Baut das Material3 `ColorScheme` aus einem [KoeThemeDefinition] + Hell/Dunkel-Wahl. Nur
 * [ArcticMountainsTheme] existiert bisher (siehe [KoeThemes]); die Theme-Wahl selbst (Settings,
 * DataStore) kommt in Phase 5 dazu - [darkTheme] bleibt der bestehende Toggle aus
 * [com.twaldow.koe.data.settings.ThemeSettings], Standard hell.
 */
@Composable
fun KoeTheme(
    theme: KoeThemeDefinition = ArcticMountainsTheme,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val roles = if (darkTheme) theme.dark else theme.light
    CompositionLocalProvider(LocalKoeDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = roles.toColorScheme(darkTheme),
            typography = Typography,
            content = content
        )
    }
}
