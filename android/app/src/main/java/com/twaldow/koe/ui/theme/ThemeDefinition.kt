package com.twaldow.koe.ui.theme

/**
 * Farbrollen für einen Hell- oder Dunkelmodus (siehe spec-v1.md §1 "Theme als
 * Datenstruktur"). Screens greifen nie direkt auf Hex-Werte zu, sondern über
 * [KoeTheme]/`MaterialTheme.colorScheme`, das aus diesen Rollen gebaut wird.
 */
data class ThemeRoles(
    val background: String,
    val onBackground: String,
    val surface: String,
    val onSurface: String,
    val surfaceVariant: String,
    val onSurfaceVariant: String,
    /** Akzentfarbe für Buttons/Hervorhebungen, die nicht von der Ordnerfarbe kommen. */
    val accent: String,
    val onAccent: String,
    val accentContainer: String,
    val onAccentContainer: String,
    /** Bernstein für "überfällig" statt der früheren Komplementärfarbe (siehe Entscheidung 1). */
    val warning: String,
    /** Dunklere Stufe von [warning], als Text auf hellem Hintergrund lesbar. */
    val warningStrong: String,
    val error: String,
    val onError: String,
    /** Heatmap (Fokus-Seite): leere Zelle, ein neutraler, dezenter Ton. */
    val heatmapEmpty: String,
    /** Heatmap: jedes Theme legt hier seine eigene Heatmap-Farbe fest. Stufe 4 ist die Grundfarbe der Familie, Stufe 1–3 mischt [heatmapLevelColors] mit dem Hintergrund. */
    val heatmapFamily: ColorFamily,
)

/**
 * Ein wechselbares Farbthema: Name, die genutzten [ColorFamily]s und je eine [ThemeRoles] für
 * Hell/Dunkel. Weitere Themes sind einfach neue Einträge in [KoeThemes] - nicht jedes Theme
 * muss alle Familien nutzen, ungenutzte bleiben für spätere Themes frei.
 */
data class KoeThemeDefinition(
    val name: String,
    val families: List<ColorFamily>,
    val light: ThemeRoles,
    val dark: ThemeRoles,
    /** Hintergrundbild + leicht sichtbarer Name in Landessprache für den Theme-Button in den
     * Einstellungen (spec-v1.md §4 "Einstellungen"). Optional, falls ein Theme (noch) keins hat. */
    val imageRes: Int? = null,
    val nativeLabel: String? = null,
)
