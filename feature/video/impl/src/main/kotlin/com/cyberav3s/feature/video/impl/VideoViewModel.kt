package com.cyberav3s.feature.video.impl

import kotlinx.coroutines.sync.withLock
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.toRoute
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.repository.FileRepository
import com.cyberav3s.core.data.repository.VideoProgressRepository
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.feature.video.api.VideoRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AspectMode { Fit, Fill, Stretch, Ratio16x9, Ratio4x3, Original }

data class TrackOption(val label: String, val selected: Boolean, val group: Tracks.Group, val index: Int)

data class VideoUiState(
    /** The playing video was deleted or moved away; the screen closes. */
    val closed: Boolean = false,
    val queue: List<FileItem> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val buffering: Boolean = true,
    val streamLabel: String = "",
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val aspect: AspectMode = AspectMode.Fit,
    val subtitleTracks: List<TrackOption> = emptyList(),
    val subtitlesOff: Boolean = true,
    val audioTracks: List<TrackOption> = emptyList(),
    val unsupportedAudio: String? = null,
    val metaLine: String = "",
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val error: Boolean = false,
    val resumeAtMs: Long? = null,
    val muted: Boolean = false,
) {
    val isPortraitVideo: Boolean get() = videoWidth > 0 && videoHeight > videoWidth
    val current: FileItem? get() = queue.getOrNull(currentIndex)
}

