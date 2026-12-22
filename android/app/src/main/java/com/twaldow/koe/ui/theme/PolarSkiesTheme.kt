package com.twaldow.koe.ui.theme

import com.twaldow.koe.R

/** Polar Skies: Türkis-/Grüntöne, Heatmap in Glut. Hintergrund-/Text-Rollen wie Arctic Mountains. */
val PolarSkiesTheme = KoeThemeDefinition(
    name = "Polar Skies",
    slots = listOf(
        ColorFamily.TUERKISNACHT, ColorFamily.FICHTE, ColorFamily.AURORA,
        ColorFamily.FLECHTE, ColorFamily.SCHIMMER, ColorFamily.GLUT,
    ),
    light = ArcticMountainsTheme.light.copy(
        accent = "#0F8F80",
        onAccent = "#FFFFFF",
        accentContainer = "#D3F0EB",
        onAccentContainer = "#063B3A",
        heatmapFamily = ColorFamily.GLUT,
    ),
    dark = ArcticMountainsTheme.dark.copy(
        accent = "#3CCFB9",
        onAccent = "#12161C",
        accentContainer = "#17302E",
        onAccentContainer = "#B8F5D8",
        heatmapFamily = ColorFamily.GLUT,
    ),
    imageRes = R.drawable.theme_polar_skies,
    nativeLabel = "極地の空",
    iconAlias = "PolarSkiesIcon",
)
