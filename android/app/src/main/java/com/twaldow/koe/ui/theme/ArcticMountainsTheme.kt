package com.twaldow.koe.ui.theme

import com.twaldow.koe.R

/**
 * Erstes Theme (siehe docs/refs/colors/, docs/refs/inspo/mockup-inspo-2.jpg). Dark-Hintergrund
 * ein blaugrau getöntes Fast-Schwarz (#12161C, Flächen/Karten #1A2029) - Nutzerentscheidung.
 * Hintergrund- und Text-Rollen (background … heatmapEmpty) gelten für alle drei Themes gleich
 * und sind hier fest codiert, damit sie sich nicht mit den Familien verschieben.
 */
val ArcticMountainsTheme = KoeThemeDefinition(
    name = "Arctic Mountains",
    slots = listOf(
        ColorFamily.POLARNACHT, ColorFamily.FJORD, ColorFamily.GLETSCHER,
        ColorFamily.HIMMEL, ColorFamily.SCHNEE, ColorFamily.AURORA,
    ),
    light = ThemeRoles(
        background = "#F4F8FC",
        onBackground = "#0A1626",
        surface = "#FFFFFF",
        onSurface = "#0A1626",
        surfaceVariant = "#E8F0F8",
        onSurfaceVariant = "#3D5272",
        accent = "#1E5FD1",
        onAccent = "#FFFFFF",
        accentContainer = "#D9E6FB",
        onAccentContainer = "#0B2E6B",
        warning = "#F0A04B",
        warningStrong = "#B85C1E",
        error = "#B3261E",
        onError = "#FFFFFF",
        heatmapEmpty = "#E1E9F1",
        heatmapFamily = ColorFamily.AURORA,
    ),
    dark = ThemeRoles(
        background = "#12161C",
        onBackground = "#E2EAF3",
        surface = "#1A2029",
        onSurface = "#E2EAF3",
        surfaceVariant = "#1A2029",
        onSurfaceVariant = "#B3C7E0",
        accent = "#6FA8F5",
        onAccent = "#12161C",
        accentContainer = "#1B2A44",
        onAccentContainer = "#CFE6FF",
        warning = "#F0A04B",
        warningStrong = "#F0A04B",
        error = "#F2B8B5",
        onError = "#601410",
        heatmapEmpty = "#232B36",
        heatmapFamily = ColorFamily.AURORA,
    ),
    imageRes = R.drawable.theme_arctic_mountains,
    nativeLabel = "北極の山々",
    iconAlias = "ArcticIcon",
)
