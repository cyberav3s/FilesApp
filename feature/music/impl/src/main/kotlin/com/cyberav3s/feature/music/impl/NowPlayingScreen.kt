
package com.cyberav3s.feature.music.impl

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesVerticalSlider
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.media.EqPreset
import com.cyberav3s.core.media.EqState
import com.cyberav3s.core.media.LrcParser
import com.cyberav3s.core.media.LyricLine
import com.cyberav3s.core.media.MusicState
import com.cyberav3s.core.media.RepeatMode
import com.cyberav3s.core.media.SleepOption
import com.cyberav3s.core.ui.formatDuration

private enum class PlayerSheet {
    Queue, Sleep, Speed, Eq
}

private val speeds = listOf(
    0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f
)

@Composable
internal fun NowPlayingScreen(
    state: MusicState,
    eq: EqState,
    artwork: Bitmap?,
    lyrics: List<LyricLine>?,
    starred: Boolean,
    vm: NowPlayingViewModel,
    onCollapse: () -> Unit,
) {
    val colors = FilesTheme.colors

    var sheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var showLyrics by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.tile)
    ) {
        val configuration = LocalConfiguration.current
        val landscape = configuration.screenWidthDp > configuration.screenHeightDp

        if (showLyrics) {
            LyricsView(
                state,
                lyrics,
                vm,
                onBack = { showLyrics = false }
            )
        } else if (landscape) {

            // LANDSCAPE LAYOUT

            Row(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(
                        start = 24.dp,
                        end = 32.dp,
                        top = 8.dp,
                        bottom = 16.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val artSize =
                    (configuration.screenHeightDp - 110)
                        .coerceAtLeast(120).dp

                Column(
                    Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilesIconButton(
                        FilesIcons.ChevronDown,
                        stringResource(R.string.np_collapse),
                        onCollapse
                    )

                    AlbumArt(
                        artwork,
                        Modifier
                            .padding(start = 24.dp, end = 8.dp)
                            .size(artSize),
                        state.isPlaying
                    )
                }

                Spacer(Modifier.width(32.dp))

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TitleRow(
                        state,
                        starred,
                        vm::toggleStar,
                        horizontal = 0.dp
                    )

                    SeekRow(
                        state,
                        vm::seekTo,
                        horizontal = 0.dp,
                        top = 12.dp
                    )

                    Transport(
                        state,
                        vm,
                        Arrangement.spacedBy(
                            20.dp,
                            Alignment.CenterHorizontally
                        ),
                        playSize = 60.dp
                    )

                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilesIconButton(
                            FilesIcons.Speed,
                            stringResource(
                                R.string.np_speed_now,
                                state.speed.toString()
                            ),
                            { sheet = PlayerSheet.Speed },
                            iconSize = 22.dp
                        )

                        FilesIconButton(
                            FilesIcons.Timer,
                            stringResource(R.string.np_sleep),
                            { sheet = PlayerSheet.Sleep },
                            iconSize = 22.dp,
                            tint = if (state.sleep != SleepOption.Off)
                                colors.brand
                            else colors.textSecondary
                        )

                        FilesIconButton(
                            FilesIcons.Equalizer,
                            stringResource(R.string.np_eq),
                            { sheet = PlayerSheet.Eq },
                            iconSize = 22.dp
                        )

                        FilesIconButton(
                            FilesIcons.Lyrics,
                            stringResource(R.string.np_lyrics),
                            { showLyrics = true },
                            iconSize = 22.dp
                        )

                        FilesIconButton(
                            FilesIcons.Queue,
                            stringResource(R.string.np_queue),
                            { sheet = PlayerSheet.Queue },
                            iconSize = 22.dp
                        )
                    }
                }
            }

        } else {

            // PORTRAIT LAYOUT
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val compact = maxHeight < 680.dp

                Column(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (compact) {
                                Modifier.verticalScroll(
                                    rememberScrollState()
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(bottom = 12.dp)
                ) {

                    // HEADER

                    Header(
                        state,
                        onCollapse,
                        vm::stop
                    )

                    // ALBUM ARTWORK

                    if (compact) {
                        AlbumArt(
                            artwork,
                            Modifier
                                .padding(
                                    horizontal = 36.dp,
                                    vertical = 12.dp
                                )
                                .fillMaxWidth(),
                            state.isPlaying
                        )
                    } else {
                        BoxWithConstraints(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(
                                    horizontal = 40.dp,
                                    vertical = 12.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val side = minOf(maxWidth, maxHeight)

                            AlbumArt(
                                artwork,
                                Modifier.size(side),
                                state.isPlaying
                            )
                        }
                    }

                    // TRACK INFORMATION

                    TitleRow(
                        state = state,
                        starred = starred,
                        onStar = vm::toggleStar,
                        horizontal = 40.dp
                    )

                    // SEEK BAR

                    SeekRow(
                        state = state,
                        onSeek = vm::seekTo,
                        horizontal = 40.dp,
                        top = 22.dp
                    )

                    // PLAYBACK CONTROLS

                    Transport(
                        state = state,
                        vm = vm,
                        arrangement = Arrangement.spacedBy(
                            20.dp,
                            Alignment.CenterHorizontally
                        ),
                        playSize = 76.dp
                    )

                    Spacer(Modifier.height(24.dp))

                    // BOTTOM UTILITIES

                    Utilities(
                        state = state,
                        onSpeed = { sheet = PlayerSheet.Speed },
                        onSleep = { sheet = PlayerSheet.Sleep },
                        onEq = { sheet = PlayerSheet.Eq },
                        onLyrics = { showLyrics = true },
                        onQueue = { sheet = PlayerSheet.Queue }
                    )
                }
            }
        }
    }

    // ERROR DIALOG

    state.errorName?.let { name ->
        FilesDialog(
            onDismissRequest = {},
            title = name,
            body = stringResource(R.string.np_error_body),
            actions = {
                DialogButton(
                    if (state.autoSkipIn != null) {
                        stringResource(
                            R.string.np_skip_in,
                            state.autoSkipIn!!
                        )
                    } else {
                        stringResource(R.string.np_close_error)
                    },
                    if (state.autoSkipIn != null) {
                        vm::skipFailed
                    } else {
                        vm::stop
                    },
                    style = DialogButtonStyle.Primary
                )
            }
        )
    }

    // BOTTOM SHEETS

    when (sheet) {
        PlayerSheet.Queue -> {
            QueueSheet(state, vm) {
                sheet = null
            }
        }

        PlayerSheet.Sleep -> {
            FilesBottomSheet({ sheet = null }) {
                SheetTitle(stringResource(R.string.sleep_title))

                listOf(
                    SleepOption.Off to R.string.sleep_off,
                    SleepOption.Min15 to R.string.sleep_15,
                    SleepOption.Min30 to R.string.sleep_30,
                    SleepOption.Min45 to R.string.sleep_45,
                    SleepOption.Hour1 to R.string.sleep_60,
                    SleepOption.EndOfTrack to R.string.sleep_end_of_track
                ).forEach { (opt, label) ->
                    SheetRow(
                        stringResource(label),
                        {
                            vm.setSleep(opt)
                            sheet = null
                        },
                        selected = state.sleep == opt
                    )
                }
            }
        }

        PlayerSheet.Speed -> {
            FilesBottomSheet({ sheet = null }) {
                SheetTitle(stringResource(R.string.speed_title))

                speeds.forEach { speed ->
                    SheetRow(
                        if (speed == 1.0f) {
                            stringResource(R.string.speed_normal)
                        } else {
                            "${speed}x"
                        },
                        {
                            vm.setSpeed(speed)
                            sheet = null
                        },
                        selected = state.speed == speed
                    )
                }
            }
        }

        PlayerSheet.Eq -> {
            EqSheet(eq, vm) {
                sheet = null
            }
        }

        null -> Unit
    }
}

