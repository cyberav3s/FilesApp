package com.cyberav3s.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.cyberav3s.core.model.FileItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resolves an incoming ACTION_VIEW [uri] (`content://` or `file://`) into a local [FileItem]
 * so every in-app viewer can open it without requiring MANAGE_EXTERNAL_STORAGE.
 */
internal suspend fun resolveExternalFile(
    context: Context,
    uri: Uri,
    intentMime: String?,
): FileItem? = withContext(Dispatchers.IO) {
    runCatching {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val direct = uri.path?.let(::File)
            if (direct != null && direct.isFile && direct.canRead()) {
                return@runCatching FileItem(
                    path = direct.absolutePath,
                    name = direct.name,
                    isDirectory = false,
                    sizeBytes = direct.length(),
                    modifiedMillis = direct.lastModified(),
                )
            }
        }

        val resolver = context.contentResolver
        var displayName: String? = null
        var sizeHint = -1L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) displayName = c.getString(nameIdx)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeHint = c.getLong(sizeIdx)
                }
            }
        }

        val mime = intentMime?.takeIf { it.isNotBlank() && it != "*/*" && it != "application/octet-stream" }
            ?: resolver.getType(uri)?.takeIf { it.isNotBlank() && it != "*/*" }
        val guessedExt = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }

        val rawName = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "file"
        val cleanBase = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "file" }
        val finalName = if (cleanBase.contains('.') || guessedExt.isNullOrBlank()) cleanBase else "$cleanBase.$guessedExt"

        val sharedRoot = File(context.cacheDir, "shared").apply { mkdirs() }
        val bucket = File(sharedRoot, System.currentTimeMillis().toString(36)).apply { mkdirs() }
        val target = File(bucket, finalName)

        resolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
        } ?: return@runCatching null

        FileItem(
            path = target.absolutePath,
            name = target.name,
            isDirectory = false,
            sizeBytes = if (target.length() > 0) target.length() else sizeHint.coerceAtLeast(0L),
            modifiedMillis = target.lastModified(),
        )
    }.getOrNull()
}
