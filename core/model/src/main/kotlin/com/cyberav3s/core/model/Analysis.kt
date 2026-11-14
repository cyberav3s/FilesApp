package com.cyberav3s.core.model

data class TrashEntry(
    val id: Long,
    val name: String,
    val originalPath: String,
    val sizeBytes: Long,
    val deletedAtMillis: Long,
    val isDirectory: Boolean,
) {
    val kind: FileKind get() = FileTypes.kindOf(name, isDirectory)
}

enum class BreakdownCategory { Images, Videos, Audio, Documents, Archives, AppsOther }

data class StorageBreakdown(
    val totalBytes: Long,
    val freeBytes: Long,
    val usage: Map<BreakdownCategory, Long>,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
}

enum class CleanKind { Junk, Duplicates, Large, Installers }

data class CleanCategory(val kind: CleanKind, val items: List<FileItem>) {
    val totalBytes: Long get() = items.sumOf { it.sizeBytes }
}

enum class JunkGroup { Thumbnails, Temporary, EmptyFolders, Logs;
    companion object {
        fun of(item: FileItem): JunkGroup = when {
            item.isDirectory -> EmptyFolders
            item.path.contains("/.thumbnails/") -> Thumbnails
            FileTypes.extensionOf(item.name) == "log" -> Logs
            else -> Temporary
        }
    }
}

data class ScanProgress(val itemsSeen: Int, val fraction: Float)

data class CleanScan(val categories: List<CleanCategory>, val finishedAtMillis: Long = System.currentTimeMillis()) {
    val totalBytes: Long get() = categories.sumOf { it.totalBytes }
    fun of(kind: CleanKind): CleanCategory = categories.first { it.kind == kind }
}
