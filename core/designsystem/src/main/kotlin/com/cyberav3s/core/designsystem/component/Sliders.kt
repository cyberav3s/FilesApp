package com.cyberav3s.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
fun FilesSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    trackHeight: Dp = 4.dp,
    thumbSize: Dp = 16.dp,
    description: String = "",
) {
    val colors = FilesTheme.colors
    var width by remember { mutableIntStateOf(1) }
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)
    Box(
        modifier.fillMaxWidth().height(20.dp).onSizeChanged { width = it.width.coerceAtLeast(1) }
            .semantics { contentDescription = description }
            .pointerInput(Unit) { detectTapGestures { o -> change((o.x / width).coerceIn(0f, 1f)); finished?.invoke() } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> change((o.x / width).coerceIn(0f, 1f)) },
                    onDragEnd = { finished?.invoke() }, onDragCancel = { finished?.invoke() },
                ) { c, _ -> c.consume(); change((c.position.x / width).coerceIn(0f, 1f)) }
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val th = trackHeight.toPx(); val r = thumbSize.toPx() / 2
            val cy = size.height / 2
            val v = value.coerceIn(0f, 1f)
            drawRoundRect(colors.iconChip, Offset(0f, cy - th / 2), Size(size.width, th), CornerRadius(th / 2))
            drawRoundRect(colors.brand, Offset(0f, cy - th / 2), Size(size.width * v, th), CornerRadius(th / 2))
            drawCircle(Color.White, r, Offset((size.width * v).coerceIn(r, size.width - r), cy))
        }
    }
}

@Composable
fun FilesVerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 120.dp,
    description: String = "",
) {
    val colors = FilesTheme.colors
    var px by remember { mutableIntStateOf(1) }
    val change by rememberUpdatedState(onValueChange)
    Box(
        modifier.size(width = 28.dp, height = height).onSizeChanged { px = it.height.coerceAtLeast(1) }
            .semantics { contentDescription = description }
            .pointerInput(Unit) { detectTapGestures { o -> change(1f - (o.y / px).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) { detectVerticalDragGestures { c, _ -> c.consume(); change(1f - (c.position.y / px).coerceIn(0f, 1f)) } },
    ) {
        Canvas(Modifier.size(width = 28.dp, height = height)) {
            val th = 4.dp.toPx(); val r = 7.dp.toPx()
            val cx = size.width / 2
            val v = value.coerceIn(0f, 1f)
            val y = (size.height * (1f - v)).coerceIn(r, size.height - r)
            drawRoundRect(colors.iconChip, Offset(cx - th / 2, 0f), Size(th, size.height), CornerRadius(th / 2))
            drawRoundRect(colors.brand, Offset(cx - th / 2, y), Size(th, size.height - y), CornerRadius(th / 2))
            drawCircle(Color.White, r, Offset(cx, y))
        }
    }
}
