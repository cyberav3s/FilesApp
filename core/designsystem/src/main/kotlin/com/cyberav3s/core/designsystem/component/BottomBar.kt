package com.cyberav3s.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.motion.FilesMotion
import com.cyberav3s.core.designsystem.motion.reduceMotion
import com.cyberav3s.core.designsystem.theme.FilesTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val BottomBarHeight = 64.dp

@Composable
fun FilesBottomBar(
    items: List<NavPillItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    val colors = FilesTheme.colors
    val dark = colors.isDark
    val reduced = reduceMotion
    val base = colors.bgApp
    val glass = Brush.verticalGradient(listOf(base.copy(alpha = if (dark) 0.55f else 0.6f), base.copy(alpha = if (dark) 0.85f else 0.9f)))
    val hairline = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
    val active = if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)

    val surface = Modifier
        .let { m ->
            if (hazeState != null) m.hazeEffect(
                state = hazeState,
                style = HazeStyle(backgroundColor = base, tints = listOf(HazeTint(base.copy(alpha = 0.2f))), blurRadius = 24.dp, noiseFactor = 0.05f),
            ) else m
        }
        .background(glass)
        .drawBehind { drawLine(hairline, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }

    Column(modifier.fillMaxWidth().then(surface)) {
        Row(
            Modifier.fillMaxWidth().height(BottomBarHeight).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val tint by animateColorAsState(
                    if (selected) colors.textPrimary else colors.textTertiary,
                    if (reduced) snap() else tween(FilesMotion.TAB_SWITCH), label = "bar-tint",
                )
                val indicator by animateFloatAsState(
                    if (selected) 1f else 0f,
                    if (reduced) snap() else tween(FilesMotion.TAB_SWITCH, easing = FilesMotion.EaseOut), label = "bar-indicator",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .height(BottomBarHeight)
                        .clip(RoundedCornerShape(16.dp))
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.width(56.dp).height(30.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.matchParentSize()
                                .graphicsLayer { alpha = indicator; scaleX = 0.6f + 0.4f * indicator }
                                .clip(RoundedCornerShape(50))
                                .background(active),
                        )
                        FilesIcon(id = item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}
