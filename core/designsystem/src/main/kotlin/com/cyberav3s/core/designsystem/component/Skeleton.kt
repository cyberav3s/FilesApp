package com.cyberav3s.core.designsystem.component

import com.cyberav3s.core.designsystem.motion.reduceMotion
import com.cyberav3s.core.designsystem.motion.FilesMotion
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, cornerRadius: Dp = 8.dp) {
    val alpha = if (reduceMotion) 0.7f else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(FilesMotion.SKELETON_PULSE, easing = FilesMotion.EaseInOut), RepeatMode.Reverse),
            label = "skeleton-alpha",
        ).value
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .alpha(alpha)
            .background(FilesTheme.colors.surface),
    )
}
