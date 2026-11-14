package com.cyberav3s.feature.music.impl

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.repository.StarredRepository
import com.cyberav3s.core.media.AudioEffects
import com.cyberav3s.core.media.EqPreset
import com.cyberav3s.core.media.EqState
import com.cyberav3s.core.media.LrcParser
import com.cyberav3s.core.media.LyricLine
import com.cyberav3s.core.media.MusicController
import com.cyberav3s.core.media.MusicState
import com.cyberav3s.core.media.SleepOption
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class NowPlayingViewModel @Inject constructor(
    private val controller: MusicController,
    private val effects: AudioEffects,
    private val starred: StarredRepository,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : ViewModel() {

    val state: StateFlow<MusicState> = controller.state
    val equalizer: StateFlow<EqState> = controller.equalizer

    private val currentPath = controller.state.map { it.currentPath }.distinctUntilChanged()

    val artwork: StateFlow<Bitmap?> = currentPath.mapLatest { p -> p?.let { controller.artworkFor(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val lyrics: StateFlow<List<LyricLine>?> = currentPath.mapLatest { p -> p?.let { withContext(io) { LrcParser.loadFor(it) } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isStarred: StateFlow<Boolean> = currentPath.flatMapLatest { p -> if (p == null) flowOf(false) else starred.observeIsStarred(p) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun togglePlay() = controller.togglePlay()
    fun next() = controller.next()
    fun skipFailed() = controller.skipFailed()
    fun previous() = controller.previous()
    fun seekTo(ms: Long) = controller.seekTo(ms)
    fun skipTo(i: Int) = controller.skipTo(i)
    fun toggleShuffle() = controller.toggleShuffle()
    fun cycleRepeat() = controller.cycleRepeat()
    fun setSpeed(s: Float) = controller.setSpeed(s)
    fun setSleep(o: SleepOption) = controller.setSleepTimer(o)
    fun moveQueueItem(from: Int, to: Int) = controller.moveQueueItem(from, to)
    fun stop() = controller.stop()
    fun setPreset(p: EqPreset) = effects.setPreset(p)
    fun setBand(i: Int, level: Int) = effects.setBandLevel(i, level)
    fun setBassBoost(on: Boolean) = effects.setBassBoost(on)

    fun toggleStar() {
        val path = controller.state.value.currentPath ?: return
        viewModelScope.launch { starred.setStarred(path, !isStarred.value) }
    }
}
