package com.cyberav3s.feature.video.impl

import androidx.compose.foundation.layout.offset
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.ui.formatDuration
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class HudKind { Brightness, Volume }
private data class Hud(val kind: HudKind, val level: Float)

internal class PlayerActions(
    val onBack: () -> Unit,
    val onRotate: () -> Unit,
    val onPip: () -> Unit,
    val onSpeed: () -> Unit,
    val onSubtitles: () -> Unit,
    val onAudio: () -> Unit,
    val onMore: () -> Unit,
    val onAspect: () -> Unit,
    val onMute: () -> Unit = {},
)

@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun PlayerArea(
    vm: VideoViewModel,
    state: VideoUiState,
    preview: Bitmap?,
    title: String,
    fullscreen: Boolean,
    controlsEnabled: Boolean,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val colors = FilesTheme.colors
    val context = LocalContext.current
    val activity = context.findActivity()
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val s by rememberUpdatedState(state)

    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var unlockVisible by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf<Hud?>(null) }
    var seekTarget by remember { mutableStateOf<Long?>(null) }
    var box by remember { mutableStateOf(IntSize(1, 1)) }

    LaunchedEffect(controlsVisible, state.isPlaying, interaction, locked) {
        if (controlsVisible && state.isPlaying && !locked) { delay(3000); controlsVisible = false }
    }
    LaunchedEffect(hud) { if (hud != null) { delay(900); hud = null } }
    LaunchedEffect(unlockVisible) { if (unlockVisible) { delay(2500); unlockVisible = false } }

    fun brightness(): Float {
        val w = activity?.window?.attributes?.screenBrightness ?: -1f
        return if (w >= 0f) w else runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
    }

    Box(modifier.background(Color.Black).onSizeChanged { box = it }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val ratio = when (state.aspect) { AspectMode.Ratio16x9 -> 16f / 9f; AspectMode.Ratio4x3 -> 4f / 3f; else -> null }
            AndroidView(
                factory = { c -> PlayerView(c).apply { useController = false; setShutterBackgroundColor(android.graphics.Color.BLACK) } },
                update = { v ->
                    v.player = vm.player
                    v.resizeMode = when (state.aspect) {
                        AspectMode.Fill -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectMode.Stretch, AspectMode.Ratio16x9, AspectMode.Ratio4x3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                    v.keepScreenOn = state.isPlaying
                },
                onRelease = { it.player = null },
                modifier = if (ratio != null) Modifier.aspectRatio(ratio) else Modifier.fillMaxSize(),
            )
        }

        if (controlsEnabled) {
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(locked) {
                        detectTapGestures(
                            onTap = { if (locked) unlockVisible = !unlockVisible else controlsVisible = !controlsVisible },
                            onDoubleTap = { o -> if (!locked) vm.seekBy(if (o.x < size.width / 2f) -10_000 else 10_000) },
                        )
                    }
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        var axis = 0
                        var startPos = 0L; var accX = 0f; var accY = 0f; var startLevel = 0f; var left = true
                        detectDragGestures(
                            onDragStart = { o ->
                                axis = 0; accX = 0f; accY = 0f; startPos = s.positionMs; left = o.x < size.width / 2f
                                startLevel = if (left) brightness() else (audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                            },
                            onDragEnd = { if (axis == 1) { seekTarget?.let(vm::seekTo); seekTarget = null; vm.requestPreview(null) } },
                            onDragCancel = { seekTarget = null; vm.requestPreview(null) },
                        ) { change, drag ->
                            change.consume()
                            if (axis == 0 && abs(drag.x) + abs(drag.y) > 2f) axis = if (abs(drag.x) > abs(drag.y)) 1 else if (left) 2 else 3
                            when (axis) {
                                1 -> if (s.durationMs > 0) {
                                    accX += drag.x
                                    val span = minOf(s.durationMs, 180_000L)
                                    val target = (startPos + (accX / size.width * span).toLong()).coerceIn(0, s.durationMs)
                                    seekTarget = target; vm.requestPreview(target)
                                }
                                2 -> {
                                    accY += drag.y
                                    val level = (startLevel - accY / size.height * 1.2f).coerceIn(0.02f, 1f)
                                    activity?.window?.let { w -> w.attributes = w.attributes.also { a -> a.screenBrightness = level } }
                                    hud = Hud(HudKind.Brightness, level)
                                }
                                3 -> {
                                    accY += drag.y
                                    val level = (startLevel - accY / size.height * 1.2f).coerceIn(0f, 1f)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).roundToInt(), 0)
                                    hud = Hud(HudKind.Volume, level)
                                }
                            }
                        }
                    },
            )

            AnimatedVisibility(
                controlsVisible && !locked,
                enter = fadeIn(com.cyberav3s.core.designsystem.motion.FilesMotion.enter(com.cyberav3s.core.designsystem.motion.FilesMotion.CONTROLS_IN, com.cyberav3s.core.designsystem.motion.reduceMotion)),
                exit = fadeOut(com.cyberav3s.core.designsystem.motion.FilesMotion.exit(com.cyberav3s.core.designsystem.motion.FilesMotion.CONTROLS_OUT, com.cyberav3s.core.designsystem.motion.reduceMotion)),
            ) {
                Controls(
                    state = state, title = title, fullscreen = fullscreen,
                    onInteract = { interaction++ },
                    onLock = { locked = true; controlsVisible = false; unlockVisible = true },
                    vm = vm, actions = actions,
                )
            }

            seekTarget?.let { target ->
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(160.dp, 90.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C1C1C))) {
                        if (preview != null) Image(preview.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    val delta = target - state.positionMs
                    Text(
                        "${formatDuration(target, forceHours = true)} · ${if (delta >= 0) "+" else "-"}${formatDuration(abs(delta))}",
                        style = MaterialTheme.typography.bodyLarge, color = Color.White,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            hud?.let { h ->
                LevelHud(
                    icon = if (h.kind == HudKind.Brightness) FilesIcons.Brightness else FilesIcons.Volume, level = h.level,
                    description = stringResource(if (h.kind == HudKind.Brightness) R.string.video_brightness else R.string.video_volume),
                    modifier = Modifier.align(if (h.kind == HudKind.Brightness) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 36.dp),
                )
            }

            if (locked) {
                AnimatedVisibility(unlockVisible, Modifier.align(Alignment.CenterStart), enter = fadeIn(), exit = fadeOut()) {
                    Row(Modifier.padding(start = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                                .clickable(role = Role.Button) { locked = false; controlsVisible = true; interaction++ },
                            contentAlignment = Alignment.Center,
                        ) { FilesIcon(FilesIcons.LockRound, stringResource(R.string.video_unlock), Modifier.size(24.dp), tint = Color.White) }
                        Text(stringResource(R.string.video_tap_to_unlock), style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            }

            var audioNote by remember(state.unsupportedAudio, state.currentIndex) { mutableStateOf(state.unsupportedAudio != null) }
            LaunchedEffect(audioNote) { if (audioNote) { delay(6000); audioNote = false } }
            AnimatedVisibility(audioNote && state.unsupportedAudio != null, Modifier.align(Alignment.TopCenter).padding(top = if (fullscreen) 24.dp else 56.dp), enter = fadeIn(), exit = fadeOut()) {
                Row(
                    Modifier.padding(horizontal = 24.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilesIcon(FilesIcons.Mute, null, Modifier.size(18.dp), tint = Color.White)
                    Text(stringResource(R.string.video_audio_unsupported, state.unsupportedAudio.orEmpty()), style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }

            if (state.buffering && !state.error) {
                val ring = if (fullscreen) 68.dp else 52.dp
                Box(Modifier.align(Alignment.Center).size(ring), contentAlignment = Alignment.Center) {
                    if (!(controlsVisible && !locked)) Box(Modifier.matchParentSize().clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)))
                    CircularProgressIndicator(
                        Modifier.matchParentSize(), color = colors.brand, strokeWidth = 3.dp,
                        trackColor = Color.White.copy(alpha = 0.15f),
                    )
                }
                Text(
                    listOf(stringResource(R.string.video_buffering), state.streamLabel).filter(String::isNotEmpty).joinToString(" "),
                    Modifier.align(Alignment.Center).offset(y = ring / 2 + 24.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun Controls(
    state: VideoUiState, title: String, fullscreen: Boolean, onInteract: () -> Unit, onLock: () -> Unit,
    vm: VideoViewModel, actions: PlayerActions,
) {
    val white = Color.White
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(0.6f), Color.Transparent, Color.Transparent, Color.Black.copy(0.7f))))) {
        if (fullscreen) {
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIconButton(FilesIcons.Back, stringResource(R.string.video_back), { onInteract(); actions.onBack() }, tint = white)
                Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = white, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FilesIconButton(if (state.muted) FilesIcons.Mute else FilesIcons.Volume, stringResource(if (state.muted) R.string.video_unmute else R.string.video_mute), { onInteract(); actions.onMute() }, tint = white)
                FilesIconButton(FilesIcons.Subtitles, stringResource(R.string.video_subtitles), { onInteract(); actions.onSubtitles() }, tint = white)
                FilesIconButton(FilesIcons.Music, stringResource(R.string.video_audio), { onInteract(); actions.onAudio() }, tint = white)
                FilesIconButton(FilesIcons.More, stringResource(R.string.video_more), { onInteract(); actions.onMore() }, tint = white)
            }
        } else {
            Box(Modifier.align(Alignment.TopStart).padding(8.dp).size(36.dp).clip(CircleShape).clickable(role = Role.Button) { onInteract(); actions.onMute() }, contentAlignment = Alignment.Center) {
                FilesIcon(if (state.muted) FilesIcons.Mute else FilesIcons.Volume, stringResource(if (state.muted) R.string.video_unmute else R.string.video_mute), Modifier.size(22.dp), tint = white)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape).clickable(role = Role.Button) { onInteract(); actions.onRotate() }, contentAlignment = Alignment.Center) {
                FilesIcon(if (state.isPortraitVideo) FilesIcons.Fullscreen else FilesIcons.Rotate, stringResource(if (state.isPortraitVideo) R.string.video_fullscreen else R.string.video_rotate), Modifier.size(24.dp), tint = white)
            }
        }

        val big = fullscreen
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(if (big) 48.dp else 28.dp), verticalAlignment = Alignment.CenterVertically) {
            FilesIconButton(FilesIcons.Prev, stringResource(R.string.video_previous), { onInteract(); vm.previous() }, tint = white, iconSize = if (big) 36.dp else 28.dp)
            Box(
                Modifier.size(if (big) 68.dp else 52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(role = Role.Button) { onInteract(); vm.togglePlay() },
                contentAlignment = Alignment.Center,
            ) {
                FilesIcon(if (state.isPlaying) FilesIcons.Pause else FilesIcons.Play, stringResource(if (state.isPlaying) R.string.video_pause else R.string.video_play), Modifier.size(if (big) 36.dp else 28.dp), tint = white)
            }
            FilesIconButton(FilesIcons.Next, stringResource(R.string.video_next), { onInteract(); vm.next() }, tint = white, iconSize = if (big) 36.dp else 28.dp)
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (fullscreen) 24.dp else 16.dp).padding(bottom = if (fullscreen) 8.dp else 4.dp).then(if (fullscreen) Modifier.navigationBarsPadding() else Modifier)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(dragging?.let { (it * state.durationMs).toLong() } ?: state.positionMs, forceHours = true), style = MaterialTheme.typography.labelMedium, color = white)
                Text(formatDuration(state.durationMs, forceHours = true), style = MaterialTheme.typography.labelMedium, color = white)
            }
            FilesSlider(
                fraction, { onInteract(); dragging = it },
                onValueChangeFinished = { dragging?.let { vm.seekTo((it * state.durationMs).toLong()) }; dragging = null },
                description = stringResource(R.string.video_seek),
            )
            if (fullscreen) {
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilesIconButton(FilesIcons.LockRound, stringResource(R.string.video_lock), { onLock() }, tint = white, iconSize = 22.dp)
                    FilesIconButton(FilesIcons.Speed, stringResource(R.string.video_speed), { onInteract(); actions.onSpeed() }, tint = white, iconSize = 22.dp)
                    FilesIconButton(FilesIcons.Fullscreen, stringResource(R.string.video_aspect), { onInteract(); actions.onAspect() }, tint = white, iconSize = 22.dp)
                    FilesIconButton(FilesIcons.Pip, stringResource(R.string.video_pip), { actions.onPip() }, tint = white, iconSize = 22.dp)
                    FilesIconButton(if (state.isPortraitVideo) FilesIcons.Close else FilesIcons.Rotate, stringResource(if (state.isPortraitVideo) R.string.video_exit_fullscreen else R.string.video_rotate), { onInteract(); actions.onRotate() }, tint = white, iconSize = 22.dp)
                }
            }
        }
    }
}

@Composable
private fun LevelHud(icon: Int, level: Float, description: String, modifier: Modifier = Modifier) {
    Column(
        modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilesIcon(icon, description, Modifier.size(24.dp), tint = Color.White)
        Text("${(level * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = Color.White)
        Box(Modifier.width(4.dp).height(120.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(level.coerceIn(0f, 1f)).background(Color.White))
        }
    }
}
