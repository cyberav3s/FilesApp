package com.cyberav3s.core.network

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

data class TransferProgress(val index: Int, val total: Int, val name: String, val bytesDone: Long, val bytesTotal: Long) {
    val fraction: Float get() = if (total == 0) 0f else ((index + if (bytesTotal > 0) bytesDone.toFloat() / bytesTotal else 0f) / total).coerceIn(0f, 1f)
}

data class TransferResult(val done: Int, val failed: Int, val firstError: RemoteException? = null)

@Singleton
class RemoteTransfers @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: RemoteSessions,
) {
    suspend fun openCopy(serverId: Long, entry: RemoteEntry, onProgress: (TransferProgress) -> Unit): File {
        val dir = File(context.cacheDir, "remote/$serverId/${entry.path.hashCode().toUInt()}").apply { mkdirs() }
        val out = File(dir, entry.name.ifBlank { "file" })
        if (out.length() == entry.sizeBytes && out.lastModified() == entry.modifiedMillis && entry.modifiedMillis > 0) return out
        val tmp = File(dir, ".partial")
        sessions.use(serverId) { fs, check ->
            tmp.outputStream().use { o -> fs.download(entry.path, o, { onProgress(TransferProgress(0, 1, entry.name, it, entry.sizeBytes)) }, check) }
        }
        out.delete(); tmp.renameTo(out)
        if (entry.modifiedMillis > 0) out.setLastModified(entry.modifiedMillis)
        return out
    }

    suspend fun download(serverId: Long, serverName: String, entries: List<RemoteEntry>, onProgress: (TransferProgress) -> Unit): Pair<TransferResult, File> {
        @Suppress("DEPRECATION")
        val root = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), safeName(serverName)).apply { mkdirs() }
        val plan = ArrayList<Pair<RemoteEntry, File>>()
        sessions.use(serverId) { fs, check ->
            fun expand(e: RemoteEntry, into: File) {
                check()
                if (e.isDirectory) {
                    val dir = uniqueChild(into, safeName(e.name)).apply { mkdirs() }
                    fs.list(e.path).forEach { expand(it, dir) }
                } else plan += e to uniqueChild(into, safeName(e.name))
            }
            entries.forEach { expand(it, root) }
        }
        var ok = 0; var failed = 0; var first: RemoteException? = null
        plan.forEachIndexed { i, (e, target) ->
            try {
                val tmp = File(target.parentFile, ".${target.name}.part")
                sessions.use(serverId) { fs, check ->
                    tmp.outputStream().use { o -> fs.download(e.path, o, { onProgress(TransferProgress(i, plan.size, e.name, it, e.sizeBytes)) }, check) }
                }
                tmp.renameTo(target)
                if (e.modifiedMillis > 0) target.setLastModified(e.modifiedMillis)
                ok++
            } catch (ex: Exception) {
                if (ex is kotlinx.coroutines.CancellationException) throw ex
                failed++; if (first == null) first = ex as? RemoteException ?: RemoteException.Failed(ex.message ?: "Download failed", ex)
            }
        }
        if (plan.isNotEmpty()) MediaScannerConnection.scanFile(context, plan.map { it.second.absolutePath }.toTypedArray(), null, null)
        return TransferResult(ok, failed, first) to root
    }

    suspend fun upload(
        serverId: Long,
        sources: List<String>,
        remoteDir: String,
        onProgress: (TransferProgress) -> Unit,
        onUploaded: (String) -> Unit = {},
    ): TransferResult {
        data class Item(val name: String, val size: Long, val local: String?, val open: () -> InputStream, val remoteParent: String, val relDirs: List<String>)
        val items = ArrayList<Item>()
        val dirs = LinkedHashSet<String>()
        fun addLocal(f: File, parent: String, rel: List<String>) {
            if (f.isDirectory) {
                val d = childPath(parent, f.name); dirs += d
                f.listFiles().orEmpty().sortedBy { it.name }.forEach { addLocal(it, d, rel + f.name) }
            } else items += Item(f.name, f.length(), f.absolutePath, { f.inputStream() }, parent, rel)
        }
        sources.forEach { s ->
            if (s.startsWith("content://")) {
                val uri = Uri.parse(s)
                val (name, size) = describe(uri)
                items += Item(name, size, null, { context.contentResolver.openInputStream(uri) ?: throw RemoteException.Failed("Can't read $name") }, remoteDir, emptyList())
            } else addLocal(File(s), remoteDir, emptyList())
        }
        var ok = 0; var failed = 0; var first: RemoteException? = null
        val renamed = HashMap<String, String>()
        sessions.use(serverId) { fs, _ ->
            val existing = fs.list(remoteDir).map { it.name }.toMutableSet()
            fun unique(name: String): String {
                if (name !in existing) return name.also { existing += it }
                val dot = name.lastIndexOf('.'); val (b, e) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
                var n = 1; while ("$b ($n)$e" in existing) n++
                return "$b ($n)$e".also { existing += it }
            }
            dirs.filter { parentPath(it) == normalizePath(remoteDir) }.forEach { renamed[it] = childPath(remoteDir, unique(nameOf(it))) }
            items.filter { it.relDirs.isEmpty() }.forEach { renamed[childPath(remoteDir, it.name)] = childPath(remoteDir, unique(it.name)) }
            dirs.forEach { d -> runCatching { fs.mkdir(remap(d, renamed)) } }
        }
        items.forEachIndexed { i, item ->
            val target = remap(childPath(item.remoteParent, item.name), renamed)
            try {
                sessions.use(serverId) { fs, check ->
                    item.open().use { input -> fs.upload(input, item.size, target, { onProgress(TransferProgress(i, items.size, item.name, it, item.size)) }, check) }
                }
                ok++
                item.local?.let(onUploaded)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failed++; if (first == null) first = e as? RemoteException ?: RemoteException.Failed(e.message ?: "Upload failed", e)
            }
        }
        return TransferResult(ok, failed, first)
    }

    private fun remap(path: String, renamed: Map<String, String>): String {
        renamed[path]?.let { return it }
        val hit = renamed.keys.firstOrNull { path.startsWith("$it/") } ?: return path
        return renamed.getValue(hit) + path.removePrefix(hit)
    }

    private fun describe(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"; var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { c.getString(0)?.let { name = it }; if (!c.isNull(1)) size = c.getLong(1) }
            }
        }
        return name to size
    }

    fun clearCache(serverId: Long) { File(context.cacheDir, "remote/$serverId").deleteRecursively() }

    private companion object {
        fun safeName(raw: String): String =
            raw.substringAfterLast('/').substringAfterLast('\\').filter { it >= ' ' && it !in "<>:\"|?*" }.trim().trimStart('.').ifBlank { "file" }

        fun uniqueChild(dir: File, name: String): File {
            var c = File(dir, name); if (!c.exists()) return c
            val dot = name.lastIndexOf('.'); val (b, e) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
            var n = 1; while (true) { c = File(dir, "$b ($n)$e"); if (!c.exists()) return c; n++ }
        }
    }
}