@Composable
private fun Header(
    state: MusicState,
    onCollapse: () -> Unit,
    onStop: () -> Unit
) {
    val colors = FilesTheme.colors

    var menu by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilesIconButton(
            FilesIcons.ChevronDown,
            stringResource(R.string.np_collapse),
            onCollapse
        )

        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                stringResource(R.string.np_label),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )

            Text(
                pluralStringResource(
                    R.plurals.np_folder_tracks,
                    state.queue.size,
                    state.folderName,
                    state.queue.size
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            FilesIconButton(
                FilesIcons.More,
                stringResource(R.string.np_more),
                { menu = true }
            )

            com.cyberav3s.core.designsystem.component.FilesMenu(menu, { menu = false }) {
                com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.np_stop), { menu = false; onStop() }, icon = FilesIcons.Close)
            }
        }
    }
}
@Composable
private fun AlbumArt(
    art: Bitmap?,
    modifier: Modifier,
    playing: Boolean = true
) {
    val reduced = com.cyberav3s.core.designsystem.motion.reduceMotion

    val scale by animateFloatAsState(
        targetValue = if (playing) 1f else 260f / 295f,
        animationSpec = if (reduced) {
            androidx.compose.animation.core.snap()
        } else {
            com.cyberav3s.core.designsystem.motion.FilesMotion.enter(
                com.cyberav3s.core.designsystem.motion.FilesMotion.PLAY_PAUSE,
                false
            )
        },
        label = "art-scale"
    )

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFFEA580C),
                        Color(0xFF330F05)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (art != null) {
            Image(
                art.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            FilesIcon(
                FilesIcons.Album,
                null,
                Modifier
                    .size(133.dp)
                    .alpha(0.35f),
                tint = Color.White
            )
        }
    }
}

