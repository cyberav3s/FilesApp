package com.cyberav3s.core.archive

import com.cyberav3s.core.model.ArchiveFormat

open class ArchiveException(message: String, cause: Throwable? = null) : Exception(message, cause)
class PasswordRequiredException : ArchiveException("This archive is password protected")
class WrongPasswordException : ArchiveException("Incorrect password")
class CorruptArchiveException(cause: Throwable? = null) : ArchiveException("The archive is damaged, incomplete or unsupported", cause)
class UnsupportedArchiveException : ArchiveException("This archive version isn't supported on this device")
class MissingPartsException(val parts: List<ArchivePart>) : ArchiveException("A part of this split archive is missing")

interface NativeArchiveBackend {
    fun list(file: java.io.File, password: String?): ArchiveListing
    fun extract(file: java.io.File, password: String?, wanted: (String) -> Boolean, sink: (ArchiveEntry, java.io.InputStream) -> Unit)
    fun listNative(file: java.io.File, password: String?, format: ArchiveFormat): ArchiveListing = throw UnsupportedArchiveException()
    fun extractNative(file: java.io.File, password: String?, format: ArchiveFormat, wanted: (String) -> Boolean, sink: (ArchiveEntry, java.io.InputStream) -> Unit): Unit =
        throw UnsupportedArchiveException()
}

data class NativeItem(val file: java.io.File, val name: String)

interface NativeArchiveWriter {
    fun create7z(
        sources: List<NativeItem>,
        output: java.io.File,
        level: Int,
        solid: Boolean,
        password: String?,
        encryptNames: Boolean,
        onBytes: (Long) -> Unit,
        checkCancelled: () -> Unit,
    )
}

private val RAR5_SIGNATURE = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)

fun isRar5(file: java.io.File): Boolean = runCatching {
    file.inputStream().use { val head = ByteArray(8); it.read(head) == 8 && head.contentEquals(RAR5_SIGNATURE) }
}.getOrDefault(false)

data class ArchiveEntry(
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val compressedSize: Long,
    val modifiedMillis: Long,
    val incomplete: Boolean = false,
    val unixMode: Int? = null,
    val owner: String? = null,
) {
    val name: String get() = path.substringAfterLast('/')
    val parent: String get() = path.substringBeforeLast('/', "")
}

data class ArchiveDetails(
    val badges: List<String> = emptyList(),
    val extractOnly: Boolean = false,
    val recoveryRecord: Boolean = false,
    val parts: List<ArchivePart> = emptyList(),
    val single: SingleFileInfo? = null,
    val image: DiskImageInfo? = null,
)

data class ArchivePart(val name: String, val present: Boolean)

data class SingleFileInfo(
    val innerName: String,
    val uncompressedBytes: Long?,
    val modifiedMillis: Long?,
    val blockSizeKb: Int? = null,
    val checksumOk: Boolean? = null,
)

data class DiskImageInfo(
    val volumeLabel: String?,
    val fileSystems: List<String>,
    val bootable: Boolean,
    val bootDetail: String?,
    val createdMillis: Long?,
    val publisher: String?,
    val sizeBytes: Long,
)

data class ArchiveListing(
    val format: ArchiveFormat,
    val entries: List<ArchiveEntry>,
    val encrypted: Boolean,
    val details: ArchiveDetails = ArchiveDetails(),
) {
    val missingParts: List<ArchivePart> get() = details.parts.filterNot { it.present }
    val fileCount: Int get() = entries.count { !it.isDirectory }
    val totalBytes: Long get() = entries.filter { !it.isDirectory }.sumOf { it.size }

    fun children(dir: String): List<ArchiveEntry> {
        val prefix = if (dir.isEmpty()) "" else "$dir/"
        val folders = LinkedHashMap<String, ArchiveEntry>(); val files = ArrayList<ArchiveEntry>()
        for (e in entries) {
            if (!e.path.startsWith(prefix) || e.path == dir) continue
            val rest = e.path.removePrefix(prefix)
            val first = rest.substringBefore('/')
            if (rest.contains('/')) folders.getOrPut(first) { ArchiveEntry(prefix + first, true, 0, 0, e.modifiedMillis) }
            else if (e.isDirectory) folders.getOrPut(first) { e } else files += e
        }
        return folders.values.sortedBy { it.name.lowercase() } + files.sortedBy { it.name.lowercase() }
    }

    fun itemCountIn(dir: String): Int = children(dir).size
    fun entriesUnder(path: String): List<ArchiveEntry> = entries.filter { !it.isDirectory && (it.path == path || it.path.startsWith("$path/")) }
}

data class ExtractProgress(val bytesDone: Long, val bytesTotal: Long, val itemIndex: Int, val itemCount: Int, val currentName: String)
