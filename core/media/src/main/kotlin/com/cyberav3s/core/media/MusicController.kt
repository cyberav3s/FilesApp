package com.cyberav3s.core.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.model.FileItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Singleton
class MusicController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val player: ExoPlayer,
    private val effects: AudioEffects,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(MusicState())
    val state: StateFlow<MusicState> = _state.asStateFlow()
    val equalizer: StateFlow<EqState> = effects.state

    private var folderName = ""
    private var sleep = SleepOption.Off
    private var sleepJob: Job? = null
    private var serviceBinding: Any? = null
    private var errorName: String? = null
    private var autoSkipIn: Int? = null
    private var skipJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
        override fun onAudioSessionIdChanged(audioSessionId: Int) = effects.attach(audioSessionId)
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val name = player.currentMediaItem?.mediaId?.substringAfterLast('/') ?: _state.value.title
            errorName = name
            skipJob?.cancel()
            if (player.hasNextMediaItem()) skipJob = scope.launch {
                for (s in AUTO_SKIP_SECONDS downTo 1) { autoSkipIn = s; refresh(); delay(1000) }
                skipFailed()
            } else { autoSkipIn = null; refresh() }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            if (errorName != null && player.playerError == null) { errorName = null; autoSkipIn = null; skipJob?.cancel() }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM && sleep == SleepOption.EndOfTrack) setSleepTimer(SleepOption.Off)
        }
    }

    init {
        player.addListener(listener)
        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) effects.attach(player.audioSessionId)
        scope.launch { while (isActive) { if (player.isPlaying) _state.value = _state.value.copy(positionMs = player.currentPosition); delay(300) } }
        // Deleting (or moving) the playing track closes the player; other deleted tracks just leave the queue.
        scope.launch {
            com.cyberav3s.core.common.FileRemovals.events.collect { removed ->
                val current = player.currentMediaItem?.mediaId ?: return@collect
                if (com.cyberav3s.core.common.FileRemovals.affects(current, removed)) { stop(); return@collect }
                for (i in player.mediaItemCount - 1 downTo 0) {
                    if (com.cyberav3s.core.common.FileRemovals.affects(player.getMediaItemAt(i).mediaId, removed)) player.removeMediaItem(i)
                }
            }
        }
    }

    suspend fun playFolder(tracks: List<FileItem>, startIndex: Int, folder: String) {
        if (tracks.isEmpty()) return
        folderName = folder
        val first = withContext(io) { readMeta(tracks[startIndex].path) }
        val items = tracks.mapIndexed { i, t -> item(t.path, if (i == startIndex) first else null) }
        player.setMediaItems(items, startIndex, 0L)
        player.prepare()
        player.play()
        bindService()
        scope.launch { enrichQueue(tracks) }
    }

    private suspend fun enrichQueue(tracks: List<FileItem>) {
        val done = HashSet<String>()
        repeat(2) {
            tracks.forEachIndexed { i, t ->
                if (t.path in done) return@forEachIndexed
                val skip = withContext(Dispatchers.Main) { i == player.currentMediaItemIndex }
                if (skip) return@forEachIndexed
                val meta = withContext(io) { readMeta(t.path) } ?: return@forEachIndexed
                withContext(Dispatchers.Main) {
                    if (i < player.mediaItemCount && player.getMediaItemAt(i).mediaId == t.path && i != player.currentMediaItemIndex) {
                        player.replaceMediaItem(i, item(t.path, meta)); done += t.path
                    }
                }
            }
        }
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(0)
            player.play()
        }
    }
    fun next() = player.seekToNextMediaItem()

    fun skipFailed() {
        skipJob?.cancel(); errorName = null; autoSkipIn = null
        if (player.hasNextMediaItem()) { player.seekToNextMediaItem(); player.prepare(); player.play() } else refresh()
    }
    fun previous() = player.seekToPreviousMediaItem()
    fun seekTo(ms: Long) { player.seekTo(ms); _state.value = _state.value.copy(positionMs = ms) }
    fun skipTo(index: Int) { player.seekToDefaultPosition(index); player.play() }
    fun toggleShuffle() { player.shuffleModeEnabled = !player.shuffleModeEnabled }
    fun cycleRepeat() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun setSpeed(speed: Float) = player.setPlaybackSpeed(speed)
    fun moveQueueItem(from: Int, to: Int) { if (from != to && from in 0 until player.mediaItemCount && to in 0 until player.mediaItemCount) player.moveMediaItem(from, to) }

    fun stop() {
        player.stop(); player.clearMediaItems(); setSleepTimer(SleepOption.Off)
        _state.value = MusicState()
    }

    fun setSleepTimer(option: SleepOption) {
        sleepJob?.cancel()
        sleep = option
        player.pauseAtEndOfMediaItems = option == SleepOption.EndOfTrack
        if (option.minutes > 0) sleepJob = scope.launch {
            delay(option.minutes * 60_000L)
            player.pause(); sleep = SleepOption.Off; refresh()
        }
        refresh()
    }

    suspend fun artworkFor(path: String): Bitmap? = withContext(io) {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(path)
            r.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } catch (_: Exception) { null } finally { runCatching { r.release() } }
    }

    private fun refresh() {
        val cur = player.currentMediaItem
        val md = cur?.mediaMetadata
        val queue = List(player.mediaItemCount) { i ->
            val it = player.getMediaItemAt(i)
            QueueItem(it.mediaId, it.mediaMetadata.title?.toString().orEmpty(), it.mediaMetadata.artist?.toString())
        }
        _state.value = MusicState(
            hasMedia = player.mediaItemCount > 0, folderName = folderName, queue = queue, currentIndex = player.currentMediaItemIndex,
            title = md?.title?.toString().orEmpty(), artist = md?.artist?.toString(), album = md?.albumTitle?.toString(), currentPath = cur?.mediaId,
            isPlaying = player.isPlaying, positionMs = player.currentPosition, durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            shuffle = player.shuffleModeEnabled,
            repeat = when (player.repeatMode) { Player.REPEAT_MODE_ALL -> RepeatMode.All; Player.REPEAT_MODE_ONE -> RepeatMode.One; else -> RepeatMode.Off },
            speed = player.playbackParameters.speed, sleep = sleep,
            errorName = errorName, autoSkipIn = autoSkipIn,
        )
    }

    private fun bindService() {
        if (serviceBinding != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        serviceBinding = MediaController.Builder(context, token).buildAsync()
    }

    private data class Meta(val title: String?, val artist: String?, val album: String?)

    private fun readMeta(path: String): Meta? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            Meta(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM))
        } catch (_: Exception) { null } finally { runCatching { r.release() } }
    }

    private fun item(path: String, meta: Meta?): MediaItem = MediaItem.Builder()
        .setUri(Uri.fromFile(File(path)))
        .setMediaId(path)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(meta?.title?.takeIf { it.isNotBlank() } ?: File(path).nameWithoutExtension)
                .setArtist(meta?.artist).setAlbumTitle(meta?.album)
                .setIsPlayable(true).build(),
        )
        .build()
    private companion object { const val AUTO_SKIP_SECONDS = 5 }
}
