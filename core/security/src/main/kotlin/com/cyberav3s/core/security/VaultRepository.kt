package com.cyberav3s.core.security

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.database.dao.SafeItemDao
import com.cyberav3s.core.database.model.SafeItemEntity
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.model.FileTypes
import com.cyberav3s.core.security.crypto.Aead
import com.cyberav3s.core.security.crypto.StreamingAead
import com.cyberav3s.core.security.crypto.VaultFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import javax.crypto.SecretKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

data class SafeItem(
    val id: String,
    val name: String,
    val originalPath: String,
    val kind: FileKind,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val addedAtMillis: Long,
    val parentId: String? = null,
    val isDirectory: Boolean = false,
)

data class VaultProgress(val index: Int, val total: Int, val name: String, val bytesDone: Long, val bytesTotal: Long) {
    val fraction: Float get() = if (total == 0) 0f else (index + if (bytesTotal > 0) bytesDone.toFloat() / bytesTotal else 0f) / total
}

data class ImportResult(val imported: Int, val failed: Int, val originalsKept: Int)
data class RestoreResult(val restoredPaths: List<String>, val failed: Int)

@Singleton
class VaultRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: VaultManager,
    private val dao: SafeItemDao,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) {
    private val blobDir = File(context.noBackupFilesDir, "vault/blobs")
    private val viewDir = File(context.cacheDir, "vault_view")

    private val scope = CoroutineScope(SupervisorJob() + io)

    init {
        vault.addLockListener { scope.launch { wipeViewCache() } }
    }

    val items: Flow<List<SafeItem>> = vault.state.flatMapLatest { state ->
        if (state !is VaultState.Unlocked) flowOf(emptyList())
        else dao.observeAll().map { rows ->
            try { vault.withKey { key -> rows.mapNotNull { it.decode(key) } } } catch (_: VaultLockedException) { emptyList() }
        }
    }

    val count: Flow<Int> = dao.observeCount()

    suspend fun import(sources: List<String>, parentId: String? = null, onProgress: (VaultProgress) -> Unit = {}): ImportResult = withContext(io) {
        vault.withKey { key ->
            blobDir.mkdirs()
            val run = ImportRun(key, coroutineContext, sources.sumOf { countFiles(it) }, onProgress)
            for (raw in sources) {
                run.ctx.ensureActive()
                val dir = raw.takeUnless { it.startsWith("content://") }?.let(::File)?.takeIf { it.isDirectory && !isLink(it) }
                if (dir != null) hideFolder(run, dir, parentId)
                else {
                    val src = resolve(raw)
                    if (src == null) run.failed++ else hideFile(run, src, parentId)
                }
            }
            ImportResult(run.ok, run.failed, run.kept)
        }
    }

    suspend fun createFolder(name: String, parentId: String?): String = withContext(io) {
        vault.withKey { key ->
            val id = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            dao.insert(entity(key, id, name.trim(), "", FileKind.Folder, 0, now, parentId, isDirectory = true))
            id
        }
    }

    private class ImportRun(
        val key: SecretKey,
        val ctx: kotlin.coroutines.CoroutineContext,
        val total: Int,
        val onProgress: (VaultProgress) -> Unit,
    ) {
        var index = 0; var ok = 0; var failed = 0; var kept = 0
    }

    private suspend fun hideFolder(run: ImportRun, dir: File, parentId: String?) {
        val id = UUID.randomUUID().toString()
        dao.insert(entity(run.key, id, dir.name, dir.absolutePath, FileKind.Folder, 0, dir.lastModified(), parentId, isDirectory = true))
        dir.listFiles().orEmpty().sortedBy { it.name.lowercase() }.forEach { child ->
            run.ctx.ensureActive()
            when {
                isLink(child) -> Unit
                child.isDirectory -> hideFolder(run, child, id)
                else -> resolvePath(child.absolutePath)?.let { hideFile(run, it, id) } ?: run.failed++
            }
        }
        if (dir.listFiles()?.isEmpty() == true) dir.delete()
    }

    private suspend fun hideFile(run: ImportRun, src: Source, parentId: String?) {
        val index = run.index++
        run.onProgress(VaultProgress(index, run.total, src.name, 0, src.size))
        val id = UUID.randomUUID().toString()
        val tmp = File(blobDir, "$id.tmp")
        val blob = File(blobDir, "$id$BLOB_EXT")
        try {
            val read = FileOutputStream(tmp).use { fos ->
                val out = BufferedOutputStream(fos, BUFFER)
                val n = src.open().use { input ->
                    StreamingAead(run.key).encrypt(
                        BufferedInputStream(input, BUFFER), out,
                        onProgress = { done -> run.onProgress(VaultProgress(index, run.total, src.name, done, src.size)) },
                        ensureActive = { run.ctx.ensureActive() },
                    )
                }
                out.flush()
                fos.fd.sync()
                n
            }
            if (tmp.length() != VaultFormat.encryptedLength(read)) throw IOException("Short write")
            if (!tmp.renameTo(blob)) throw IOException("Rename failed")
            dao.insert(entity(run.key, id, src.name, src.originalPath, FileTypes.kindOf(src.name, false), read, src.modified, parentId, isDirectory = false))
            run.ok++
            if (!src.deleteOriginal()) run.kept++
        } catch (e: Exception) {
            tmp.delete(); blob.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            run.failed++
        }
    }

    private fun entity(key: SecretKey, id: String, name: String, originalPath: String, kind: FileKind, size: Long, modified: Long, parentId: String?, isDirectory: Boolean) =
        SafeItemEntity(
            id = id,
            encryptedName = Aead.seal(key, name.toByteArray(), aad(id, "name")),
            encryptedOriginalPath = Aead.seal(key, originalPath.toByteArray(), aad(id, "path")),
            kind = kind.name,
            sizeBytes = size,
            modifiedMillis = modified,
            addedAtMillis = System.currentTimeMillis(),
            parentId = parentId,
            isDirectory = isDirectory,
        )

    suspend fun restore(ids: List<String>, onProgress: (VaultProgress) -> Unit = {}): RestoreResult = withContext(io) {
        vault.withKey { key ->
            val all = dao.getAll()
            val children = all.groupBy { it.parentId }
            val selected = all.filter { it.id in ids }
            val run = RestoreRun(key, coroutineContext, selected.sumOf { countSubtreeFiles(it, children) }, onProgress, children)
            for (row in selected) {
                val item = row.decode(key)
                if (item == null) { run.failed++; continue }
                restoreRow(run, row, item, targetDirFor(item))
            }
            RestoreResult(run.restored, run.failed)
        }
    }

    private class RestoreRun(
        val key: SecretKey,
        val ctx: kotlin.coroutines.CoroutineContext,
        val total: Int,
        val onProgress: (VaultProgress) -> Unit,
        val children: Map<String?, List<SafeItemEntity>>,
    ) {
        var index = 0; var failed = 0
        val restored = mutableListOf<String>()
    }

    private suspend fun restoreRow(run: RestoreRun, row: SafeItemEntity, item: SafeItem, dir: File): Boolean {
        run.ctx.ensureActive()
        if (row.isDirectory) {
            val folder = uniqueChild(dir, item.name)
            if (!folder.mkdirs() && !folder.isDirectory) { run.failed += countSubtreeFiles(row, run.children); return false }
            var allOut = true
            for (child in run.children[row.id].orEmpty()) {
                val childItem = child.decode(run.key)
                if (childItem == null) { run.failed++; allOut = false; continue }
                if (!restoreRow(run, child, childItem, folder)) allOut = false
            }
            if (item.modifiedMillis > 0) folder.setLastModified(item.modifiedMillis)
            if (allOut) dao.deleteByIds(listOf(row.id))
            return allOut
        }
        val index = run.index++
        run.onProgress(VaultProgress(index, run.total, item.name, 0, item.sizeBytes))
        val target = uniqueChild(dir, item.name)
        val tmp = File(dir, ".${target.name}.restoring")
        return try {
            decryptTo(row.id, run.key, tmp) { done -> run.onProgress(VaultProgress(index, run.total, item.name, done, item.sizeBytes)) }
            if (!tmp.renameTo(target)) throw IOException("Rename failed")
            if (item.modifiedMillis > 0) target.setLastModified(item.modifiedMillis)
            blobFile(row.id).delete()
            dao.deleteByIds(listOf(row.id))
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
            run.restored += target.absolutePath
            true
        } catch (e: Exception) {
            tmp.delete()
            if (e is kotlinx.coroutines.CancellationException) throw e
            run.failed++
            false
        }
    }

    suspend fun delete(ids: List<String>) = withContext(io) {
        val children = dao.getAll().groupBy { it.parentId }
        val doomed = mutableListOf<String>()
        fun collect(id: String) { doomed += id; children[id].orEmpty().forEach { collect(it.id) } }
        ids.forEach(::collect)
        doomed.forEach { blobFile(it).delete(); File(viewDir, it).deleteRecursively() }
        doomed.chunked(500).forEach { dao.deleteByIds(it) }
    }

    private fun countSubtreeFiles(row: SafeItemEntity, children: Map<String?, List<SafeItemEntity>>): Int =
        if (!row.isDirectory) 1 else children[row.id].orEmpty().sumOf { countSubtreeFiles(it, children) }

    private fun countFiles(raw: String): Int {
        if (raw.startsWith("content://")) return 1
        val f = File(raw)
        if (!f.isDirectory || isLink(f)) return 1
        return f.listFiles().orEmpty().filterNot(::isLink).sumOf { if (it.isDirectory) countFiles(it.absolutePath) else 1 }
    }

    private fun isLink(f: File) = java.nio.file.Files.isSymbolicLink(f.toPath())

    suspend fun openForViewing(id: String): File = withContext(io) {
        vault.withKey { key ->
            val row = dao.getByIds(listOf(id)).firstOrNull()?.takeUnless { it.isDirectory } ?: throw IOException("Not found")
            val item = row.decode(key) ?: throw IOException("Corrupted entry")
            val dir = File(viewDir, id).apply { mkdirs() }
            val out = File(dir, item.name.ifBlank { id })
            if (out.length() != item.sizeBytes || !out.exists()) {
                val tmp = File(dir, ".partial")
                decryptTo(id, key, tmp) {}
                if (!tmp.renameTo(out)) throw IOException("Rename failed")
            }
            out
        }
    }

    suspend fun reset() = withContext(io) {
        blobDir.deleteRecursively()
        dao.deleteAll()
        wipeViewCache()
        vault.reset()
    }

    fun wipeViewCache() { viewDir.deleteRecursively() }

    private fun blobFile(id: String) = File(blobDir, "$id$BLOB_EXT")

    private suspend fun decryptTo(id: String, key: SecretKey, out: File, onProgress: (Long) -> Unit) {
        FileOutputStream(out).use { fos ->
            val buffered = BufferedOutputStream(fos, BUFFER)
            blobFile(id).inputStream().buffered(BUFFER).use { input ->
                val ctx = coroutineContext
                StreamingAead(key).decrypt(input, buffered, onProgress, ensureActive = { ctx.ensureActive() })
            }
            buffered.flush()
            fos.fd.sync()
        }
    }

    private fun SafeItemEntity.decode(key: SecretKey): SafeItem? = runCatching {
        SafeItem(
            id = id,
            name = String(Aead.open(key, encryptedName, aad(id, "name"))),
            originalPath = String(Aead.open(key, encryptedOriginalPath, aad(id, "path"))),
            kind = runCatching { FileKind.valueOf(kind) }.getOrDefault(FileKind.Other),
            sizeBytes = sizeBytes,
            modifiedMillis = modifiedMillis,
            addedAtMillis = addedAtMillis,
            parentId = parentId,
            isDirectory = isDirectory,
        )
    }.getOrNull()

    private fun targetDirFor(item: SafeItem): File {
        val original = item.originalPath.takeIf { it.isNotBlank() }?.let { File(it).parentFile }
        if (original != null && (original.isDirectory || original.mkdirs()) && original.canWrite()) return original
        @Suppress("DEPRECATION")
        return File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), RESTORE_FOLDER).apply { mkdirs() }
    }

    private class Source(
        val name: String,
        val size: Long,
        val modified: Long,
        val originalPath: String,
        val open: () -> InputStream,
        val deleteOriginal: () -> Boolean,
    )

    private fun resolve(raw: String): Source? = if (raw.startsWith("content://")) resolveUri(Uri.parse(raw)) else resolvePath(raw)

    private fun resolvePath(path: String): Source? {
        val f = File(path)
        if (!f.isFile || !f.canRead()) return null
        return Source(f.name, f.length(), f.lastModified(), f.absolutePath, { f.inputStream() }) {
            val deleted = f.delete()
            if (deleted) MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), null, null)
            deleted
        }
    }

    private fun resolveUri(uri: Uri): Source? {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        var modified = 0L
        runCatching {
            resolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { c.getString(it) }?.let { name = it }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                    c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED).takeIf { it >= 0 && !c.isNull(it) }?.let { modified = c.getLong(it) }
                }
            }
        }
        return Source(name.substringAfterLast('/'), size, modified, "", { resolver.openInputStream(uri) ?: throw IOException("Can't open") }) {
            runCatching { DocumentsContract.isDocumentUri(context, uri) && DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
        }
    }

    private companion object {
        const val BLOB_EXT = ".fsv"
        const val BUFFER = 128 * 1024
        const val RESTORE_FOLDER = "Safe folder"
        fun aad(id: String, field: String) = "$field:$id".toByteArray()

        fun uniqueChild(dir: File, name: String): File {
            var candidate = File(dir, name)
            if (!candidate.exists()) return candidate
            val dot = name.lastIndexOf('.')
            val (base, ext) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
            var n = 1
            while (true) {
                candidate = File(dir, "$base ($n)$ext")
                if (!candidate.exists()) return candidate
                n++
            }
        }
    }
}
