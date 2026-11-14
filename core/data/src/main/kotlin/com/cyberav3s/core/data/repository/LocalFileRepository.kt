package com.cyberav3s.core.data.repository

import com.cyberav3s.core.data.storage.RestrictedFolderException
import com.cyberav3s.core.data.storage.RestrictedStorage
import kotlinx.coroutines.launch
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.core.model.comparator
import android.os.FileObserver
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.BasicFileAttributes
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class LocalFileRepository @Inject constructor(
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : FileRepository {

    override suspend fun listDirectory(path: String, sort: SortOrder, showHidden: Boolean, foldersFirst: Boolean): List<FileItem> =
        withContext(io) {
            if (RestrictedStorage.isRestricted(path)) {
                if (!RestrictedStorage.hasAccess(path)) {
                    val virtual = RestrictedStorage.virtualChildren(path) ?: throw RestrictedFolderException(path)
                    return@withContext virtual.sortedWith(sort.comparator(foldersFirst))
                }
                return@withContext RestrictedStorage.list(path)
                    .filter { showHidden || !it.name.startsWith(".") }
                    .map { RestrictedStorage.toFileItem(it) }
                    .sortedWith(sort.comparator(foldersFirst))
            }
            val dir = Paths.get(path)
            if (!Files.isDirectory(dir)) throw NoSuchFileException(path)
            val items = ArrayList<FileItem>()
            Files.newDirectoryStream(dir).use { stream ->
                for (entry in stream) {
                    ensureActive()
                    val name = entry.fileName?.toString() ?: continue
                    if (!showHidden && name.startsWith(".")) continue
                    items += entry.toFileItem(name, showHidden)
                }
            }
            items.sortedWith(sort.comparator(foldersFirst))
        }

    @Suppress("DEPRECATION")
    override fun observeChanges(path: String): Flow<Unit> = callbackFlow {
        val mask = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO or FileObserver.CLOSE_WRITE or FileObserver.DELETE_SELF
        val observer = object : FileObserver(path, mask) {
            override fun onEvent(event: Int, name: String?) { trySend(Unit) }
        }
        observer.startWatching()
        val self = java.io.File(path).absolutePath
        val local = launch { com.cyberav3s.core.data.operation.LocalChanges.events.collect { if (self in it) trySend(Unit) } }
        awaitClose { observer.stopWatching(); local.cancel() }
    }

    override suspend fun stat(path: String): FileItem? = withContext(io) {
        if (RestrictedStorage.isRestricted(path) && RestrictedStorage.hasAccess(path)) {
            return@withContext RestrictedStorage.stat(path)?.let { RestrictedStorage.toFileItem(it) }
        }
        val p = Paths.get(path)
        if (!Files.exists(p)) null else p.toFileItem(p.fileName?.toString() ?: path)
    }

    private fun Path.toFileItem(name: String, showHidden: Boolean = false): FileItem {
        val attrs = try {
            Files.readAttributes(this, BasicFileAttributes::class.java)
        } catch (_: IOException) {
            null
        }
        val isDir = attrs?.isDirectory ?: false
        return FileItem(
            path = toString(),
            name = name,
            isDirectory = isDir,
            childCount = if (isDir) toFile().list()?.count { showHidden || !it.startsWith(".") } else null,
            sizeBytes = if (attrs?.isRegularFile == true) attrs.size() else 0L,
            modifiedMillis = attrs?.lastModifiedTime()?.toMillis() ?: 0L,
        )
    }

}
