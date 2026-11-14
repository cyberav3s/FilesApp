package com.cyberav3s.core.data.repository

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.model.StorageVolumeInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

interface StorageRepository {
    suspend fun volumes(): List<StorageVolumeInfo>
}

internal class DefaultStorageRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : StorageRepository {

    override suspend fun volumes(): List<StorageVolumeInfo> = withContext(io) {
        val primary = Environment.getExternalStorageDirectory()
        val removable = context.getExternalFilesDirs(null).drop(1).filterNotNull()
            .map { File(it.absolutePath.substringBefore("/Android/")) }
            .filter { it.exists() && it.canRead() }
            .distinctBy { it.absolutePath }

        buildList {
            add(primary.toVolume(id = "primary", label = "Phone storage", isPrimary = true))
            removable.forEachIndexed { i, dir ->
                add(dir.toVolume(id = dir.absolutePath, label = describe(dir) ?: dir.name.ifBlank { "SD card ${i + 1}" }, isPrimary = false))
            }
        }
    }

    private fun describe(dir: File): String? =
        context.getSystemService(StorageManager::class.java)?.getStorageVolume(dir)?.getDescription(context)

    private fun File.toVolume(id: String, label: String, isPrimary: Boolean): StorageVolumeInfo {
        val stat = StatFs(absolutePath)
        return StorageVolumeInfo(id, label, absolutePath, stat.totalBytes, stat.availableBytes, isPrimary)
    }
}
