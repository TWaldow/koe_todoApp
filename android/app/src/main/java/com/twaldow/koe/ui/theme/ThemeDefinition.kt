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
 * Ein wechselbares Farbthema: Name, die 6 Farb-Plätze ([slots]) und je eine [ThemeRoles] für
 * Hell/Dunkel. Weitere Themes sind einfach neue Einträge in [KoeThemes].
 */
data class KoeThemeDefinition(
    val name: String,
    /** Genau 6 Familien (Platz 1-6), alle als Ordnerfarbe wählbar; Platz 6 ist zugleich die
     * Heatmap-Farbe. Ordner speichern nur Platz + Stufe (spec-v1.md §1 "Farb-Plätze"). */
    val slots: List<ColorFamily>,
    val light: ThemeRoles,
    val dark: ThemeRoles,
    /** Hintergrundbild + leicht sichtbarer Name in Landessprache für den Theme-Button in den
     * Einstellungen (spec-v1.md §4 "Einstellungen"). Optional, falls ein Theme (noch) keins hat. */
    val imageRes: Int? = null,
    val nativeLabel: String? = null,
    /** Name des Launcher-Aliases im Manifest (siehe [com.twaldow.koe.util.AppIconSwitcher]). */
    val iconAlias: String,
) {
    init {
        require(slots.size == 6) { "Ein Theme braucht genau 6 Farb-Plätze" }
    }

    /** Familie auf Platz [slot] (1-6); ungültige Plätze fallen auf Platz 3 zurück. */
    fun family(slot: Int): ColorFamily = slots[(if (slot in 1..6) slot else 3) - 1]
}
