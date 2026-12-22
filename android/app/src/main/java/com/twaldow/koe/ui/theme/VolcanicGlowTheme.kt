package com.twaldow.koe.ui.theme

import com.twaldow.koe.R

/**
 * Volcanic Glow: Rot-/Orangetöne, Heatmap in Fjord. Der Akzent ist bewusst ein gedecktes Rosé-Rot
 * (kein Alarm-Rot); Warnung ist Gelb, Fehler ein Orange-Rot, beides vom Akzent unterscheidbar.
 */
val VolcanicGlowTheme = KoeThemeDefinition(
    name = "Volcanic Glow",
    slots = listOf(
        ColorFamily.BASALT, ColorFamily.LAVA, ColorFamily.GLUT,
        ColorFamily.MAGMA, ColorFamily.ASCHE, ColorFamily.FJORD,
    ),
    light = ArcticMountainsTheme.light.copy(
        accent = "#B23A48",
        onAccent = "#FFFFFF",
        accentContainer = "#F6DADD",
        onAccentContainer = "#5A1420",
        warning = "#E8C547",
        warningStrong = "#8A6D0B",
        error = "#D4380D",
        onError = "#FFFFFF",
        heatmapFamily = ColorFamily.FJORD,
    ),
    dark = ArcticMountainsTheme.dark.copy(
        accent = "#F07A84",
        onAccent = "#12161C",
        accentContainer = "#3A1F25",
        onAccentContainer = "#FBD3D6",
        warning = "#E8C547",
        warningStrong = "#E8C547",
        error = "#FFB4A1",
        onError = "#5C1500",
        heatmapFamily = ColorFamily.FJORD,
    ),
    imageRes = R.drawable.theme_volcanic_glow,
    nativeLabel = "火山の輝き",
    iconAlias = "VolcanicGlowIcon",
)
