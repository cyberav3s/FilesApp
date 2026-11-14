package com.cyberav3s.core.media

enum class RepeatMode { Off, All, One }

enum class SleepOption(val minutes: Int) { Off(0), Min15(15), Min30(30), Min45(45), Hour1(60), EndOfTrack(0) }

data class QueueItem(val path: String, val title: String, val artist: String?)

data class MusicState(
    val hasMedia: Boolean = false,
    val folderName: String = "",
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val title: String = "",
    val artist: String? = null,
    val album: String? = null,
    val currentPath: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.Off,
    val speed: Float = 1f,
    val sleep: SleepOption = SleepOption.Off,
    val errorName: String? = null,
    val autoSkipIn: Int? = null,
)

data class LyricLine(val timeMs: Long, val text: String)
