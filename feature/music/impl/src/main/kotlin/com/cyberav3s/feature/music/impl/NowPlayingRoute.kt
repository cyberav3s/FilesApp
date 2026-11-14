package com.cyberav3s.feature.music.impl

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandIn
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.tween
import com.cyberav3s.core.designsystem.motion.FilesMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.feature.music.api.NowPlayingRoute

fun NavGraphBuilder.nowPlayingScreen(onCollapse: () -> Unit, reduceMotion: Boolean = false) {
    composable<NowPlayingRoute>(
        enterTransition = {
            val anchor = MiniPlayerAnchor.consumeOpen()
            when {
                reduceMotion -> fadeIn(tween(FilesMotion.REDUCED))
                anchor != null -> expandIn(
                    tween(FilesMotion.PLAYER_OPEN, easing = FilesMotion.EaseOut),
                    expandFrom = Alignment.BottomCenter,
                    clip = true,
                ) { full -> IntSize(anchor.width.coerceAtMost(full.width), anchor.heightFromBottom.coerceIn(1, full.height)) } +
                    fadeIn(tween(FilesMotion.PLAYER_OPEN / 2, delayMillis = 40))
                else -> slideInVertically(tween(FilesMotion.PLAYER_OPEN, easing = FilesMotion.EaseOut)) { it / 3 } + fadeIn(tween(FilesMotion.PLAYER_OPEN / 2))
            }
        },
        popExitTransition = {
            val anchor = MiniPlayerAnchor.last
            when {
                reduceMotion -> fadeOut(tween(FilesMotion.REDUCED))
                anchor != null -> shrinkOut(
                    tween(FilesMotion.SHEET_OUT + 100, easing = FilesMotion.EaseIn),
                    shrinkTowards = Alignment.BottomCenter,
                    clip = true,
                ) { full -> IntSize(anchor.width.coerceAtMost(full.width), anchor.heightFromBottom.coerceIn(1, full.height)) } +
                    fadeOut(tween(FilesMotion.SHEET_OUT + 100, delayMillis = 60))
                else -> slideOutVertically(tween(FilesMotion.SHEET_OUT + 100, easing = FilesMotion.EaseIn)) { it / 3 } + fadeOut(tween(FilesMotion.SHEET_OUT + 100))
            }
        },
    ) {
        val vm: NowPlayingViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val eq by vm.equalizer.collectAsStateWithLifecycle()
        val art by vm.artwork.collectAsStateWithLifecycle()
        val lyrics by vm.lyrics.collectAsStateWithLifecycle()
        val starred by vm.isStarred.collectAsStateWithLifecycle()
        LaunchedEffect(state.hasMedia) { if (!state.hasMedia) onCollapse() }
        NowPlayingScreen(state, eq, art, lyrics, starred, vm, onCollapse)
    }
}

internal data class MiniAnchor(val width: Int, val heightFromBottom: Int)

internal object MiniPlayerAnchor {
    @Volatile var last: MiniAnchor? = null
        private set
    @Volatile private var openRequested = false

    fun update(width: Int, heightFromBottom: Int) { last = MiniAnchor(width, heightFromBottom) }
    fun clear() { last = null }
    fun markOpen() { openRequested = true }
    fun consumeOpen(): MiniAnchor? = if (openRequested) { openRequested = false; last } else null
}
