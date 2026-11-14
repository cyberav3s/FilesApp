package com.cyberav3s.core.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import com.cyberav3s.core.model.FileItem
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

class RestrictedFolderException(val path: String) : IOException("Access to $path needs a folder grant")

data class RestrictedEntry(val name: String, val path: String, val isDirectory: Boolean, val size: Long, val modified: Long)

object RestrictedStorage {
    private const val AUTHORITY = "com.android.externalstorage.documents"
    private val ROOTS = listOf("Android/data", "Android/obb")

    @Volatile private var appContext: Context? = null

    fun install(context: Context) { appContext = context.applicationContext }

    private val context: Context get() = appContext ?: error("RestrictedStorage.install() was not called")

    fun isRestricted(path: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val split = split(path) ?: return false
        if (ROOTS.none { split.second == it || split.second.startsWith("$it/") }) return false
        return !directlyAccessible(split.first, split.second, path)
    }

    private fun directlyAccessible(volumeRoot: String, rel: String, path: String): Boolean {
        if (isObb(rel)) return obbReadable(volumeRoot)
        if (rel == "Android/data") return false
        val f = File(path)
        return f.exists() && f.canRead() && (!f.isDirectory || f.list() != null)
    }

    private fun isObb(rel: String) = rel == "Android/obb" || rel.startsWith("Android/obb/")

    /**
     * Android 11+ hides other apps' Android/obb folders from everyone except apps that are allowed to
     * install packages. The folder still "lists" for us, but shows at most our own folder, so it only
     * counts as readable when the install-apps access is granted or other apps' folders are visible.
     */
    private fun obbReadable(volumeRoot: String): Boolean {
        val files = File("$volumeRoot/Android/obb").listFiles() ?: return false
        return canInstallPackages() || files.any { it.name != context.packageName }
    }

    private fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    /** True for Android/obb paths that become readable once "Install unknown apps" is allowed for Files. */
    fun needsInstallerAccess(path: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val (_, rel) = volumeRootAndRel(path) ?: return false
        return isObb(rel) && !canInstallPackages()
    }

