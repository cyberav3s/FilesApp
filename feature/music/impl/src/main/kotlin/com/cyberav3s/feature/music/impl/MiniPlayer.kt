package com.cyberav3s.feature.music.impl

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.media.MusicController
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class MiniPlayerViewModel @Inject constructor(private val controller: MusicController) : ViewModel() {
    val state = controller.state
    fun togglePlay() = controller.togglePlay()
    fun next() = controller.next()
    fun stop() = controller.stop()
}

@Composable
fun MiniPlayerHost(onOpen: () -> Unit, modifier: Modifier = Modifier, vm: MiniPlayerViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    if (!state.hasMedia) return
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (!vm.state.value.hasMedia) MiniPlayerAnchor.clear() } }
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val scope = rememberCoroutineScope()
    var dragX by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(1) }
    val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    Box(
        modifier.fillMaxWidth()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .onGloballyPositioned { c ->
                val root = c.findRootCoordinates()
                val top = c.positionInRoot().y
                MiniPlayerAnchor.update(c.size.width, (root.size.height - top).toInt().coerceAtLeast(c.size.height))
            }
            .graphicsLayer {
                translationX = dragX
                alpha = 1f - (kotlin.math.abs(dragX) / width).coerceIn(0f, 1f) * 0.8f
            }
            .pointerInput(Unit) {
                val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                detectHorizontalDragGestures(
                    onDragStart = { tracker.resetTracking() },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        dragX += delta
                    },
                    onDragCancel = { scope.launch { androidx.compose.animation.core.animate(dragX, 0f, animationSpec = spring()) { v, _ -> dragX = v } } },
                    onDragEnd = {
                        val velocity = tracker.calculateVelocity().x
                        scope.launch {
                            val far = kotlin.math.abs(dragX) > width * 0.3f || kotlin.math.abs(velocity) > 1500f
                            if (far) {
                                val dir = if (dragX != 0f) kotlin.math.sign(dragX) else kotlin.math.sign(velocity)
                                androidx.compose.animation.core.animate(dragX, dir * width, animationSpec = tween(180)) { v, _ -> dragX = v }
                                vm.stop()
                                dragX = 0f
                            } else androidx.compose.animation.core.animate(dragX, 0f, animationSpec = spring()) { v, _ -> dragX = v }
                        }
                    },
                )
            }
            .clip(shape).background(colors.surface).border(1.dp, colors.border, shape)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.mini_open)) { MiniPlayerAnchor.markOpen(); onOpen() },
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 6.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FileTile(FilesIcons.Music, size = 38.dp, iconSize = 18.dp, tint = com.cyberav3s.core.ui.kindTint(com.cyberav3s.core.model.FileKind.Audio))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(state.title, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.artist ?: stringResource(R.string.np_unknown_artist), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilesIconButton(if (state.isPlaying) FilesIcons.Pause else FilesIcons.Play, stringResource(if (state.isPlaying) R.string.np_pause else R.string.np_play), vm::togglePlay, modifier = Modifier.size(36.dp))
            FilesIconButton(FilesIcons.Next, stringResource(R.string.np_next), vm::next, modifier = Modifier.size(36.dp))
        }
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(2.dp).background(colors.brand))
    }
}
