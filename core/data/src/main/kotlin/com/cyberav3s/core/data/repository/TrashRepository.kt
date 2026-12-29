package com.cyberav3s.core.data.repository

import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.operation.deleteTree
import com.cyberav3s.core.data.operation.treeSize
import com.cyberav3s.core.data.operation.uniqueChild
import com.cyberav3s.core.database.dao.StarredDao
import com.cyberav3s.core.database.dao.TrashDao
import com.cyberav3s.core.database.model.TrashEntity
import com.cyberav3s.core.model.TrashEntry
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

interface TrashRepository {
    fun observe(): Flow<List<TrashEntry>>
    suspend fun trash(paths: List<String>): Int = trashWithIds(paths).size
    suspend fun trashWithIds(paths: List<String>, onProgress: (done: Int, total: Int, name: String) -> Unit = { _, _, _ -> }): List<Long>
    suspend fun restore(ids: List<Long>): Int
    suspend fun deleteForever(ids: List<Long>, onProgress: (done: Int, total: Int, name: String) -> Unit = { _, _, _ -> }): Long
    suspend fun emptyTrash(): Long
    suspend fun purgeExpired(retentionDays: Int): Int
}

internal class DefaultTrashRepository @Inject constructor(
    private val dao: TrashDao,
    private val starred: StarredDao,
    private val volumes: VolumeResolver,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : TrashRepository {

    override fun observe(): Flow<List<TrashEntry>> = dao.observeAll().map { rows ->
        rows.map { TrashEntry(it.id, it.name, it.originalPath, it.sizeBytes, it.deletedAtMillis, it.isDirectory) }
    }

    override suspend fun trashWithIds(paths: List<String>, onProgress: (done: Int, total: Int, name: String) -> Unit): List<Long> = withContext(io) {
        val ids = ArrayList<Long>()
        val total = paths.size
        paths.forEachIndexed { index, p ->
            val src = Paths.get(p)
            val displayName = src.fileName?.toString().orEmpty()
            onProgress(index, total, displayName)
            if (com.cyberav3s.core.data.storage.RestrictedStorage.isRestricted(p)) {
                runCatching { com.cyberav3s.core.data.storage.RestrictedStorage.delete(p) }
                onProgress(index + 1, total, displayName)
                return@forEachIndexed
            }
            if (!Files.exists(src, LinkOption.NOFOLLOW_LINKS)) {
                onProgress(index + 1, total, displayName)
                return@forEachIndexed
            }
            val dir = volumes.trashDirFor(p)
            Files.createDirectories(dir)
            runCatching { Files.createFile(dir.resolve(".nomedia")) }
            val name = src.fileName.toString()
            val target = uniqueChild(dir, "${System.currentTimeMillis().toString(36)}_$name")
            val size = src.treeSize()
            val isDir = Files.isDirectory(src, LinkOption.NOFOLLOW_LINKS)
            try {
                Files.move(src, target)
            } catch (_: IOException) {
                onProgress(index + 1, total, displayName)
                return@forEachIndexed
            }
            ids += dao.insert(TrashEntity(originalPath = p, trashPath = target.toString(), name = name, sizeBytes = size, deletedAtMillis = System.currentTimeMillis(), isDirectory = isDir))
            starred.delete(p)
            onProgress(index + 1, total, displayName)
        }
        com.cyberav3s.core.data.operation.LocalChanges.parentsOf(paths)
        com.cyberav3s.core.common.FileRemovals.notify(paths.filterNot { java.io.File(it).exists() })
        ids
    }

    override suspend fun restore(ids: List<Long>): Int = withContext(io) {
        var restored = 0
        val rows = dao.getByIds(ids)
        rows.forEach { row ->
            val from = Paths.get(row.trashPath)
            if (Files.exists(from, LinkOption.NOFOLLOW_LINKS)) {
                val original = Paths.get(row.originalPath)
                val parent = original.parent
                if (parent != null) Files.createDirectories(parent)
                val target = if (parent != null) uniqueChild(parent, original.fileName.toString()) else original
                try { Files.move(from, target); restored++ } catch (_: IOException) { return@forEach }
            }
            dao.deleteByIds(listOf(row.id))
        }
        com.cyberav3s.core.data.operation.LocalChanges.parentsOf(rows.map { it.originalPath })
        restored
    }

    override suspend fun deleteForever(ids: List<Long>, onProgress: (done: Int, total: Int, name: String) -> Unit): Long = withContext(io) {
        var freed = 0L
        val rows = dao.getByIds(ids)
        val total = rows.size
        rows.forEachIndexed { index, row ->
            onProgress(index, total, row.name)
            val p = Paths.get(row.trashPath)
            freed += runCatching { p.treeSize() }.getOrDefault(0L)
            p.deleteTree()
            onProgress(index + 1, total, row.name)
        }
        dao.deleteByIds(ids)
        freed
    }

    override suspend fun emptyTrash(): Long = deleteForever(withContext(io) { dao.getAll() }.map { it.id })

    override suspend fun purgeExpired(retentionDays: Int): Int {
        val cutoff = System.currentTimeMillis() - retentionDays * 86_400_000L
        val expired = withContext(io) { dao.getOlderThan(cutoff) }
        if (expired.isNotEmpty()) deleteForever(expired.map { it.id })
        return expired.size
    }
}
