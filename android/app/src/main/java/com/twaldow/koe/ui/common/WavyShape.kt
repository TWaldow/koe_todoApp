package com.twaldow.koe.ui.common

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Anzahl der Wellen um den Button (spec-v1.md §4 "Wellen-Rand"). */
const val WAVE_COUNT = 9

/** Eine Umdrehung des Wellenmusters dauert so lange (ruhig, im Uhrzeigersinn). */
const val WAVE_ROTATION_SECONDS = 3.5f

private const val SAMPLES = 144

/** Abstand vom Mittelpunkt zum Rand eines Rundrechtecks (Halbmaße [a], [b], Eckenradius [c])
 * in Richtung ([dx], [dy]). Bei c = min(a, b) ist es ein Kreis bzw. eine Kapsel. */
private fun roundedRectRadius(a: Float, b: Float, c: Float, dx: Float, dy: Float): Float {
    val ax = abs(dx)
    val ay = abs(dy)
    val tx = if (ax > 1e-6f) a / ax else Float.MAX_VALUE
    val ty = if (ay > 1e-6f) b / ay else Float.MAX_VALUE
    val t = min(tx, ty)
    if (c <= 0f || t * ax <= a - c || t * ay <= b - c) return t
    // Treffer im Eckbereich: Strahl mit dem Eckkreis schneiden.
    val ox = a - c
    val oy = b - c
    val bb = ax * ox + ay * oy
    val disc = bb * bb - (ox * ox + oy * oy - c * c)
    return bb + sqrt(disc.coerceAtLeast(0f))
}

/**
 * Rundrechteck mit welligem Rand: r(θ) = r_Rundrechteck(θ) + [amplitude]·sin(waves·θ − [phase]).
 * Wächst [phase], wandern die Wellen im Uhrzeigersinn (θ wächst im Bildschirm-Koordinatensystem
 * im Uhrzeigersinn). Bei amplitude = 0 ist das Ergebnis das reine Rundrechteck.
 */
fun wavyPath(size: Size, corner: Float, amplitude: Float, phase: Float, waves: Int = WAVE_COUNT): Path {
    val a = size.width / 2f
    val b = size.height / 2f
    val c = corner.coerceIn(0f, min(a, b))
    val path = Path()
    for (i in 0 until SAMPLES) {
        val theta = (2.0 * PI * i / SAMPLES).toFloat()
        val dx = cos(theta)
        val dy = sin(theta)
        val r = roundedRectRadius(a, b, c, dx, dy) + amplitude * sin(waves * theta - phase)
        val x = a + r * dx
        val y = b + r * dy
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** Momentaufnahme der welligen Form (für den Schatten per graphicsLayer; eine neue Instanz mit
 * anderen Werten lässt den Outline-Cache neu berechnen). */
data class WavyShape(
    val corner: Float,
    val amplitude: Float,
    val phase: Float,
    val waves: Int = WAVE_COUNT,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(wavyPath(size, corner, amplitude, phase, waves))
}
