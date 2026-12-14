package com.twaldow.koe.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ladeanzeige mit morphender Form (Ersatz für den Standard-Spinner, spec-v1.md §4 "Motion"):
 * eine Fläche, die dreht und dabei zwischen Kreis und abgerundetem Quadrat wechselt. Material3
 * 1.4.0 bietet den echten Expressive-`LoadingIndicator` noch nicht öffentlich an - diese
 * Variante ist ein Platzhalter mit ähnlichem Verhalten und lässt sich später 1:1 ersetzen.
 * Bei "Animationen entfernen" bleibt die Form stehen.
 */
@Composable
fun KoeLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 36.dp,
) {
    val transition = rememberInfiniteTransition(label = "loading")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "loadingRotation",
    )
    val morph by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse),
        label = "loadingMorph",
    )
    Canvas(modifier = modifier.size(size)) {
        val side = this.size.minDimension * (0.62f + 0.12f * morph)
        val corner = side * (0.5f - 0.28f * morph)
        rotate(rotation) {
            drawRoundRect(
                color = color,
                topLeft = Offset((this.size.width - side) / 2, (this.size.height - side) / 2),
                size = Size(side, side),
                cornerRadius = CornerRadius(corner, corner),
            )
        }
    }
}
