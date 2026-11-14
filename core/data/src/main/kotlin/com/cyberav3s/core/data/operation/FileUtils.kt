package com.cyberav3s.core.data.operation

import com.cyberav3s.core.data.storage.RestrictedStorage
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

internal fun Path.isRestricted(): Boolean = RestrictedStorage.isRestricted(toString())

internal fun Path.existsAny(): Boolean =
    if (isRestricted()) RestrictedStorage.exists(toString()) else Files.exists(this, LinkOption.NOFOLLOW_LINKS)

internal fun Path.isDirectoryAny(): Boolean =
    if (isRestricted()) RestrictedStorage.stat(toString())?.isDirectory == true else Files.isDirectory(this, LinkOption.NOFOLLOW_LINKS)

internal fun Path.treeSize(): Long {
    if (isRestricted()) return runCatching { RestrictedStorage.treeSize(toString()) }.getOrDefault(0L)
    if (!Files.isDirectory(this, LinkOption.NOFOLLOW_LINKS)) return runCatching { Files.size(this) }.getOrDefault(0L)
    var total = 0L
    Files.walkFileTree(this, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
            if (attrs.isRegularFile) total += attrs.size()
            return FileVisitResult.CONTINUE
        }
        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
    })
    return total
}

internal fun Path.deleteTree() {
    if (isRestricted()) { if (existsAny()) RestrictedStorage.delete(toString()); return }
    if (!Files.exists(this, LinkOption.NOFOLLOW_LINKS)) return
    Files.walkFileTree(this, object : SimpleFileVisitor<Path>() {
        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult { Files.deleteIfExists(file); return FileVisitResult.CONTINUE }
        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult { Files.deleteIfExists(dir); return FileVisitResult.CONTINUE }
        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
    })
}

internal fun uniqueChild(dir: Path, name: String): Path {
    var candidate = dir.resolve(name)
    if (!candidate.existsAny()) return candidate
    val dot = name.lastIndexOf('.')
    val (base, ext) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
    var n = 1
    while (true) {
        candidate = dir.resolve("$base ($n)$ext")
        if (!candidate.existsAny()) return candidate
        n++
    }
}
