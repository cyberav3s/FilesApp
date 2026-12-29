package com.cyberav3s.core.data.repository

import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.operation.deleteTree
import com.cyberav3s.core.data.operation.treeSize
import com.cyberav3s.core.database.dao.StarredDao
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

sealed class FileOpException(message: String) : IOException(message) {
    class NameConflict(name: String) : FileOpException("'$name' already exists")
    class InvalidName(name: String) : FileOpException("Invalid name: '$name'")
}

interface FileOperationsRepository {
    suspend fun rename(path: String, newName: String): String
    suspend fun createFolder(parent: String, name: String): String
    suspend fun nameExists(parent: String, name: String): Boolean
    suspend fun treeSizeOf(path: String): Long
    suspend fun deletePermanently(paths: List<String>, onProgress: (done: Int, total: Int, name: String) -> Unit = { _, _, _ -> }): Long
}

internal class DefaultFileOperationsRepository @Inject constructor(
    private val starred: StarredDao,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : FileOperationsRepository {

    override suspend fun rename(path: String, newName: String): String = withContext(io) {
        val name = validate(newName)
        if (com.cyberav3s.core.data.storage.RestrictedStorage.isRestricted(path)) {
            val target = java.io.File(java.io.File(path).parentFile, name).path
            if (com.cyberav3s.core.data.storage.RestrictedStorage.exists(target)) throw FileOpException.NameConflict(name)
            com.cyberav3s.core.data.storage.RestrictedStorage.rename(path, name)
            com.cyberav3s.core.data.operation.LocalChanges.parentsOf(listOf(path))
            return@withContext target
        }
        val src = Paths.get(path)
        val target = src.resolveSibling(name)
        if (target == src) return@withContext path
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !src.fileName.toString().equals(name, ignoreCase = true)) {
            throw FileOpException.NameConflict(name)
        }
        Files.move(src, target)
        starred.rename(path, target.toString())
        com.cyberav3s.core.data.operation.LocalChanges.parentsOf(listOf(path))
        target.toString()
    }

    override suspend fun createFolder(parent: String, name: String): String = withContext(io) {
        val clean = validate(name)
        if (com.cyberav3s.core.data.storage.RestrictedStorage.isRestricted(parent)) {
            val target = "$parent/$clean"
            if (com.cyberav3s.core.data.storage.RestrictedStorage.exists(target)) throw FileOpException.NameConflict(clean)
            com.cyberav3s.core.data.storage.RestrictedStorage.createDirectory(parent, clean)
            com.cyberav3s.core.data.operation.LocalChanges.folders(parent)
            return@withContext target
        }
        val target = Paths.get(parent).resolve(clean)
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) throw FileOpException.NameConflict(clean)
        Files.createDirectory(target).toString().also { com.cyberav3s.core.data.operation.LocalChanges.folders(parent) }
    }

    override suspend fun nameExists(parent: String, name: String): Boolean = withContext(io) {
        val n = name.trim()
        n.isNotEmpty() && !n.contains('/') && (
            if (com.cyberav3s.core.data.storage.RestrictedStorage.isRestricted(parent)) com.cyberav3s.core.data.storage.RestrictedStorage.exists("$parent/$n")
            else Files.exists(Paths.get(parent).resolve(n), LinkOption.NOFOLLOW_LINKS)
        )
    }

    override suspend fun treeSizeOf(path: String): Long = withContext(io) { Paths.get(path).treeSize() }

    override suspend fun deletePermanently(paths: List<String>, onProgress: (done: Int, total: Int, name: String) -> Unit): Long = withContext(io) {
        var freed = 0L
        val total = paths.size
        paths.forEachIndexed { index, p ->
            val path = Paths.get(p)
            onProgress(index, total, path.fileName?.toString().orEmpty())
            freed += path.treeSize()
            path.deleteTree()
            starred.delete(p)
            onProgress(index + 1, total, path.fileName?.toString().orEmpty())
        }
        com.cyberav3s.core.data.operation.LocalChanges.parentsOf(paths)
        com.cyberav3s.core.common.FileRemovals.notify(paths)
        freed
    }

    private fun validate(raw: String): String {
        val name = raw.trim()
        if (name.isEmpty() || name == "." || name == ".." || name.contains('/') || name.contains('\u0000') || name.length > 255) {
            throw FileOpException.InvalidName(raw)
        }
        return name
    }
}