    fun installerAccessIntent(): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))

    fun virtualChildren(path: String): List<FileItem>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val (_, rel) = volumeRootAndRel(path) ?: return null
        if (rel != "Android/data") return null
        val pm = context.packageManager
        val packages = runCatching { pm.getInstalledPackages(0) }.getOrDefault(emptyList())
        return packages.map { it.packageName }.distinct().sorted().map { pkg ->
            FileItem(path = "$path/$pkg", name = pkg, isDirectory = true, sizeBytes = 0L, modifiedMillis = 0L)
        }
    }

    fun restrictedRootOf(path: String): String? {
        val (volumeRoot, rel) = volumeRootAndRel(path) ?: return null
        val root = ROOTS.firstOrNull { rel == it || rel.startsWith("$it/") } ?: return null
        return "$volumeRoot/$root"
    }

    fun hasAccess(path: String): Boolean = treeFor(path) != null

    fun accessIntent(path: String): Intent {
        val root = grantTargetOf(path)
        val initial = DocumentsContract.buildDocumentUri(AUTHORITY, docIdOf(root) ?: "primary:")
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
    }

    private fun grantTargetOf(path: String): String {
        val root = restrictedRootOf(path) ?: return path
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return root
        val rest = File(path).absolutePath.trimEnd('/').removePrefix(root).trimStart('/')
        val first = rest.substringBefore('/')
        return if (first.isEmpty()) root else "$root/$first"
    }

    fun systemFilesIntent(path: String): Intent {
        val root = restrictedRootOf(path) ?: path
        val uri = DocumentsContract.buildDocumentUri(AUTHORITY, docIdOf(root) ?: "primary:")
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun takeGrant(uri: Uri): Boolean {
        if (uri.authority != AUTHORITY) return false
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }.isSuccess
    }

    fun list(path: String): List<RestrictedEntry> {
        val (tree, docId) = resolve(path)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val out = ArrayList<RestrictedEntry>()
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val isDir = c.getString(1) == DocumentsContract.Document.MIME_TYPE_DIR
                out += RestrictedEntry(name, "$path/$name", isDir, if (isDir) 0L else c.getLong(2), c.getLong(3))
            }
        } ?: throw FileNotFoundException(path)
        return out
    }

    fun toFileItem(e: RestrictedEntry, childCount: Int? = null) =
        FileItem(path = e.path, name = e.name, isDirectory = e.isDirectory, childCount = childCount, sizeBytes = e.size, modifiedMillis = e.modified)

    fun stat(path: String): RestrictedEntry? {
        val (tree, docId) = resolve(path)
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED),
                null, null, null,
            )?.use { c ->
                if (!c.moveToFirst()) null
                else {
                    val isDir = c.getString(0) == DocumentsContract.Document.MIME_TYPE_DIR
                    RestrictedEntry(File(path).name, path, isDir, if (isDir) 0L else c.getLong(1), c.getLong(2))
                }
            }
        }.getOrNull()
    }

    fun exists(path: String): Boolean = stat(path) != null

    fun openInput(path: String): InputStream {
        val (tree, docId) = resolve(path)
        return context.contentResolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, docId)) ?: throw FileNotFoundException(path)
    }

    fun createFile(parent: String, name: String): OutputStream {
        val (tree, docId) = resolve(parent)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
        val created = DocumentsContract.createDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, docId), mime, name)
            ?: throw IOException("Couldn't create $name")
        return context.contentResolver.openOutputStream(created, "w") ?: throw IOException("Couldn't write $name")
    }

    fun createDirectory(parent: String, name: String) {
        val (tree, docId) = resolve(parent)
        DocumentsContract.createDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, docId), DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: throw IOException("Couldn't create folder $name")
    }

    fun delete(path: String) {
        val (tree, docId) = resolve(path)
        if (!DocumentsContract.deleteDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, docId))) throw IOException("Couldn't delete $path")
    }

    fun rename(path: String, newName: String) {
        val (tree, docId) = resolve(path)
        DocumentsContract.renameDocument(context.contentResolver, DocumentsContract.buildDocumentUriUsingTree(tree, docId), newName)
            ?: throw IOException("Couldn't rename $path")
    }

    fun treeSize(path: String): Long {
        val e = stat(path) ?: return 0L
        if (!e.isDirectory) return e.size
        return list(path).sumOf { if (it.isDirectory) treeSize(it.path) else it.size }
    }

    private fun resolve(path: String): Pair<Uri, String> {
        val tree = treeFor(path) ?: throw RestrictedFolderException(path)
        val docId = docIdOf(path) ?: throw FileNotFoundException(path)
        return tree to docId
    }

    private fun treeFor(path: String): Uri? {
        val docId = docIdOf(path) ?: return null
        return context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission && it.uri.authority == AUTHORITY }
            .map { it.uri }
            .filter { runCatching { DocumentsContract.getTreeDocumentId(it) }.isSuccess }
            .filter { val tid = DocumentsContract.getTreeDocumentId(it); docId == tid || docId.startsWith("$tid/") || tid.endsWith(":") && docId.startsWith(tid) }
            .maxByOrNull { DocumentsContract.getTreeDocumentId(it).length }
    }

    private fun docIdOf(path: String): String? {
        val (volumeRoot, rel) = volumeRootAndRel(path) ?: return null
        val volumeId = if (volumeRoot == primaryRoot()) "primary" else File(volumeRoot).name
        return "$volumeId:$rel"
    }

    private fun split(path: String): Pair<String, String>? = volumeRootAndRel(path)

    private fun volumeRootAndRel(path: String): Pair<String, String>? {
        val abs = File(path).absolutePath.trimEnd('/')
        val primary = primaryRoot()
        if (abs == primary || abs.startsWith("$primary/")) return primary to abs.removePrefix(primary).trimStart('/')
        val m = Regex("^(/storage/[^/]+)(/.*)?$").find(abs) ?: return null
        val root = m.groupValues[1]
        if (root == "/storage/emulated" || root == "/storage/self") return null
        return root to m.groupValues[2].trimStart('/')
    }

    private fun primaryRoot(): String = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
}
