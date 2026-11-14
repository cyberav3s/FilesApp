package com.cyberav3s.core.model

data class FileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val kind: FileKind = FileTypes.kindOf(name, isDirectory),
    val childCount: Int? = null,
)
