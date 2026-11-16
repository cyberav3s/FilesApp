package com.cyberav3s.feature.video.impl

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.ui.formatDuration
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.openWithChooser
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.video.api.VideoRoute

fun NavGraphBuilder.videoScreen(onBack: () -> Unit) {
    composable<VideoRoute> { VideoDestination(onBack) }
}

private enum class VideoSheet { Speed, Subtitles, Audio, Aspect, More }
private val speeds = listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f)

@Composable
internal fun VideoDestination(onBack: () -> Unit, vm: VideoViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val view = LocalView.current
    val state by vm.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(state.closed) { if (state.closed) onBack() }
    val preview by vm.previewFrame.collectAsStateWithLifecycle()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val pipMode = false
    var sheet by remember { mutableStateOf<VideoSheet?>(null) }
    var portraitFull by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.isPortraitVideo, landscape) { if (!state.isPortraitVideo || landscape) portraitFull = false }
    // Portrait fullscreen keeps the status bar and gesture/navigation bar visible (only landscape is immersive).
    val immersive = landscape || pipMode


    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.pause() }

    DisposableEffect(immersive) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (immersive) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else controller?.show(WindowInsetsCompat.Type.systemBars())
        onDispose {}
    }
    DisposableEffect(portraitFull) {
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        val lightStatus = controller?.isAppearanceLightStatusBars
        val lightNav = controller?.isAppearanceLightNavigationBars
        if (portraitFull) {
            // Black video background: use light (white) system bar icons.
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (portraitFull) {
                lightStatus?.let { controller?.isAppearanceLightStatusBars = it }
                lightNav?.let { controller?.isAppearanceLightNavigationBars = it }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.let { w ->
                w.attributes = w.attributes.also { it.screenBrightness = -1f }
                WindowCompat.getInsetsController(w, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    val rotate = {
        when {
            portraitFull -> portraitFull = false
            !landscape && state.isPortraitVideo -> portraitFull = true
            else -> activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        Unit
    }
    BackHandler(enabled = landscape || portraitFull) { rotate() }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.loadExternalSubtitle(uri) }
    val pipUnsupported = stringResource(R.string.pip_unsupported)
    val cantOpen = stringResource(R.string.msg_cant_open)
    val current = state.current

    val actions = PlayerActions(
        onBack = { if (landscape || portraitFull) rotate() else onBack() }, onRotate = rotate,
        onPip = {
            if (landscape) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            if (vm.enterInAppPip()) onBack() else com.cyberav3s.core.designsystem.component.FilesMessages.show(context, pipUnsupported)
        },
        onSpeed = { sheet = VideoSheet.Speed }, onSubtitles = { sheet = VideoSheet.Subtitles }, onAudio = { sheet = VideoSheet.Audio },
        onMore = { sheet = VideoSheet.More }, onAspect = { sheet = VideoSheet.Aspect },
        onMute = vm::toggleMute,
    )
    val title = current?.name.orEmpty().substringBeforeLast('.')

    Box(Modifier.fillMaxSize().background(if (immersive || portraitFull) androidx.compose.ui.graphics.Color.Black else FilesTheme.colors.bgApp)) {
        when {
            state.error -> ErrorView(onBack = { if (landscape) rotate() else onBack() }, onOpenWith = { current?.let { if (!context.openWithChooser(it)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, cantOpen) } })
            pipMode -> PlayerArea(vm, state, preview, title, fullscreen = true, controlsEnabled = false, actions = actions, modifier = Modifier.fillMaxSize())
            landscape || portraitFull -> PlayerArea(vm, state, preview, title, fullscreen = true, controlsEnabled = true, actions = actions, modifier = Modifier.fillMaxSize())
            else -> PortraitLayout(vm, state, preview, title, actions)
        }
    }

    state.resumeAtMs?.let { at ->
        FilesDialog(
            onDismissRequest = {}, dismissible = false,
            title = stringResource(R.string.resume_title),
            body = stringResource(R.string.resume_body, formatDuration(at, forceHours = true)),
            actions = {
                DialogButton(stringResource(R.string.resume_start_over), { vm.resume(fromStart = true) })
                DialogButton(stringResource(R.string.resume_resume), { vm.resume(fromStart = false) }, style = DialogButtonStyle.Primary)
            },
        )
    }

    when (sheet) {
        VideoSheet.Speed -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.speed_title))
            speeds.forEach { s -> SheetRow(if (s == 1.0f) stringResource(R.string.speed_normal) else "${s}x", { vm.setSpeed(s); sheet = null }, selected = state.speed == s) }
        }
        VideoSheet.Subtitles -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.subs_title))
            SheetRow(stringResource(R.string.subs_off), { vm.selectSubtitle(null); sheet = null }, selected = state.subtitlesOff)
            state.subtitleTracks.forEach { t -> SheetRow(t.label, { vm.selectSubtitle(t); sheet = null }, selected = t.selected && !state.subtitlesOff) }
            SheetRow(stringResource(R.string.subs_external), { sheet = null; subtitlePicker.launch(arrayOf("*/*")) }, icon = FilesIcons.Add)
        }
        VideoSheet.Audio -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.audio_title))
            state.audioTracks.forEach { t -> SheetRow(t.label, { vm.selectAudio(t); sheet = null }, selected = t.selected) }
        }
        VideoSheet.Aspect -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.video_aspect))
            listOf(AspectMode.Fit to R.string.aspect_fit, AspectMode.Fill to R.string.aspect_fill, AspectMode.Stretch to R.string.aspect_stretch,
                AspectMode.Ratio16x9 to R.string.aspect_16_9, AspectMode.Ratio4x3 to R.string.aspect_4_3, AspectMode.Original to R.string.aspect_original)
                .forEach { (m, label) -> SheetRow(stringResource(label), { vm.setAspect(m); sheet = null }, selected = state.aspect == m) }
        }
        VideoSheet.More -> FilesBottomSheet({ sheet = null }) {
            SheetRow(stringResource(R.string.video_aspect), { sheet = VideoSheet.Aspect }, icon = FilesIcons.Fullscreen)
            SheetRow(stringResource(R.string.menu_open_with), { sheet = null; current?.let { if (!context.openWithChooser(it)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, cantOpen) } }, icon = FilesIcons.OpenWith)
            SheetRow(stringResource(R.string.menu_share), { sheet = null; current?.let { context.shareFiles(listOf(it.path)) } }, icon = FilesIcons.Share)
        }
        null -> Unit
    }
}