@Composable
private fun TitleRow(
    state: MusicState,
    starred: Boolean,
    onStar: () -> Unit,
    horizontal: Dp = 40.dp
) {
    val colors = FilesTheme.colors

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontal),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                state.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val sub = listOfNotNull(
                state.artist
                    ?: stringResource(R.string.np_unknown_artist),
                state.album
            ).joinToString(" · ")

            Text(
                sub,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        FilesIconButton(
            if (starred) {
                FilesIcons.Star
            } else {
                FilesIcons.StarOutline
            },
            stringResource(
                if (starred) R.string.np_unstar
                else R.string.np_star
            ),
            onStar
        )
    }
}

@Composable
private fun SeekRow(
    state: MusicState,
    onSeek: (Long) -> Unit,
    horizontal: Dp = 40.dp,
    top: Dp = 28.dp
) {
    val colors = FilesTheme.colors

    var dragging by remember {
        mutableStateOf<Float?>(null)
    }

    val fraction = dragging
        ?: if (state.durationMs > 0) {
            state.positionMs.toFloat() / state.durationMs
        } else {
            0f
        }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontal)
            .padding(top = top)
    ) {
        FilesSlider(
            fraction,
            { dragging = it },
            onValueChangeFinished = {
                dragging?.let {
                    onSeek(
                        (it * state.durationMs).toLong()
                    )
                }
                dragging = null
            },
            description = stringResource(R.string.np_seek)
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                formatDuration(
                    dragging?.let {
                        (it * state.durationMs).toLong()
                    } ?: state.positionMs
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textTertiary
            )

            Text(
                formatDuration(state.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textTertiary
            )
        }
    }
}

@Composable
private fun Transport(
    state: MusicState,
    vm: NowPlayingViewModel,
    arrangement: Arrangement.Horizontal =
        Arrangement.spacedBy(
            12.dp,
            Alignment.CenterHorizontally
        ),
    playSize: Dp = 72.dp
) {
    val colors = FilesTheme.colors

    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 20.dp, bottom = 12.dp),
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilesIconButton(
            FilesIcons.Shuffle,
            stringResource(R.string.np_shuffle),
            vm::toggleShuffle,
            tint = if (state.shuffle) {
                colors.brand
            } else {
                colors.textPrimary
            }
        )

        FilesIconButton(
            FilesIcons.Prev,
            stringResource(R.string.np_previous),
            vm::previous,
            iconSize = 32.dp
        )

        Box(
            Modifier
                .size(playSize)
                .clip(CircleShape)
                .background(colors.brand)
                .clickable(
                    role = Role.Button,
                    onClick = vm::togglePlay
                ),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = state.isPlaying,
                animationSpec = tween(
                    com.cyberav3s.core.designsystem.motion.FilesMotion.PLAY_PAUSE
                ),
                label = "play-icon"
            ) { playing ->
                FilesIcon(
                    if (playing) {
                        FilesIcons.Pause
                    } else {
                        FilesIcons.Play
                    },
                    stringResource(
                        if (playing) R.string.np_pause
                        else R.string.np_play
                    ),
                    Modifier.size(playSize / 2),
                    tint = colors.onBrand
                )
            }
        }

        FilesIconButton(
            FilesIcons.Next,
            stringResource(R.string.np_next),
            vm::next,
            iconSize = 32.dp
        )

        FilesIconButton(
            if (state.repeat == RepeatMode.One) {
                FilesIcons.RepeatOne
            } else {
                FilesIcons.Repeat
            },
            stringResource(
                when (state.repeat) {
                    RepeatMode.Off -> R.string.np_repeat_off
                    RepeatMode.All -> R.string.np_repeat_all
                    RepeatMode.One -> R.string.np_repeat_one
                }
            ),
            vm::cycleRepeat,
            tint = if (state.repeat != RepeatMode.Off) {
                colors.brand
            } else {
                colors.textPrimary
            }
        )
    }
}

