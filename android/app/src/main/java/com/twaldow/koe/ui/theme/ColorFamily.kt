package com.twaldow.koe.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Farbfamilien aller Themes. Jede Familie hat eine Grundfarbe ([base]) und daraus 5 Stufen im
 * gleichen Farbton (per HSL, siehe [shadeHex]): Stufe 1 ist die Grundfarbe; bei normalen
 * Grundfarben wird es von 1 nach 5 gleichmäßig heller und blasser, bei sehr hellen Grundfarben
 * (Helligkeit ab 0,8) umgekehrt gleichmäßig dunkler und satter.
 *
 * Familien sind interne Namen. Eine Familie kann von mehreren Themes genutzt werden (z. B.
 * [FJORD], [AURORA], [GLUT]); welche Familie auf welchem Farb-Platz einer Ordnerfarbe liegt,
 * legt jedes Theme in [KoeThemeDefinition.slots] fest.
 */
enum class ColorFamily(val base: String) {
    // Arctic Mountains
    POLARNACHT("#0B2E6B"),
    FJORD("#1E5FD1"),
    GLETSCHER("#3B8BF0"),
    HIMMEL("#7CB8F7"),
    SCHNEE("#CFE6FF"),
    AURORA("#14B8A6"),

    // Polar Skies
    TUERKISNACHT("#063B3A"),
    FICHTE("#1F5C4F"),
    FLECHTE("#5FD3A6"),
    SCHIMMER("#B8F5D8"),
    GLUT("#E5484D"),

    // Volcanic Glow
    BASALT("#2B1B1E"),
    LAVA("#8E1F2B"),
    MAGMA("#F07A5A"),
    ASCHE("#EBD9D4");

    private val shades: List<String> = (1..5).map { shadeHex(base, it) }

    /** [shade] 1 (Grundfarbe) bis 5 (heller/blasser, bei sehr hellen Familien: dunkler/satter). */
    fun hex(shade: Int): String {
        require(shade in 1..5) { "Abstufung muss 1..5 sein, bekommen: $shade" }
        return shades[shade - 1]
    }
}

private const val LIGHT_BASE_THRESHOLD = 0.8f
private const val LIGHT_END = 0.88f
private const val LIGHT_BASE_DARKEN = 0.30f

private fun shadeHex(baseHex: String, shade: Int): String {
    val (h, s, l) = hexToHsl(baseHex)
    val t = (shade - 1) / 4f
    val (newS, newL) = if (l >= LIGHT_BASE_THRESHOLD) {
        min(1f, s + (1f - s) * 0.5f * t) to (l - LIGHT_BASE_DARKEN * t)
    } else {
        val endL = max(l, LIGHT_END)
        (s + (s * 0.5f - s) * t) to (l + (endL - l) * t)
    }
    return hslToHex(h, newS, newL)
}

private fun hexToHsl(hex: String): Triple<Float, Float, Float> {
    val c = hex.removePrefix("#")
    val r = c.substring(0, 2).toInt(16) / 255f
    val g = c.substring(2, 4).toInt(16) / 255f
    val b = c.substring(4, 6).toInt(16) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    if (d == 0f) return Triple(0f, 0f, l)
    val s = d / (1f - abs(2f * l - 1f))
    val h = when (mx) {
        r -> ((g - b) / d).mod(6f)
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    return Triple(h, s, l)
}

private fun hslToHex(h: Float, s: Float, l: Float): String {
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when ((h / 60f).toInt() % 6) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(ch(r), ch(g), ch(b))
}