@OptIn(androidx.media3.common.util.UnstableApi::class)
@HiltViewModel
class VideoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val files: FileRepository,
    private val progress: VideoProgressRepository,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : ViewModel() {

    private val startPath = savedStateHandle.toRoute<VideoRoute>().path

    private val adopted: ExoPlayer? = com.cyberav3s.core.media.InAppPip.take(startPath)
    private var handedOff = false

    val player: ExoPlayer = adopted ?: ExoPlayer.Builder(context, com.cyberav3s.core.media.filesRenderers(context)).build().apply {
        setHandleAudioBecomingNoisy(true)
        setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
    }

    private val _state = MutableStateFlow(VideoUiState())
    val state: StateFlow<VideoUiState> = _state.asStateFlow()

    private val _preview = MutableStateFlow<Bitmap?>(null)
    val previewFrame: StateFlow<Bitmap?> = _preview.asStateFlow()
    private val previewRequest = MutableStateFlow<Long?>(null)

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
        override fun onPlayerError(error: PlaybackException) { _state.update { it.copy(error = true) } }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { _state.update { it.copy(error = false) } }
    }

    init {
        if (adopted == null) com.cyberav3s.core.media.InAppPip.close()
        player.addListener(listener)
        viewModelScope.launch { load() }
        viewModelScope.launch {
            com.cyberav3s.core.common.FileRemovals.events.collect { removed ->
                val current = player.currentMediaItem?.mediaId ?: startPath
                if (com.cyberav3s.core.common.FileRemovals.affects(current, removed)) {
                    player.pause()
                    _state.update { it.copy(closed = true) }
                }
            }
        }
        viewModelScope.launch {
            var tick = 0
            while (isActive) {
                if (player.isPlaying) { _state.update { it.copy(positionMs = player.currentPosition) }; if (++tick % 17 == 0) saveProgress() }
                delay(300)
            }
        }
        viewModelScope.launch {
            previewRequest.collectLatest { pos ->
                if (pos == null) { _preview.value = null; return@collectLatest }
                delay(90)
                val path = player.currentMediaItem?.mediaId ?: return@collectLatest
                _preview.value = withContext(io) { frameAt(path, pos) } ?: _preview.value
            }
        }
    }

    private suspend fun load() {
        val file = File(startPath)
        val siblings = file.parentFile?.let { dir ->
            runCatching { files.listDirectory(dir.path, SortOrder(), showHidden = false) }.getOrDefault(emptyList()).filter { it.path == startPath || (it.kind == FileKind.Video && com.cyberav3s.core.model.FileTypes.extensionOf(it.name) in com.cyberav3s.core.model.FileTypes.playableVideo) }
        }.orEmpty().ifEmpty { listOf(FileItem(startPath, file.name, false, file.length(), file.lastModified())) }
        val start = siblings.indexOfFirst { it.path == startPath }.coerceAtLeast(0)
        if (adopted != null) {
            _state.update { it.copy(queue = siblings, currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)) }
            refresh()
            return
        }

        player.setMediaItems(siblings.map { mediaItem(it.path) }, start, 0L)
        player.prepare()
        val saved = progress.get(startPath)
        _state.update { it.copy(queue = siblings, currentIndex = start, resumeAtMs = saved?.positionMs) }
        player.playWhenReady = saved == null
    }

    private fun mediaItem(path: String, extraSubtitle: Pair<Uri, String>? = null): MediaItem {
        val builder = MediaItem.Builder().setUri(Uri.fromFile(File(path))).setMediaId(path)
        val subs = ArrayList<MediaItem.SubtitleConfiguration>()
        sidecarSubtitle(path)?.let { subs += it }
        extraSubtitle?.let { (uri, name) -> subs += subtitleConfig(uri, name, selected = true) }
        if (subs.isNotEmpty()) builder.setSubtitleConfigurations(subs)
        return builder.build()
    }

    private fun sidecarSubtitle(path: String): MediaItem.SubtitleConfiguration? {
        val f = File(path)
        val dir = f.parentFile ?: return null
        val match = dir.listFiles()?.firstOrNull { it.nameWithoutExtension.equals(f.nameWithoutExtension, true) && it.extension.lowercase() in SUBTITLE_EXTENSIONS } ?: return null
        return subtitleConfig(Uri.fromFile(match), match.name, selected = false)
    }

    private fun subtitleConfig(uri: Uri, name: String, selected: Boolean) = MediaItem.SubtitleConfiguration.Builder(uri)
        .setMimeType(subtitleMime(name)).setLabel(name.substringBeforeLast('.')).setSelectionFlags(if (selected) C.SELECTION_FLAG_DEFAULT else 0).build()

    private fun subtitleMime(name: String) = when (name.substringAfterLast('.').lowercase()) {
        "vtt" -> MimeTypes.TEXT_VTT
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        "ttml", "xml" -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }

    private fun refresh() {
        val tracks = player.currentTracks
        val textOff = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        val text = ArrayList<TrackOption>(); val audio = ArrayList<TrackOption>()
        var audioN = 0; var textN = 0
        val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val unsupportedAudio = if (audioGroups.isNotEmpty() && audioGroups.none { g -> (0 until g.length).any(g::isTrackSupported) }) {
            audioGroups.first().getTrackFormat(0).let { f -> codecOf(f.sampleMimeType) ?: f.sampleMimeType?.substringAfter('/')?.uppercase() ?: "?" }
        } else null
        tracks.groups.forEach { g ->
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                when (g.type) {
                    C.TRACK_TYPE_AUDIO -> { audioN++; audio += TrackOption(audioLabel(audioN, f.language, f.channelCount), g.isTrackSelected(i), g, i) }
                    C.TRACK_TYPE_TEXT -> { textN++; text += TrackOption(textLabel(textN, f.label, f.language), g.isTrackSelected(i), g, i) }
                }
            }
        }
        val cur = _state.value.queue.getOrNull(player.currentMediaItemIndex)
        val vf = player.videoFormat
        _state.update {
            it.copy(
                currentIndex = player.currentMediaItemIndex.coerceAtLeast(0), isPlaying = player.isPlaying,
                buffering = player.playbackState == Player.STATE_BUFFERING, positionMs = player.currentPosition,
                durationMs = player.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0L, speed = player.playbackParameters.speed,
                subtitleTracks = text, subtitlesOff = textOff || text.none { t -> t.selected }, audioTracks = audio,
                unsupportedAudio = unsupportedAudio,
                videoWidth = player.videoSize.width, videoHeight = player.videoSize.height, muted = player.volume == 0f,
                metaLine = if (cur == null) "" else metaLine(cur, vf?.sampleMimeType, player.videoSize.height),
                streamLabel = listOfNotNull((vf?.height ?: player.videoSize.height).takeIf { h -> h > 0 }?.let { h -> "${h}p" }, codecOf(vf?.sampleMimeType)).joinToString(" "),
            )
        }
    }

    private fun audioLabel(n: Int, language: String?, channels: Int): String {
        val lang = language?.takeIf { it.isNotBlank() && it != "und" }?.let { Locale(it).displayLanguage.replaceFirstChar { c -> c.uppercase() } }
            ?: context.getString(R.string.audio_unknown_language)
        val layout = when (channels) { 1 -> context.getString(R.string.audio_mono); 2 -> context.getString(R.string.audio_stereo); 6 -> "5.1"; 8 -> "7.1"; else -> "${channels}ch" }
        return context.getString(R.string.audio_track, n, "$lang · $layout")
    }

    private fun textLabel(n: Int, label: String?, language: String?): String {
        val name = label?.takeIf { it.isNotBlank() }
            ?: language?.takeIf { it.isNotBlank() && it != "und" }?.let { Locale(it).displayLanguage.replaceFirstChar { c -> c.uppercase() } }
            ?: return context.getString(R.string.subs_track, n)
        return context.getString(R.string.subs_embedded, name)
    }

    private fun codecOf(mime: String?): String? = when {
        mime == null -> null
        mime.contains("hevc") -> "H.265"; mime.contains("avc") -> "H.264"; mime.contains("av01") -> "AV1"
        mime.contains("vp9") -> "VP9"; mime.contains("vp8") -> "VP8"; mime.contains("mp4v") -> "MPEG-4"
        mime.contains("eac3") -> "E-AC3"; mime.contains("ac3") -> "AC3"; mime.contains("ac4") -> "AC4"; mime.contains("dts") -> "DTS"
        mime.contains("true-hd") || mime.contains("truehd") -> "TrueHD"; mime.contains("mpeg-l2") -> "MP2"; mime.contains("alac") -> "ALAC"
        else -> null
    }

    private fun metaLine(item: FileItem, mime: String?, height: Int): String {
        val codec = codecOf(mime)
        val date = DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "MMMdd"), java.util.Locale.getDefault()).format(Instant.ofEpochMilli(item.modifiedMillis).atZone(ZoneId.systemDefault()))
        return listOfNotNull(File(item.name).extension.uppercase().ifEmpty { null }, if (height > 0) "${height}p" else null, codec, formatFileSize(item.sizeBytes), date).joinToString(" · ")
    }

    fun togglePlay() { if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(); player.play() } }
    fun pause() { if (handedOff) return; player.pause(); saveProgress() }
    fun play() = player.play()
    fun next() = player.seekToNextMediaItem()
    fun previous() = player.seekToPreviousMediaItem()
    fun skipTo(i: Int) { player.seekToDefaultPosition(i); player.play() }
    fun seekTo(ms: Long) { if (player.mediaItemCount == 0) return; player.seekTo(ms.coerceIn(0, (player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: Long.MAX_VALUE))); _state.update { it.copy(positionMs = player.currentPosition) } }
    fun seekBy(deltaMs: Long) = seekTo(player.currentPosition + deltaMs)
    fun setSpeed(s: Float) = player.setPlaybackSpeed(s)

    fun toggleMute() {
        player.volume = if (player.volume == 0f) 1f else 0f
        _state.update { it.copy(muted = player.volume == 0f) }
    }
    fun setAspect(a: AspectMode) = _state.update { it.copy(aspect = a) }

    fun resume(fromStart: Boolean) {
        val at = _state.value.resumeAtMs
        _state.update { it.copy(resumeAtMs = null) }
        if (fromStart) viewModelScope.launch { progress.clear(startPath) } else if (at != null) player.seekTo(at)
        player.play()
    }

    fun selectSubtitle(option: TrackOption?) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
            if (option == null) setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            else { setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false); setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.index)) }
        }.build()
    }

    fun selectAudio(option: TrackOption) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.index)).build()
    }

    fun loadExternalSubtitle(uri: Uri) {
        val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "subtitle.srt"
        val path = player.currentMediaItem?.mediaId ?: return
        val pos = player.currentPosition; val wasPlaying = player.playWhenReady; val idx = player.currentMediaItemIndex
        player.replaceMediaItem(idx, mediaItem(path, uri to name))
        player.seekTo(idx, pos); player.playWhenReady = wasPlaying
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
    }

    fun requestPreview(positionMs: Long?) { previewRequest.value = positionMs }

    private val frameLock = kotlinx.coroutines.sync.Mutex()
    private var retriever: MediaMetadataRetriever? = null
    private var retrieverPath: String? = null

    private suspend fun frameAt(path: String, positionMs: Long): Bitmap? = frameLock.withLock {
        try {
            val r = retriever?.takeIf { retrieverPath == path } ?: run {
                runCatching { retriever?.release() }
                MediaMetadataRetriever().also { it.setDataSource(path); retriever = it; retrieverPath = path }
            }
            val at = positionMs.coerceAtLeast(0) * 1000
            if (android.os.Build.VERSION.SDK_INT >= 27) {
                r.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 180)
            } else {
                r.getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { Bitmap.createScaledBitmap(it, 320, 180, true) }
            }
        } catch (_: Throwable) {
            runCatching { retriever?.release() }; retriever = null; retrieverPath = null
            null
        }
    }

    fun saveProgress() {
        if (handedOff) return
        val path = player.currentMediaItem?.mediaId ?: return
        val pos = player.currentPosition; val dur = player.duration.takeIf { it != C.TIME_UNSET } ?: return
        viewModelScope.launch { progress.save(path, pos, dur) }
    }

    fun enterInAppPip(): Boolean {
        if (player.mediaItemCount == 0) return false
        saveProgress()
        val size = player.videoSize
        val path = player.currentMediaItem?.mediaId ?: startPath
        player.removeListener(listener)
        handedOff = true
        com.cyberav3s.core.media.InAppPip.start(com.cyberav3s.core.media.InAppPipSession(player, path, size.width, size.height))
        return true
    }

    override fun onCleared() {
        runCatching { retriever?.release() }
        if (!handedOff) {
            saveProgress()
            player.removeListener(listener)
            player.release()
        }
        super.onCleared()
    }

    private companion object { val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa", "ttml") }
}
