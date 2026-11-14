package com.cyberav3s.core.data.repository

import android.content.Context
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths
import javax.inject.Inject

internal class VolumeResolver @Inject constructor(@ApplicationContext private val context: Context) {
    fun rootOf(path: String): File {
        val primary = Environment.getExternalStorageDirectory()
        if (path.startsWith(primary.absolutePath)) return primary
        return context.getExternalFilesDirs(null).drop(1).filterNotNull()
            .map { File(it.absolutePath.substringBefore("/Android/")) }
            .firstOrNull { path.startsWith(it.absolutePath) } ?: primary
    }

    fun trashDirFor(path: String): Path = Paths.get(rootOf(path).absolutePath, TRASH_DIR_NAME)

    companion object { const val TRASH_DIR_NAME = ".FilesTrash" }
}
