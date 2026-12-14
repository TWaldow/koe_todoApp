package com.twaldow.koe.ui.theme

/**
 * Die 5 Grundfarben aus dem Arctic-Mountains-Briefing, jede mit 5 harmonischen Abstufungen
 * (gleicher Farbton, Helligkeit per HSL verschoben - siehe docs/refs/colors/). Abstufung 3
 * ist immer die vorgegebene Grundfarbe, 1 die dunkelste, 5 die hellste Stufe. [key] ist der
 * stabile Bezeichner fürs Datenmodell (Folder.color_family, siehe Phase 3), unabhängig vom
 * Theme - weitere Themes können dieselben Familien wiederverwenden oder eigene ergänzen.
 */
enum class ColorFamily(val key: String, private val shades: List<String>) {
    ABYSS("abyss", listOf("#010B1A", "#031837", "#052659", "#2073F2", "#B8D2FB")),
    SLATE("slate", listOf("#0E121A", "#243043", "#3D5272", "#8299BC", "#D6DDE9")),
    STEEL("steel", listOf("#101A24", "#2F4B69", "#5483B3", "#9CB7D3", "#DCE6F0")),
    MIST("mist", listOf("#121E2C", "#365A85", "#7DA0CA", "#B3C7E0", "#E2EAF3")),
    ICE("ice", listOf("#003250", "#009FFD", "#C1E8FF", "#D6F0FF", "#E9F7FF"));

    /** [shade] 1 (dunkelste) bis 5 (hellste), 3 = Grundfarbe. */
    fun hex(shade: Int): String {
        require(shade in 1..5) { "Abstufung muss 1..5 sein, bekommen: $shade" }
        return shades[shade - 1]
    }

    companion object {
        fun fromKey(key: String): ColorFamily? = entries.find { it.key == key }
    }
}
