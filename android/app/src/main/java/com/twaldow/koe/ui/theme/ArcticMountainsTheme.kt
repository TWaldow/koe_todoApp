package com.twaldow.koe.ui.theme

import com.twaldow.koe.R

/**
 * Erstes Theme (siehe docs/refs/colors/, docs/refs/inspo/mockup-inspo-2.jpg). Dark-Hintergrund
 * #021024 wie vorgegeben statt neutralem Grau - Nutzerentscheidung. `accent` ist bewusst keine
 * der 5 Grundfarben 1:1, sondern die mittlere Abstufung von steel/mist, damit Buttons sich von
 * austauschbaren Ordnerfarben abheben.
 */
val ArcticMountainsTheme = KoeThemeDefinition(
    name = "Arctic Mountains",
    families = ColorFamily.entries,
    light = ThemeRoles(
        background = "#F4F8FC",
        onBackground = "#0A1626",
        surface = "#FFFFFF",
        onSurface = "#0A1626",
        surfaceVariant = "#E8F0F8",
        onSurfaceVariant = ColorFamily.SLATE.hex(3),
        accent = ColorFamily.STEEL.hex(3),
        onAccent = "#FFFFFF",
        accentContainer = ColorFamily.STEEL.hex(5),
        onAccentContainer = ColorFamily.ABYSS.hex(3),
        warning = "#F0A04B",
        warningStrong = "#B85C1E",
        error = "#B3261E",
        onError = "#FFFFFF",
    ),
    dark = ThemeRoles(
        background = "#021024",
        onBackground = ColorFamily.MIST.hex(5),
        surface = "#0A1626",
        onSurface = ColorFamily.MIST.hex(5),
        surfaceVariant = "#15263D",
        onSurfaceVariant = ColorFamily.MIST.hex(4),
        accent = ColorFamily.MIST.hex(3),
        onAccent = "#021024",
        accentContainer = ColorFamily.STEEL.hex(1),
        onAccentContainer = ColorFamily.ICE.hex(4),
        warning = "#F0A04B",
        warningStrong = "#F0A04B",
        error = "#F2B8B5",
        onError = "#601410",
    ),
    imageRes = R.drawable.theme_arctic_mountains,
    nativeLabel = "北極の山々",
)

/** Registrierte Themes - weitere Themes (z. B. "Arctic Hills") kommen hier als neuer Eintrag dazu. */
val KoeThemes = listOf(ArcticMountainsTheme)
