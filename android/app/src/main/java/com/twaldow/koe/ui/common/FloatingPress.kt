package com.twaldow.koe.ui.common

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.math.abs

private const val PRESS_SCALE = 1.02f
private const val IDLE_SHADOW_DP = 2f
private const val PRESS_SHADOW_DP = 10f
private const val RUBBER_BAND_FACTOR = 0.5f
private const val MAX_DRAG_DP = 24f
private const val DRAG_SLOP_DP = 8f
private const val FLOAT_AMPLITUDE_DP = 1.5f

/**
 * Tipp-/Halte-Feedback fuer Listenzeilen. Kurzer Tap: kurzer "Schweben"-Akzent (Hochskalieren
 * + Schatten), dann [onTap]. Langes Halten: Zeile hebt sich an und floatet leicht; zieht man
 * dabei, folgt sie gedaempft dem Finger (Gummiband) und federt beim Loslassen zurueck. Nur ein
 * Halten OHNE nennenswerte Bewegung ruft beim Loslassen [onHeld] - gezogen wird also nie ins
 * Bearbeiten-Formular gesprungen. Die Geste wird erst nach Erreichen der Long-Press-Schwelle
 * uebernommen (ueber [waitForUpOrCancellation], das bei Konsum durch einen Scroll-Vorfahren
 * selbst abbricht), damit normales Scrollen der Liste unangetastet bleibt. Respektiert die
 * System-Einstellung "Animationen entfernen" (dann nur Skalierung/Schatten, keine Bewegung).
 */
@Composable
fun Modifier.floatingPress(onTap: () -> Unit, onHeld: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = remember { !ValueAnimator.areAnimatorsEnabled() }

    var isPressed by remember { mutableStateOf(false) }
    var isHeld by remember { mutableStateOf(false) }
    var liveDragPx by remember { mutableFloatStateOf(0f) }
    val releaseSpring = remember { Animatable(0f) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed || isHeld) PRESS_SCALE else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "floatingPressScale",
    )
    val shadow by animateFloatAsState(
        targetValue = if (isPressed || isHeld) PRESS_SHADOW_DP else IDLE_SHADOW_DP,
        animationSpec = spring(),
        label = "floatingPressShadow",
    )
    val infiniteFloat = rememberInfiniteTransition(label = "floatingPressIdleFloat")
    val idleFloatDp by infiniteFloat.animateFloat(
        initialValue = 0f,
        targetValue = if (reduceMotion || !isHeld) 0f else FLOAT_AMPLITUDE_DP,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "floatingPressIdleFloatValue",
    )

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = liveDragPx + releaseSpring.value + idleFloatDp.dp.toPx()
            shadowElevation = shadow
        }
        .pointerInput(onTap, onHeld) {
            val maxDragPx = MAX_DRAG_DP.dp.toPx()
            val slopPx = DRAG_SLOP_DP.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                val longPressed = try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) {
                        val up = waitForUpOrCancellation()
                        if (up != null) onTap()
                        false
                    }
                } catch (e: TimeoutCancellationException) {
                    true
                }

                if (longPressed) {
                    if (!reduceMotion) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    isHeld = true
                    var totalDrag = 0f
                    drag(down.id) { change ->
                        val dy = change.positionChange().y
                        totalDrag += abs(dy)
                        change.consume()
                        liveDragPx = (liveDragPx + dy * RUBBER_BAND_FACTOR).coerceIn(-maxDragPx, maxDragPx)
                    }
                    isHeld = false
                    val startValue = liveDragPx
                    liveDragPx = 0f
                    scope.launch {
                        releaseSpring.snapTo(startValue)
                        releaseSpring.animateTo(
                            0f,
                            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                        )
                    }
                    if (totalDrag < slopPx) onHeld()
                }
                isPressed = false
            }
        }
}