@Composable
private fun PortraitLayout(vm: VideoViewModel, state: VideoUiState, preview: android.graphics.Bitmap?, title: String, actions: PlayerActions) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilesIconButton(FilesIcons.Back, stringResource(R.string.video_back), actions.onBack)
            Text(title, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            FilesIconButton(FilesIcons.More, stringResource(R.string.video_more), actions.onMore)
        }
        PlayerArea(vm, state, preview, title, fullscreen = false, controlsEnabled = true, actions = actions, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (state.metaLine.isNotEmpty()) Text(state.metaLine, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                }
            }
            item {
                Row(Modifier.fillParentMaxWidth().padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlChip(if (state.muted) FilesIcons.Mute else FilesIcons.Volume, stringResource(if (state.muted) R.string.video_unmute else R.string.video_mute), actions.onMute)
                    ControlChip(FilesIcons.Speed, "${state.speed}x", actions.onSpeed)
                    ControlChip(FilesIcons.Subtitles, stringResource(R.string.video_subtitles), actions.onSubtitles)
                    ControlChip(FilesIcons.Music, stringResource(R.string.video_audio), actions.onAudio)
                    ControlChip(FilesIcons.Pip, stringResource(R.string.video_pip), actions.onPip)
                }
            }
            if (state.queue.size > 1) {
                item { Text(stringResource(R.string.video_more_in_videos), Modifier.padding(top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary) }
                itemsIndexed(state.queue, key = { _, f -> f.path }) { i, f ->
                    val playing = i == state.currentIndex
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.skipTo(i) }.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        com.cyberav3s.core.ui.FileLeadingTile(f)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(f.name.substringBeforeLast('.'), style = MaterialTheme.typography.titleSmall, color = if (playing) colors.brand else colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatFileSize(f.sizeBytes), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        }
                        if (playing) FilesIcon(FilesIcons.Volume, stringResource(R.string.video_playing), Modifier.size(20.dp), tint = colors.brand)
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorView(onBack: () -> Unit, onOpenWith: () -> Unit) {
    val colors = FilesTheme.colors
    Box(Modifier.fillMaxSize().background(colors.bgApp).windowInsetsPadding(WindowInsets.statusBars)) {
        FilesIconButton(FilesIcons.Back, stringResource(R.string.video_back), onBack, Modifier.padding(8.dp))
        Column(Modifier.align(Alignment.Center).padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FilesIcon(FilesIcons.Error, null, Modifier.size(56.dp), tint = colors.textTertiary)
            Text(stringResource(R.string.error_title), style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
            Text(stringResource(R.string.error_body), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            FilesPrimaryButton(stringResource(R.string.error_open_with), onOpenWith, Modifier.padding(top = 12.dp))
        }
    }
}
