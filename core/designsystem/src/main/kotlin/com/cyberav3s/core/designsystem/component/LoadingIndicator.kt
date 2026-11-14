package com.cyberav3s.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.motion.reduceMotion
import com.cyberav3s.core.designsystem.theme.FilesTheme
import kotlin.math.PI
import kotlin.math.cos

private const val CYCLE_MS = 1200
private val ORDER = intArrayOf(0, 1, 3, 2)

@Composable
fun FilesLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    color: Color = FilesTheme.colors.brand,
    contentDescription: String? = null,
) {
    val reduced = reduceMotion
    val transition = rememberInfiniteTransition(label = "files-loader")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "files-loader-phase",
    )
    Canvas(
        modifier
            .size(size)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                if (contentDescription != null) this.contentDescription = contentDescription
            },
    ) {
        val gap = this.size.minDimension * 0.12f
        val cell = (this.size.minDimension - gap) / 2f
        val radius = CornerRadius(cell * 0.32f)
        for (slot in 0 until 4) {
            val index = ORDER[slot]
            val col = index % 2
            val row = index / 2
            val strength = if (reduced) 0.75f else {
                val d = ((phase - slot / 4f) % 1f + 1f) % 1f
                val wave = (cos(d * 2f * PI.toFloat()) + 1f) / 2f
                wave * wave
            }
            val scale = 0.72f + 0.28f * strength
            val s = cell * scale
            val left = col * (cell + gap) + (cell - s) / 2f
            val top = row * (cell + gap) + (cell - s) / 2f
            drawRoundRect(
                color = color.copy(alpha = color.alpha * (0.22f + 0.78f * strength)),
                topLeft = Offset(left, top),
                size = Size(s, s),
                cornerRadius = radius,
            )
        }
    }
}

@Composable
fun FilesLoadingState(
    modifier: Modifier = Modifier,
    label: String? = null,
    size: Dp = 36.dp,
) {
    val colors = FilesTheme.colors
    Box(modifier.fillMaxSize().padding(bottom = 48.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FilesLoadingIndicator(size = size, contentDescription = label)
            if (label != null) Text(
                label,
                Modifier.padding(horizontal = 32.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
