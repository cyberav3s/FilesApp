package com.cyberav3s.feature.video.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.media.InAppPip
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun InAppPipHost(onExpand: (String) -> Unit, modifier: Modifier = Modifier) {
    val session by InAppPip.session.collectAsStateWithLifecycle()
    val s = session ?: return
    val player = s.player
    var playing by remember(player) { mutableStateOf(player.isPlaying) }
    var controls by remember(player) { mutableStateOf(true) }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                mediaItem?.mediaId?.let(InAppPip::updatePath)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(controls, playing) { if (controls && playing) { delay(2500); controls = false } }

    val width = 200.dp
    val height = width * PIP_HEIGHT / PIP_WIDTH

    BoxWithConstraints(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp)) {
        val density = LocalDensity.current
        val maxX = with(density) { (maxWidth - width).toPx() }.coerceAtLeast(0f)
        val maxY = with(density) { (maxHeight - height).toPx() }.coerceAtLeast(0f)
        val pos = dragPos ?: Offset(maxX, maxY * 0.62f)
        Box(
            Modifier
                .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                .size(width, height)
                .shadow(16.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .pointerInput(maxX, maxY) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val cur = dragPos ?: pos
                        dragPos = Offset((cur.x + drag.x).coerceIn(0f, maxX), (cur.y + drag.y).coerceIn(0f, maxY))
                    }
                }
                .pointerInput(Unit) { detectTapGestures(onTap = { controls = !controls }, onDoubleTap = { onExpand(InAppPip.currentPath() ?: s.path) }) },
        ) {
            AndroidView(
                factory = { c ->
                    PlayerView(c).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                update = { it.player = player },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
            AnimatedVisibility(controls, Modifier.fillMaxSize(), enter = fadeIn(), exit = fadeOut()) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))) {
                    PipButton(FilesIcons.Fullscreen, stringResource(R.string.pip_expand), Modifier.align(Alignment.TopStart)) {
                        onExpand(InAppPip.currentPath() ?: s.path)
                    }
                    PipButton(FilesIcons.Close, stringResource(R.string.pip_close), Modifier.align(Alignment.TopEnd)) { InAppPip.close() }
                    PipButton(
                        if (playing) FilesIcons.Pause else FilesIcons.Play,
                        stringResource(if (playing) R.string.video_pause else R.string.video_play),
                        Modifier.align(Alignment.Center), size = 44,
                    ) { if (player.isPlaying) player.pause() else player.play(); controls = true }
                }
            }
        }
    }
}

@Composable
private fun PipButton(icon: Int, description: String, modifier: Modifier, size: Int = 36, onClick: () -> Unit) {
    Box(
        modifier.padding(4.dp).size(size.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { FilesIcon(icon, description, Modifier.size((size * 0.55f).dp), tint = Color.White) }
}

internal const val PIP_WIDTH = 4
internal const val PIP_HEIGHT = 3
