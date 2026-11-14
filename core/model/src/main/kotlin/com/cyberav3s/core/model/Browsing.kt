package com.cyberav3s.core.model

enum class FileCategory(val kinds: Set<FileKind>) {
    Images(setOf(FileKind.Image)),
    Videos(setOf(FileKind.Video)),
    Audio(setOf(FileKind.Audio)),
    Documents(setOf(FileKind.Document)),
    Apps(setOf(FileKind.Apk)),
    Archives(setOf(FileKind.Archive)),
    Code(setOf(FileKind.Code)),
    Contacts(setOf(FileKind.Contact)),
}

enum class SortField { Name, Size, Date, Type }

data class SortOrder(val field: SortField = SortField.Name, val ascending: Boolean = true)

enum class ViewMode { List, Grid }

enum class BrowserSource { Directory, Category, Recents, Starred }

fun SortOrder.comparator(foldersFirst: Boolean = true): Comparator<FileItem> {
    val byName = compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    val field: Comparator<FileItem> = when (this.field) {
        SortField.Name -> byName
        SortField.Size -> compareBy<FileItem> { it.sizeBytes }.then(byName)
        SortField.Date -> compareBy<FileItem> { it.modifiedMillis }.then(byName)
        SortField.Type -> compareBy<FileItem> { it.name.substringAfterLast('.', "").lowercase() }.then(byName)
    }
    val ordered = if (ascending) field else field.reversed()
    return if (foldersFirst) compareByDescending<FileItem> { it.isDirectory }.then(ordered) else ordered
}
