package com.twaldow.koe.ui.common

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback

private const val PRESS_SCALE = 0.98f

/**
 * Tipp-/Halte-Feedback fuer Listenzeilen: dezentes Skalieren beim Druecken/Halten, das beim
 * Loslassen weich zurueckgeht - keine Zieh-/Scroll-Bewegung mehr (war vorher moeglich, aber
 * nicht gewollt). Tippen (Loslassen vor der Long-Press-Schwelle) ruft [onTap], Halten bis zur
 * Schwelle ruft [onHeld]. Die Geste wird erst nach Erreichen der Long-Press-Schwelle uebernommen
 * (ueber [waitForUpOrCancellation], das bei Konsum durch einen Scroll-Vorfahren selbst abbricht),
 * damit normales Scrollen/Pull-to-Refresh der Liste unangetastet bleibt.
 *
 * Wichtig: Der [AwaitPointerEventScope] (Empfaenger von [awaitEachGesture]) hat eine eigene
 * `withTimeout`-Memberfunktion, die bei Ablauf eine [PointerEventTimeoutCancellationException]
 * wirft - NICHT die kotlinx.coroutines-Variante mit TimeoutCancellationException. Falsch
 * gefangen, laeuft die Exception ungefangen durch und bricht die ganze Geste ab (Bug: langes
 * Halten tat nichts mehr).
 */
@Composable
fun Modifier.floatingPress(onTap: () -> Unit, onHeld: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed) PRESS_SCALE else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "floatingPressScale",
    )

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(onTap, onHeld) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                val longPressed = try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        val up = waitForUpOrCancellation()
                        if (up != null) onTap()
                        false
                    }
                } catch (e: PointerEventTimeoutCancellationException) {
                    true
                }

                if (longPressed) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    waitForUpOrCancellation()
                    onHeld()
                }
                isPressed = false
            }
        }
}