@Composable
private fun Utilities(
    state: MusicState,
    onSpeed: () -> Unit,
    onSleep: () -> Unit,
    onEq: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(
            12.dp,
            Alignment.CenterHorizontally
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Util(
            FilesIcons.Speed,
            "${state.speed}x",
            false,
            onSpeed,
            Modifier.weight(1f)
        )

        Util(
            FilesIcons.Timer,
            stringResource(R.string.np_sleep),
            state.sleep != SleepOption.Off,
            onSleep,
            Modifier.weight(1f)
        )

        Util(
            FilesIcons.Equalizer,
            stringResource(R.string.np_eq),
            false,
            onEq,
            Modifier.weight(1f)
        )

        Util(
            FilesIcons.Lyrics,
            stringResource(R.string.np_lyrics),
            false,
            onLyrics,
            Modifier.weight(1f)
        )

        Util(
            FilesIcons.Queue,
            stringResource(R.string.np_queue),
            false,
            onQueue,
            Modifier.weight(1f)
        )
    }
}

@Composable
private fun Util(
    icon: Int,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = FilesTheme.colors

    Column(
        modifier
            .height(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.chip)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilesIcon(
            icon,
            null,
            Modifier.size(22.dp),
            tint = if (active) {
                colors.brand
            } else {
                colors.textPrimary
            }
        )

        Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp
            ),
            color = if (active) {
                colors.brand
            } else {
                colors.textSecondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun QueueSheet(
    state: MusicState,
    vm: NowPlayingViewModel,
    onDismiss: () -> Unit
) {
    val colors = FilesTheme.colors
    val rowHeight = 56.dp

    FilesBottomSheet(onDismiss) {
        SheetTitle(
            stringResource(
                R.string.queue_title,
                state.folderName
            )
        )

        LazyColumn(
            Modifier.heightIn(max = 320.dp)
        ) {
            itemsIndexed(
                state.queue,
                key = { _, q -> q.path }
            ) { index, q ->

                val current = index == state.currentIndex

                var dragOffset by remember {
                    mutableFloatStateOf(0f)
                }

                val liveIndex by rememberUpdatedState(index)

                val rowPx = with(
                    androidx.compose.ui.platform.LocalDensity.current
                ) {
                    rowHeight.toPx()
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .graphicsLayer {
                            translationY = dragOffset
                        }
                        .clickable(
                            role = Role.Button
                        ) {
                            vm.skipTo(index)
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FileTile(FilesIcons.Audio)

                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            q.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (current) {
                                colors.brand
                            } else {
                                colors.textPrimary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            q.artist
                                ?: stringResource(R.string.np_unknown_artist),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (current) {
                        FilesIcon(
                            FilesIcons.Volume,
                            stringResource(R.string.queue_playing),
                            Modifier.size(20.dp),
                            tint = colors.brand
                        )
                    } else {
                        Box(
                            Modifier
                                .size(40.dp)
                                .pointerInput(q.path) {
                                    var cur = 0

                                    detectDragGestures(
                                        onDragStart = {
                                            cur = liveIndex
                                            dragOffset = 0f
                                        },
                                        onDragEnd = {
                                            dragOffset = 0f
                                        },
                                        onDragCancel = {
                                            dragOffset = 0f
                                        }
                                    ) { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y

                                        if (
                                            dragOffset > rowPx / 2 &&
                                            cur < state.queue.lastIndex
                                        ) {
                                            vm.moveQueueItem(cur, cur + 1)
                                            cur++
                                            dragOffset -= rowPx
                                        } else if (
                                            dragOffset < -rowPx / 2 &&
                                            cur > 0
                                        ) {
                                            vm.moveQueueItem(cur, cur - 1)
                                            cur--
                                            dragOffset += rowPx
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                repeat(3) {
                                    Box(
                                        Modifier
                                            .width(16.dp)
                                            .height(2.dp)
                                            .background(
                                                colors.textTertiary,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqSheet(
    eq: EqState,
    vm: NowPlayingViewModel,
    onDismiss: () -> Unit
) {
    val colors = FilesTheme.colors

    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.eq_title))

        if (!eq.available) {
            Text(
                stringResource(R.string.eq_unavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 24.dp)
            )
            return@FilesBottomSheet
        }

        Row(
            Modifier
                .padding(top = 8.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                EqPreset.Flat to R.string.eq_flat,
                EqPreset.Bass to R.string.eq_bass,
                EqPreset.Vocal to R.string.eq_vocal,
                EqPreset.Rock to R.string.eq_rock,
                EqPreset.Custom to R.string.eq_custom
            ).forEach { (preset, label) ->
                ControlChip(
                    FilesIcons.Equalizer,
                    stringResource(label),
                    { vm.setPreset(preset) },
                    selected = eq.preset == preset
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            eq.levels.forEachIndexed { index, level ->
                val label = eq.labels.getOrElse(index) { "" }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilesVerticalSlider(
                        value = (level - eq.minLevel).toFloat() /
                                (eq.maxLevel - eq.minLevel).coerceAtLeast(1),
                        onValueChange = { value ->
                            vm.setBand(
                                index,
                                (
                                        eq.minLevel +
                                                value * (eq.maxLevel - eq.minLevel)
                                        ).toInt()
                            )
                        },
                        description = stringResource(
                            R.string.eq_band,
                            label
                        )
                    )

                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary
                    )
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.eq_bass_boost),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary
            )

            FilesSwitch(
                eq.bassBoost,
                vm::setBassBoost
            )
        }
    }
}

@Composable
private fun LyricsView(
    state: MusicState,
    lyrics: List<LyricLine>?,
    vm: NowPlayingViewModel,
    onBack: () -> Unit
) {
    val colors = FilesTheme.colors

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
    ) {

        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilesIconButton(
                FilesIcons.ChevronDown,
                stringResource(R.string.lyrics_back),
                onBack
            )

            Text(
                state.title,
                Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Box(Modifier.size(48.dp))
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (lyrics == null) {
                Column(
                    Modifier.padding(
                        horizontal = 30.dp,
                        vertical = 48.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        stringResource(R.string.lyrics_missing_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )

                    Text(
                        stringResource(R.string.lyrics_missing_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            } else {
                val active = LrcParser.currentIndex(
                    lyrics,
                    state.positionMs
                )

                val list = rememberLazyListState()

                LaunchedEffect(active) {
                    if (active >= 0) {
                        list.animateScrollToItem(
                            (active - 2).coerceAtLeast(0)
                        )
                    }
                }

                LazyColumn(
                    state = list,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 30.dp,
                        vertical = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    itemsIndexed(lyrics) { index, line ->
                        Text(
                            line.text.ifBlank { "♪" },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (index == active) {
                                colors.textPrimary
                            } else {
                                colors.textTertiary
                            },
                            modifier = Modifier.clickable {
                                vm.seekTo(line.timeMs)
                            }
                        )
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(
                28.dp,
                Alignment.CenterHorizontally
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilesIconButton(
                FilesIcons.Prev,
                stringResource(R.string.np_previous),
                vm::previous,
                iconSize = 28.dp
            )

            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(colors.brand)
                    .clickable(
                        role = Role.Button,
                        onClick = vm::togglePlay
                    ),
                contentAlignment = Alignment.Center
            ) {
                FilesIcon(
                    if (state.isPlaying) {
                        FilesIcons.Pause
                    } else {
                        FilesIcons.Play
                    },
                    stringResource(
                        if (state.isPlaying) R.string.np_pause
                        else R.string.np_play
                    ),
                    Modifier.size(28.dp),
                    tint = colors.onBrand
                )
            }

            FilesIconButton(
                FilesIcons.Next,
                stringResource(R.string.np_next),
                vm::next,
                iconSize = 28.dp
            )
        }
    }
}
