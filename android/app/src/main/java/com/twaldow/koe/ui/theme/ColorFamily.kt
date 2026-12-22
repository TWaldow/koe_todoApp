package com.twaldow.koe.ui.theme

/**
 * Die 5 Grundfarben aus dem Arctic-Mountains-Briefing plus `aurora` (Polarlicht-Türkis, auch die Heatmap-Farbe von Arctic Mountains), jede mit 5 harmonischen Abstufungen
 * (gleicher Farbton, per HSL verschoben - siehe docs/refs/colors/). Abstufung 1 ist immer die
 * vorgegebene Grundfarbe. Bei den vier dunkleren Familien (abyss/slate/steel/mist) wird es von
 * 1 nach 5 gleichmäßig heller und blasser; bei ice (schon die hellste Familie) umgekehrt: von
 * 1 nach 5 gleichmäßig kräftiger/satter. [key] ist der stabile Bezeichner fürs Datenmodell
 * (Folder.color_family, siehe Phase 3), unabhängig vom Theme - weitere Themes können dieselben
 * Familien wiederverwenden oder eigene ergänzen.
 */
enum class ColorFamily(val key: String, private val shades: List<String>) {
    ABYSS("abyss", listOf("#052659", "#144795", "#2E6AC6", "#7095CE", "#B0C0DA")),
    SLATE("slate", listOf("#3D5272", "#576F94", "#7D8FAB", "#A5AFBF", "#CACFD6")),
    STEEL("steel", listOf("#5483B3", "#7999BB", "#9BB0C5", "#BAC6D2", "#D7DCE2")),
    MIST("mist", listOf("#7DA0CA", "#99B2CF", "#B3C3D6", "#CBD4DF", "#E1E5EA")),
    ICE("ice", listOf("#C1E8FF", "#9BDAFF", "#75CCFF", "#4FBEFF", "#29B0FF")),
    AURORA("aurora", listOf("#14B8A6", "#3EC6B7", "#6DD4C8", "#9DE2DA", "#CDF0EC"));

    /** [shade] 1 (Grundfarbe) bis 5 (heller/blasser, bei ice: kräftiger/satter). */
    fun hex(shade: Int): String {
        require(shade in 1..5) { "Abstufung muss 1..5 sein, bekommen: $shade" }
        return shades[shade - 1]
    }

    companion object {
        fun fromKey(key: String): ColorFamily? = entries.find { it.key == key }
    }
}
