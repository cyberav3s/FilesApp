package com.cyberav3s.core.designsystem.motion

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf


object FilesMotion {
    val EaseOut = LinearOutSlowInEasing
    val EaseIn = FastOutLinearInEasing
    val EaseInOut = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    const val TAB_SWITCH = 250
    const val PLAYER_OPEN = 450
    const val SHEET_IN = 300
    const val SHEET_OUT = 200
    const val IMAGE_ZOOM = 350
    const val SKELETON_PULSE = 550
    const val PROGRESS_STEP = 750
    const val RADAR = 1_400
    const val CONTROLS_IN = 300
    const val CONTROLS_OUT = 200
    const val CONTROLS_HIDE_AFTER = 3_000L
    const val PLAY_PAUSE = 250
    const val SHAKE_STEP = 70
    const val SHAKE_DISTANCE = 12f
    const val REDUCED = 150

    fun enter(duration: Int, reduced: Boolean): FiniteAnimationSpec<Float> = if (reduced) tween(REDUCED) else tween(duration, easing = EaseOut)
    fun exit(duration: Int, reduced: Boolean): FiniteAnimationSpec<Float> = if (reduced) tween(REDUCED) else tween(duration, easing = EaseIn)
    fun linear(duration: Int, reduced: Boolean): FiniteAnimationSpec<Float> = if (reduced) tween(REDUCED) else tween(duration, easing = LinearEasing)
}

val LocalReduceMotion = staticCompositionLocalOf { false }

val reduceMotion: Boolean
    @Composable @ReadOnlyComposable get() = LocalReduceMotion.current
