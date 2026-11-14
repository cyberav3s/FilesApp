package com.cyberav3s.core.cloud

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

@Singleton
class DriveRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: GoogleAuth,
) {
    private val api = DriveApi(token = { auth.token() }, onUnauthorized = { auth.invalidate(it) })

    val account get() = auth.account

    suspend fun list(folderId: String): List<DriveItem> = io { api.list(folderId) }
    suspend fun quota(): DriveQuota = io { api.quota() }
    suspend fun createFolder(parentId: String, name: String) = io { api.createFolder(parentId, name) }
    suspend fun rename(id: String, name: String) = io { api.rename(id, name) }
    suspend fun trash(ids: List<String>) = io { ids.forEach { api.trash(it) } }

    suspend fun openCopy(item: DriveItem, onProgress: (DriveProgress) -> Unit): File = io {
        val dir = File(context.cacheDir, "drive/${item.id}").apply { mkdirs() }
        val out = File(dir, safeName(item.localName))
        if (out.exists() && item.modifiedMillis > 0 && out.lastModified() == item.modifiedMillis && (item.export != null || out.length() == item.sizeBytes)) return@io out
        val tmp = File(dir, ".partial")
        val ctx = coroutineContext
        try {
            tmp.outputStream().use { o -> api.download(item, o, { onProgress(DriveProgress(0, 1, item.name, it, item.sizeBytes)) }, { ctx.ensureActive() }) }
        } catch (e: Exception) {
            tmp.delete(); throw e
        }
        out.delete(); tmp.renameTo(out)
        if (item.modifiedMillis > 0) out.setLastModified(item.modifiedMillis)
        out
    }

    suspend fun download(items: List<DriveItem>, onProgress: (DriveProgress) -> Unit): Pair<DriveTransferResult, File> = io {
        @Suppress("DEPRECATION")
        val root = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Google Drive").apply { mkdirs() }
        val plan = ArrayList<Pair<DriveItem, File>>()
        suspend fun expand(i: DriveItem, into: File) {
            coroutineContext.ensureActive()
            when {
                i.isFolder -> { val d = unique(into, safeName(i.name)).apply { mkdirs() }; api.list(i.id).forEach { expand(it, d) } }
                else -> plan += i to File(into, safeName(i.localName))
            }
        }
        items.forEach { expand(it, root) }
        var ok = 0; var failed = 0; var first: DriveException? = null
        val saved = ArrayList<String>()
        val ctx = coroutineContext
        plan.forEachIndexed { idx, (item, target) ->
            val tmp = File(target.parentFile, ".${target.name}.part")
            try {
                tmp.outputStream().use { o -> api.download(item, o, { onProgress(DriveProgress(idx, plan.size, item.name, it, item.sizeBytes)) }, { ctx.ensureActive() }) }
                val dest = unique(target.parentFile!!, target.name)
                if (!tmp.renameTo(dest)) throw DriveException.Failed("Couldn't save ${dest.name}")
                if (item.modifiedMillis > 0) dest.setLastModified(item.modifiedMillis)
                saved += dest.absolutePath
                ok++
            } catch (e: Exception) {
                tmp.delete()
                if (e is kotlinx.coroutines.CancellationException) throw e
                android.util.Log.w("DriveRepository", "Download failed: ${item.name} (${item.mimeType})", e)
                failed++; if (first == null) first = e.asDrive()
            }
        }
        if (saved.isNotEmpty()) MediaScannerConnection.scanFile(context, saved.toTypedArray(), null, null)
        DriveTransferResult(ok, failed, first) to root
    }

    suspend fun upload(parentId: String, sources: List<String>, onProgress: (DriveProgress) -> Unit, onUploaded: (String) -> Unit = {}): DriveTransferResult = io {
        class Item(val name: String, val size: Long, val local: String?, val open: () -> InputStream, val folderKey: File?)
        val items = ArrayList<Item>()
        val folders = ArrayList<File>()
        fun add(f: File) {
            if (f.isDirectory) { folders += f; f.listFiles().orEmpty().sortedBy { it.name }.forEach(::add) }
            else items += Item(f.name, f.length(), f.absolutePath, { f.inputStream() }, f.parentFile)
        }
        val topFiles = HashSet<String>()
        sources.forEach { s ->
            if (s.startsWith("content://")) {
                val uri = Uri.parse(s); val (name, size) = describe(uri)
                items += Item(name, size, null, { context.contentResolver.openInputStream(uri) ?: throw DriveException.Failed("Can't read $name") }, null)
            } else { val f = File(s); if (f.isFile) topFiles += f.absolutePath; add(f) }
        }
        val ids = HashMap<String, String>()
        val topDirs = sources.filterNot { it.startsWith("content://") }.map { File(it).absolutePath }.toSet()
        for (d in folders) {
            val parent = if (d.absolutePath in topDirs) parentId else ids[d.parentFile?.absolutePath] ?: parentId
            ids[d.absolutePath] = api.createFolder(parent, d.name).id
        }
        var ok = 0; var failed = 0; var first: DriveException? = null
        val ctx = coroutineContext
        items.forEachIndexed { idx, item ->
            val parent = item.folderKey?.absolutePath?.let { if (item.local in topFiles) null else ids[it] } ?: parentId
            try {
                item.open().use { input ->
                    api.upload(parent, item.name, mimeOf(item.name), item.size, input, { onProgress(DriveProgress(idx, items.size, item.name, it, item.size)) }, { ctx.ensureActive() })
                }
                ok++; item.local?.let(onUploaded)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed++; if (first == null) first = e.asDrive()
            }
        }
        DriveTransferResult(ok, failed, first)
    }

    fun clearCache() { File(context.cacheDir, "drive").deleteRecursively() }

    suspend fun disconnect() { auth.disconnect(); withContext(Dispatchers.IO) { clearCache() } }

    private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    private fun describe(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"; var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { c.getString(0)?.let { name = it }; if (!c.isNull(1)) size = c.getLong(1) }
            }
        }
        return name to size
    }

    private fun Exception.asDrive(): DriveException = this as? DriveException ?: DriveException.Failed(message ?: "Transfer failed", this)

    private companion object {
        fun mimeOf(name: String) = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

        fun safeName(raw: String): String = raw.replace('/', '_').replace('\\', '_').filter { it >= ' ' && it !in "<>:\"|?*" }.trim().trimStart('.').ifBlank { "file" }

        fun unique(dir: File, name: String): File {
            var c = File(dir, name); if (!c.exists()) return c
            val dot = name.lastIndexOf('.'); val (b, e) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
            var n = 1; while (true) { c = File(dir, "$b ($n)$e"); if (!c.exists()) return c; n++ }
        }
    }
}
