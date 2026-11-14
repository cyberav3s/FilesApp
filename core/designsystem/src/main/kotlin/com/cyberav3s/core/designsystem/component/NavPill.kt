package com.cyberav3s.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.motion.FilesMotion
import com.cyberav3s.core.designsystem.motion.reduceMotion
import com.cyberav3s.core.designsystem.theme.FilesTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

data class NavPillItem(val icon: Int, val label: String)

private val ItemWidth = 64.dp
private val ItemHeight = 48.dp
private val Inset = 5.dp

@Composable
fun FilesNavPill(
    items: List<NavPillItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    val colors = FilesTheme.colors
    val dark = colors.isDark
    val shape = RoundedCornerShape(50)
    val reduced = reduceMotion
    val glass = if (dark) Color(0x80383840) else Color(0xB3FFFFFF)
    val active = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.07f)
    val activeLine = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)
    val rim = Brush.verticalGradient(
        if (dark) listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f))
        else listOf(Color.White, Color.Black.copy(alpha = 0.08f)),
    )
    val pillX by animateDpAsState(
        targetValue = ItemWidth * selectedIndex.coerceAtLeast(0),
        animationSpec = if (reduced) snap() else tween(FilesMotion.TAB_SWITCH, easing = FilesMotion.EaseOut),
        label = "nav-pill",
    )
    val surface = Modifier
        .shadow(elevation = 18.dp, shape = shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
        .clip(shape)
        .let { m ->
            if (hazeState != null) m.hazeEffect(
                state = hazeState,
                style = HazeStyle(backgroundColor = colors.bgApp, tints = listOf(HazeTint(glass)), blurRadius = 24.dp, noiseFactor = 0.08f),
            ) else m.background(glass)
        }
        .border(1.dp, rim, shape)
    Box(modifier.then(surface).padding(Inset)) {
        if (selectedIndex >= 0) Box(
            Modifier.offset(x = pillX).width(ItemWidth).height(ItemHeight).clip(shape).background(active).border(1.dp, activeLine, shape),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val tint by animateColorAsState(
                    if (selected) colors.textPrimary else colors.textSecondary,
                    if (reduced) snap() else tween(FilesMotion.TAB_SWITCH), label = "nav-tint",
                )
                Box(
                    modifier = Modifier
                        .width(ItemWidth)
                        .height(ItemHeight)
                        .clip(shape)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                    contentAlignment = Alignment.Center,
                ) {
                    FilesIcon(id = item.icon, contentDescription = item.label, tint = tint, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}
