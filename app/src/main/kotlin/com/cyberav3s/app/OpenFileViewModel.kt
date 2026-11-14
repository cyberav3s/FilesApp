package com.cyberav3s.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import com.cyberav3s.core.data.repository.FileRepository
import com.cyberav3s.core.media.MusicController
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.model.SortOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject

@HiltViewModel
class OpenFileViewModel @Inject constructor(
    private val files: FileRepository,
    private val music: MusicController,
    private val starred: com.cyberav3s.core.data.repository.StarredRepository,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {
    val musicState = music.state

    fun forgetMissing(path: String) {
        android.media.MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
        viewModelScope.launch { runCatching { starred.setStarred(path, false) } }
    }

    suspend fun playAudio(item: FileItem) {
        val dir = File(item.path).parent ?: return
        val tracks = runCatching { files.listDirectory(dir, SortOrder(), showHidden = false) }.getOrDefault(emptyList()).filter { it.path == item.path || (it.kind == FileKind.Audio && com.cyberav3s.core.model.FileTypes.extensionOf(it.name) in com.cyberav3s.core.model.FileTypes.playableAudio) }
            .ifEmpty { listOf(item) }
        music.playFolder(tracks, tracks.indexOfFirst { it.path == item.path }.coerceAtLeast(0), File(dir).name.ifEmpty { "Music" })
    }
}
