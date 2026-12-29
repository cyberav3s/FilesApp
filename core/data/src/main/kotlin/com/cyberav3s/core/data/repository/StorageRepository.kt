package com.cyberav3s.core.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
    suspend fun installedAppsBytes(): Long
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

    @Suppress("DEPRECATION")
    override suspend fun installedAppsBytes(): Long = withContext(io) {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packages = (if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        else pm.queryIntentActivities(launcher, 0))
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
        packages.sumOf { pkg ->
            runCatching {
                val pi = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                else pm.getPackageInfo(pkg, 0)
                val app = pi.applicationInfo ?: return@runCatching 0L
                val apks = listOfNotNull(app.sourceDir) + app.splitSourceDirs.orEmpty()
                apks.sumOf { File(it).length() }
            }.getOrDefault(0L)
        }
    }

    private fun describe(dir: File): String? =
        context.getSystemService(StorageManager::class.java)?.getStorageVolume(dir)?.getDescription(context)

    private fun File.toVolume(id: String, label: String, isPrimary: Boolean): StorageVolumeInfo {
        val stat = StatFs(absolutePath)
        return StorageVolumeInfo(id, label, absolutePath, stat.totalBytes, stat.availableBytes, isPrimary)
    }
}
