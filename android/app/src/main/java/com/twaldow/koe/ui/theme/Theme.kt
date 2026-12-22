package com.twaldow.koe.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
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

/** Rollen des aktuellen Themes (Hell/Dunkel schon gewählt) für Farben ohne Material3-Gegenstück,
 * z. B. die Heatmap. Gesetzt von [KoeTheme]. */
val LocalKoeRoles = compositionLocalOf { ArcticMountainsTheme.light }

/** Aktives Theme, u. a. um Ordnerfarben (Platz + Stufe) aufzulösen, siehe [colorHex]. */
val LocalKoeTheme = compositionLocalOf { ArcticMountainsTheme }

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

/** Blendet die vom Theme genutzten Farben weich über, wenn sich Theme oder Hell/Dunkel ändert. */
@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun a(c: Color) = animateColorAsState(c, tween(350), label = "themeColor").value
    return copy(
        background = a(background), onBackground = a(onBackground),
        surface = a(surface), onSurface = a(onSurface),
        surfaceVariant = a(surfaceVariant), onSurfaceVariant = a(onSurfaceVariant),
        primary = a(primary), onPrimary = a(onPrimary),
        primaryContainer = a(primaryContainer), onPrimaryContainer = a(onPrimaryContainer),
        error = a(error), onError = a(onError),
    )
}

/**
 * Baut das Material3 `ColorScheme` aus einem [KoeThemeDefinition] + Hell/Dunkel-Wahl.
 * [darkTheme] ist der Toggle aus [com.twaldow.koe.data.settings.ThemeSettings], Standard hell.
 */
@Composable
fun KoeTheme(
    theme: KoeThemeDefinition = ArcticMountainsTheme,
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val roles = if (darkTheme) theme.dark else theme.light
    CompositionLocalProvider(LocalKoeDarkTheme provides darkTheme, LocalKoeRoles provides roles, LocalKoeTheme provides theme) {
        MaterialTheme(
            colorScheme = roles.toColorScheme(darkTheme).animated(),
            typography = Typography,
            content = content
        )
    }
}
