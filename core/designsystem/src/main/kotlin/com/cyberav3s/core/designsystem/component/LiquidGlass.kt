package com.cyberav3s.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.theme.FilesTheme
import dev.chrisbanes.haze.HazeState
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassEffect

/** Provides the screen's shared [HazeState] (used by [FilesBottomBar]). */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Provides the app's shared Vitro [GlassBackdrop] so floating controls render real AGSL Liquid Glass. */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/**
 * Applies Apple's Liquid Glass material using **Vitro** (`io.github.itshedimisawi:vitro`),
 * with [liquidGlassSurface] fallback if no [GlassBackdrop] is in scope (e.g. previews).
 */
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    backdrop: GlassBackdrop? = null,
    glass: Glass = Glass.Regular.interactive(),
): Modifier = composed {
    if (backdrop != null) {
        this.glassEffect(
            backdrop = backdrop,
            glass = glass,
            shape = shape,
        )
    } else {
        this.liquidGlassSurface(shape = shape)
    }
}

/**
 * Vitro-calibrated translucent Liquid Glass surface safe for separate Android windows
 * (`Dialog`, `DropdownMenu` / `Popup`), where `positionInRoot()` cannot align with an Activity-window
 * [GlassBackdrop].
 */
fun Modifier.liquidGlassSurface(
    shape: CornerBasedShape,
    elevation: Dp = 20.dp,
    darkAlpha: Float = 0.88f,
    lightAlpha: Float = 0.90f,
): Modifier = composed {
    val colors = FilesTheme.colors
    val dark = colors.isDark
    val fillBrush = Brush.verticalGradient(
        colors = if (dark) {
            listOf(
                Color(0xFF2E2E34).copy(alpha = (darkAlpha + 0.02f).coerceAtMost(1f)),
                Color(0xFF18181D).copy(alpha = darkAlpha),
                Color(0xFF121216).copy(alpha = (darkAlpha + 0.04f).coerceAtMost(1f)),
            )
        } else {
            listOf(
                Color.White.copy(alpha = (lightAlpha + 0.04f).coerceAtMost(1f)),
                Color(0xFFF6F7FA).copy(alpha = lightAlpha),
                Color(0xFFECEFF4).copy(alpha = (lightAlpha + 0.04f).coerceAtMost(1f)),
            )
        },
    )
    val specularBorder = Brush.linearGradient(
        colors = if (dark) {
            listOf(
                Color.White.copy(alpha = 0.36f),
                Color.White.copy(alpha = 0.11f),
                Color.White.copy(alpha = 0.05f),
                Color.White.copy(alpha = 0.22f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.96f),
                Color.Black.copy(alpha = 0.08f),
                Color.Black.copy(alpha = 0.05f),
                Color.White.copy(alpha = 0.78f),
            )
        },
    )
    this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.55f else 0.14f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.65f else 0.18f),
        )
        .clip(shape)
        .background(fillBrush, shape)
        .drawBehind {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (dark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = (size.height * 0.28f).coerceAtLeast(1f),
                ),
            )
            val inset = 18.dp.toPx().coerceAtMost(size.width * 0.2f)
            drawRoundRect(
                color = if (dark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.85f),
                topLeft = Offset(inset, 1.dp.toPx()),
                size = Size((size.width - inset * 2).coerceAtLeast(0f), 1.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
        }
        .border(1.dp, specularBorder, shape)
}

/**
 * Anchored Liquid Glass popup menu rendered from the trigger icon's position.
 */
@Composable
fun FilesLiquidGlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = DpOffset((-8).dp, 4.dp),
        shape = shape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = null,
    ) {
        Box(modifier = modifier.widthIn(min = 216.dp).liquidGlassSurface(shape = shape)) {
            Column(
                modifier = Modifier.padding(vertical = 6.dp),
                content = content,
            )
        }
    }
}

@Composable
fun FilesLiquidGlassMenuItem(
    text: String,
    icon: Int,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    val colors = FilesTheme.colors
    val fg = if (destructive) colors.danger else colors.textPrimary
    val iconTint = if (destructive) colors.danger else colors.textSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(20.dp), tint = iconTint)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = fg,
            maxLines = 1,
        )
    }
}
