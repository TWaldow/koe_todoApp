package com.twaldow.koe.util

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Reine Helligkeitsberechnung ohne Android-Abhängigkeit, damit sie sich als JVM-Unit-Test
 * ohne Robolectric/Instrumentation testen lässt. Relative Luminanz (ITU-R BT.601),
 * Schwelle 0.6 statt 0.5, weil Weiß auf mittelhellen Farben (z. B. Gelb) sonst schwer
 * lesbar bleibt.
 */
fun needsDarkText(hexColor: String): Boolean {
    val hex = hexColor.removePrefix("#")
    require(hex.length == 6) { "Erwarte #RRGGBB, bekommen: $hexColor" }
    val r = hex.substring(0, 2).toInt(16)
    val g = hex.substring(2, 4).toInt(16)
    val b = hex.substring(4, 6).toInt(16)
    val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
    return luminance > 0.6
}

private fun hexToRgb(hexColor: String): Triple<Int, Int, Int> {
    val hex = hexColor.removePrefix("#")
    require(hex.length == 6) { "Erwarte #RRGGBB, bekommen: $hexColor" }
    return Triple(
        hex.substring(0, 2).toInt(16),
        hex.substring(2, 4).toInt(16),
        hex.substring(4, 6).toInt(16),
    )
}

private fun srgbChannelToLinear(channel: Int): Double {
    val c = channel / 255.0
    return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
}

/** WCAG relative Luminanz (anders als [needsDarkText]: gammakorrigiert, für echte Kontrastwerte). */
private fun relativeLuminance(hexColor: String): Double {
    val (r, g, b) = hexToRgb(hexColor)
    return 0.2126 * srgbChannelToLinear(r) + 0.7152 * srgbChannelToLinear(g) + 0.0722 * srgbChannelToLinear(b)
}

/** WCAG-Kontrastverhältnis zweier Farben, z. B. 4.5 für "mindestens 4.5:1". */
fun contrastRatio(hexColorA: String, hexColorB: String): Double {
    val lumA = relativeLuminance(hexColorA)
    val lumB = relativeLuminance(hexColorB)
    val lighter = max(lumA, lumB)
    val darker = min(lumA, lumB)
    return (lighter + 0.05) / (darker + 0.05)
}

/**
 * WCAG-Mindestkontrast für grafische Flächen (Ordnerbalken, Header, Buttons - keine Fließschrift,
 * sonst wäre 4.5 nötig). Unter dieser Schwelle gilt eine Farbe auf einem Hintergrund als zu
 * schwer erkennbar, z. B. "abyss" (#052659) auf dem Dark-Hintergrund (#021024, Kontrast ~1.3) oder
 * "ice" (#C1E8FF) auf dem Light-Hintergrund (#F4F8FC, Kontrast ~1.2) - siehe spec-v1.md §1.
 */
const val MIN_GRAPHIC_CONTRAST = 3.0

/** Ob [hexColor] auf [backgroundHex] zu wenig Kontrast hat, um sicher erkennbar zu sein. */
fun isUnsafeOnBackground(hexColor: String, backgroundHex: String): Boolean =
    contrastRatio(hexColor, backgroundHex) < MIN_GRAPHIC_CONTRAST

private fun rgbToHsl(r: Int, g: Int, b: Int): Triple<Double, Double, Double> {
    val rf = r / 255.0
    val gf = g / 255.0
    val bf = b / 255.0
    val maxVal = max(rf, max(gf, bf))
    val minVal = min(rf, min(gf, bf))
    val l = (maxVal + minVal) / 2.0
    if (maxVal == minVal) return Triple(0.0, 0.0, l)
    val d = maxVal - minVal
    val s = if (l > 0.5) d / (2.0 - maxVal - minVal) else d / (maxVal + minVal)
    var h = when (maxVal) {
        rf -> ((gf - bf) / d) % 6.0
        gf -> (bf - rf) / d + 2.0
        else -> (rf - gf) / d + 4.0
    } * 60.0
    if (h < 0) h += 360.0
    return Triple(h, s, l)
}

private fun hueToChannel(p: Double, q: Double, t: Double): Double {
    var tt = t
    if (tt < 0) tt += 1.0
    if (tt > 1) tt -= 1.0
    return when {
        tt < 1.0 / 6 -> p + (q - p) * 6.0 * tt
        tt < 1.0 / 2 -> q
        tt < 2.0 / 3 -> p + (q - p) * (2.0 / 3 - tt) * 6.0
        else -> p
    }
}

private fun hslToHex(h: Double, s: Double, l: Double): String {
    if (s == 0.0) {
        val v = (l * 255.0).roundToInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(v, v, v)
    }
    val q = if (l < 0.5) l * (1.0 + s) else l + s - l * s
    val p = 2.0 * l - q
    val hk = h / 360.0
    fun toByte(v: Double) = (v * 255.0).roundToInt().coerceIn(0, 255)
    val r = toByte(hueToChannel(p, q, hk + 1.0 / 3))
    val g = toByte(hueToChannel(p, q, hk))
    val b = toByte(hueToChannel(p, q, hk - 1.0 / 3))
    return "#%02X%02X%02X".format(r, g, b)
}

private const val RED_HUE_DEGREES = 0.0
private const val RED_SATURATION = 0.85
private const val HUE_TOO_CLOSE_TO_RED_DEGREES = 35.0

/**
 * Rot für das "seit X Tagen überfällig"-Label (siehe spec-v1.md §4). Zuerst wird nur die
 * Helligkeit (HSL L) eines roten Tons verschoben, bis der Kontrast zum tatsächlichen
 * Zeilenhintergrund [rowBackgroundHex] mindestens [minContrast] erreicht. Liegt
 * [folderColorHex] selbst schon farblich nah an Rot (z. B. eine rote Ordnerfarbe) oder reicht
 * kein roter Ton für ausreichenden Kontrast, fällt die Farbe auf Schwarz zurück.
 */
fun overdueLabelColorHex(folderColorHex: String, rowBackgroundHex: String, minContrast: Double = 4.5): String {
    val (r, g, b) = hexToRgb(folderColorHex)
    val (folderHue, _, _) = rgbToHsl(r, g, b)
    val hueDistanceToRed = min(folderHue, 360.0 - folderHue)
    if (hueDistanceToRed <= HUE_TOO_CLOSE_TO_RED_DEGREES) return "#000000"

    var lightness = 0.0
    while (lightness <= 1.0) {
        val candidateHex = hslToHex(RED_HUE_DEGREES, RED_SATURATION, lightness)
        if (contrastRatio(candidateHex, rowBackgroundHex) >= minContrast) return candidateHex
        lightness += 0.05
    }
    return "#000000"
}
