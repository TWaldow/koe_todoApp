package com.twaldow.koe.ui.theme

import com.twaldow.koe.R

/**
 * Erstes Theme (siehe docs/refs/colors/, docs/refs/inspo/mockup-inspo-2.jpg). Dark-Hintergrund
 * ein blaugrau getöntes Fast-Schwarz (#12161C, Flächen/Karten #1A2029) - Nutzerentscheidung. `accent` ist bewusst keine
 * der 5 Grundfarben 1:1, sondern eine mittlere Abstufung von steel/mist, damit Buttons sich von
 * austauschbaren Ordnerfarben abheben. Feste Hex-Werte statt `ColorFamily.X.hex(n)`: die Rollen
 * hier sollen sich nicht mitverschieben, wenn sich die Ordner-Farbpalette (Abstufungen je
 * Familie, siehe spec-v1.md §1) ändert.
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
        onSurfaceVariant = "#3D5272",
        accent = "#5483B3",
        onAccent = "#FFFFFF",
        accentContainer = "#DCE6F0",
        onAccentContainer = "#052659",
        warning = "#F0A04B",
        warningStrong = "#B85C1E",
        error = "#B3261E",
        onError = "#FFFFFF",
        // ICE-Familie, auf hellem Grund nach unten ins Satte erweitert, damit die Stufen lesbar bleiben.
        heatmapEmpty = "#E1E9F1",
        heatmap = listOf("#BFE6FF", "#75CCFF", "#29B0FF", "#0B7FC7"),
    ),
    dark = ThemeRoles(
        background = "#12161C",
        onBackground = "#E2EAF3",
        surface = "#1A2029",
        onSurface = "#E2EAF3",
        surfaceVariant = "#1A2029",
        onSurfaceVariant = "#B3C7E0",
        accent = "#7DA0CA",
        onAccent = "#12161C",
        accentContainer = "#1F2A38",
        onAccentContainer = "#D6F0FF",
        warning = "#F0A04B",
        warningStrong = "#F0A04B",
        error = "#F2B8B5",
        onError = "#601410",
        // Auf dunklem Grund heißt heller = mehr: von gedämpftem Blau bis zum blassen Eis (ICE).
        heatmapEmpty = "#232B36",
        heatmap = listOf("#25506E", "#2F86BD", "#4FBEFF", "#C1E8FF"),
    ),
    imageRes = R.drawable.theme_arctic_mountains,
    nativeLabel = "北極の山々",
)

/** Registrierte Themes - weitere Themes (z. B. "Arctic Hills") kommen hier als neuer Eintrag dazu. */
val KoeThemes = listOf(ArcticMountainsTheme)
