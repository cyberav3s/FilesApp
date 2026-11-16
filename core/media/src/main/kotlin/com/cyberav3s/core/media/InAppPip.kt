package com.cyberav3s.core.media

import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class InAppPipSession(val player: ExoPlayer, val path: String, val videoWidth: Int, val videoHeight: Int)

object InAppPip {
    private val _session = MutableStateFlow<InAppPipSession?>(null)
    val session: StateFlow<InAppPipSession?> = _session.asStateFlow()

    init {
        // Close the floating player when the video it shows is deleted or moved away.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate).launch {
            com.cyberav3s.core.common.FileRemovals.events.collect { removed ->
                val path = currentPath() ?: return@collect
                if (com.cyberav3s.core.common.FileRemovals.affects(path, removed)) close()
            }
        }
    }

    fun start(session: InAppPipSession) {
        val previous = _session.value
        if (previous != null && previous.player !== session.player) runCatching { previous.player.release() }
        _session.value = session
    }

    fun take(path: String): ExoPlayer? {
        val s = _session.value ?: return null
        if (s.path != path) return null
        _session.value = null
        return s.player
    }

    fun currentPath(): String? = _session.value?.let { it.player.currentMediaItem?.mediaId ?: it.path }

    fun updatePath(path: String) { _session.value = _session.value?.copy(path = path) }

    fun close() {
        val s = _session.value ?: return
        _session.value = null
        runCatching { s.player.stop(); s.player.release() }
    }
}
