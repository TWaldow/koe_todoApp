package com.twaldow.koe.ui.common

import android.animation.ValueAnimator
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset

/**
 * Zentrale Motion-Regeln (spec-v1.md §4 "Motion"): Animationen nur bei Zustandswechseln, die
 * Liste bleibt ruhig. Ist in den Systemeinstellungen "Animationen entfernen" aktiv
 * (ANIMATOR_DURATION_SCALE = 0), liefert [animationsEnabled] false und alle Helfer unten
 * ersetzen Springs durch kurze Fades/Tweens - Aufrufer müssen das nie selbst prüfen.
 */
@Composable
fun animationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

/** Dauer des Ersatz-Fades bei "Animationen entfernen". */
private const val REDUCED_MS = 100

/** Räumliche Bewegung/Formwechsel (Größe, Position, Form): expressiver Spring des Themes
 * (expressiv gefedert; `MotionScheme.expressive()` ist in Material3 1.4.0 noch nicht öffentlich, daher eigene Werte), bei "Animationen entfernen" ein kurzer Tween. */
@Composable
fun <T> spatialSpec(): FiniteAnimationSpec<T> =
    if (animationsEnabled()) spring(dampingRatio = 0.75f, stiffness = 380f) else tween(REDUCED_MS)

/** "Bubbly" expressiver Spring (M3-Expressive-Stil, eigene Werte): deutliches Überschwingen für
 * das Teilen in Senden/Abbrechen und das Mülleimer-Ziel; bei "Animationen entfernen" ein Tween. */
@Composable
fun <T> bubblySpec(): FiniteAnimationSpec<T> =
    if (animationsEnabled()) spring(dampingRatio = 0.45f, stiffness = 320f) else tween(REDUCED_MS)

/** Schnelles, kaum überschwingendes "Einsaugen" (Button schrumpft in den Mülleimer). */
@Composable
fun <T> suckSpec(): FiniteAnimationSpec<T> =
    if (animationsEnabled()) spring(dampingRatio = 0.9f, stiffness = 420f) else tween(REDUCED_MS)
/** Nicht-räumliche Änderungen (Farbe, Alpha): kräftig gedämpfter Spring (ohne Überschwingen) bzw. kurzer Tween. */
@Composable
fun <T> effectsSpec(): FiniteAnimationSpec<T> =
    if (animationsEnabled()) spring(dampingRatio = 1f, stiffness = 1600f) else tween(REDUCED_MS)

/** Kurzer, bounce-freier Tween (< 300 ms) für Zustandswechsel wie das Abhaken. */
@Composable
fun <T> quickSpec(durationMs: Int = 220): FiniteAnimationSpec<T> =
    tween(if (animationsEnabled()) durationMs else REDUCED_MS, easing = FastOutSlowInEasing)

/** Positionswechsel von Listenzeilen: gleiten ohne Federn (die Liste bleibt ruhig). */
@Composable
fun listPlacementSpec(): FiniteAnimationSpec<IntOffset> = quickSpec(260)

/** Hub wächst aus der Kapsel: Spring-Expand von oben + Fade; bei "Animationen entfernen"
 * nur ein Fade. */
@Composable
fun hubEnter(): EnterTransition =
    if (animationsEnabled()) {
        fadeIn(tween(220)) + expandVertically(animationSpec = spatialSpec(), expandFrom = Alignment.Top)
    } else {
        fadeIn(tween(REDUCED_MS))
    }

@Composable
fun hubExit(): ExitTransition =
    if (animationsEnabled()) {
        fadeOut(tween(180)) + shrinkVertically(animationSpec = spatialSpec(), shrinkTowards = Alignment.Top)
    } else {
        fadeOut(tween(REDUCED_MS))
    }

/** Wellen-Rand des Aufnahme-Buttons einblenden: ruhig, ohne Überschwingen. */
@Composable
fun <T> waveInSpec(): FiniteAnimationSpec<T> = tween(450, easing = FastOutSlowInEasing)

/** Wellen beruhigen sich zum Kreis (Fixieren, Senden, Abbrechen, Verwerfen). */
@Composable
fun <T> waveOutSpec(): FiniteAnimationSpec<T> = tween(300, easing = FastOutSlowInEasing)

/** Wellen-Rand nur ohne "Animationen entfernen" (sonst bleibt der Button ein statischer Kreis). */
@Composable
fun wavesEnabled(): Boolean = animationsEnabled()
