package com.cyberav3s.core.data.operation

import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ClipKind { Copy, Move }

data class FileClip(val kind: ClipKind, val paths: List<String>) {
    fun canPasteInto(destination: String): Boolean {
        val dest = File(destination).absolutePath
        if (paths.any { dest == it || dest.startsWith("$it/") }) return false
        if (kind == ClipKind.Move && paths.all { File(it).parent == dest }) return false
        return true
    }
}

@Singleton
class FileClipboard @Inject constructor() {
    private val _clip = MutableStateFlow<FileClip?>(null)
    val clip: StateFlow<FileClip?> = _clip.asStateFlow()

    fun set(kind: ClipKind, paths: List<String>) { if (paths.isNotEmpty()) _clip.value = FileClip(kind, paths) }
    fun clear() { _clip.value = null }
}
