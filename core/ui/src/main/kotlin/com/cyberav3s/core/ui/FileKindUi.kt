package com.cyberav3s.core.ui

import androidx.annotation.StringRes
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.model.FileCategory
import com.cyberav3s.core.model.FileKind

fun FileKind.icon(): Int = when (this) {
    FileKind.Folder -> FilesIcons.Folder
    FileKind.Image -> FilesIcons.Image
    FileKind.Video -> FilesIcons.Video
    FileKind.Audio -> FilesIcons.Audio
    FileKind.Document -> FilesIcons.Document
    FileKind.Archive -> FilesIcons.Archive
    FileKind.Apk -> FilesIcons.Android
    FileKind.Code -> FilesIcons.Code
    FileKind.Contact -> FilesIcons.Contacts
    FileKind.Other -> FilesIcons.FileGeneric
}

fun kindTint(kind: FileKind): androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color(
    when (kind) {
        FileKind.Folder -> 0xFFC5C5C5
        FileKind.Image -> 0xFF2563EB
        FileKind.Video -> 0xFF9333EA
        FileKind.Audio -> 0xFFEA580C
        FileKind.Document -> 0xFFD97706
        FileKind.Archive -> 0xFF0D9488
        FileKind.Apk -> 0xFF16A34A
        FileKind.Code -> 0xFF0891B2
        FileKind.Contact -> 0xFF65A30D
        FileKind.Other -> 0xFF64748B
    },
)

fun FileKind.tint(): androidx.compose.ui.graphics.Color = kindTint(this)

fun FileCategory.icon(): Int = when (this) {
    FileCategory.Images -> FilesIcons.Image
    FileCategory.Videos -> FilesIcons.Video
    FileCategory.Audio -> FilesIcons.Audio
    FileCategory.Documents -> FilesIcons.Document
    FileCategory.Apps -> FilesIcons.Apps
    FileCategory.Archives -> FilesIcons.Archive
    FileCategory.Code -> FilesIcons.Code
    FileCategory.Contacts -> FilesIcons.Contacts
}

@get:StringRes
val FileCategory.labelRes: Int
    get() = when (this) {
        FileCategory.Images -> R.string.category_images
        FileCategory.Videos -> R.string.category_videos
        FileCategory.Audio -> R.string.category_audio
        FileCategory.Documents -> R.string.category_documents
        FileCategory.Apps -> R.string.category_apps
        FileCategory.Archives -> R.string.category_archives
        FileCategory.Code -> R.string.category_code
        FileCategory.Contacts -> R.string.category_contacts
    }

private val SvgExtensions = setOf("svg", "svgz")

fun com.cyberav3s.core.model.FileItem.tileIcon(): Int =
    if (!isDirectory && name.substringAfterLast('.', "").lowercase() in SvgExtensions) FilesIcons.Svg else kind.icon()

fun com.cyberav3s.core.model.FileItem.tileTint(): androidx.compose.ui.graphics.Color =
    if (!isDirectory && name.substringAfterLast('.', "").lowercase() in SvgExtensions) androidx.compose.ui.graphics.Color(0xFFDB2777) else kind.tint()
