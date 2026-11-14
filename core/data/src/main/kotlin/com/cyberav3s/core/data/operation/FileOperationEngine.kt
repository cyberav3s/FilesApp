package com.cyberav3s.core.data.operation

import com.cyberav3s.core.data.storage.RestrictedStorage
import com.cyberav3s.core.archive.ArchiveEngine
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.model.ConflictDecision
import com.cyberav3s.core.model.ConflictInfo
import com.cyberav3s.core.model.OperationProblem
import com.cyberav3s.core.model.ProblemChoice
import com.cyberav3s.core.model.StorageVolumeKind
import java.nio.file.LinkOption
import com.cyberav3s.core.model.FileOperation
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

internal data class EngineResult(val resultPath: String?, val count: Int, val unsafe: List<String> = emptyList(), val damaged: Int = 0, val targets: List<String> = emptyList())

internal data class EngineProgress(val itemIndex: Int, val itemCount: Int, val itemName: String, val bytesDone: Long, val bytesTotal: Long)

internal class FileOperationEngine @Inject constructor(
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
    private val archive: ArchiveEngine,
) {
    suspend fun execute(
        op: FileOperation,
        onConflict: (ConflictInfo) -> ConflictDecision = { ConflictDecision.KeepBoth },
        onProblem: suspend (OperationProblem) -> ProblemChoice = { ProblemChoice.Proceed },
        onProgress: (EngineProgress) -> Unit,
    ): EngineResult = withContext(io) {
        var result = EngineResult(null, 0)
        val job = coroutineContext[Job]
        val sources = op.sources.map { Paths.get(it) }
        val total = sources.sumOf { it.treeSize() }
        var replaceArchive = false
        for (problem in preflight(op, sources, total)) {
            when (onProblem(problem)) {
                ProblemChoice.Cancel -> throw CancellationException("cancelled")
                ProblemChoice.Replace -> replaceArchive = true
                ProblemChoice.Proceed -> if (problem is OperationProblem.ReadOnly || problem is OperationProblem.NoSpace) throw CancellationException("cancelled")
            }
        }
        var remainingConflicts = when (op) {
            is FileOperation.Copy, is FileOperation.Move -> {
                val dest = Paths.get(destinationOf(op)!!)
                sources.count { s -> s.parent != dest && dest.resolve(s.fileName.toString()).existsAny() }
            }
            else -> 0
        }
        fun targetFor(src: Path, dest: Path): Path? {
            val plain = dest.resolve(src.fileName.toString())
            if (!plain.existsAny() || src.parent == dest) return uniqueChild(dest, src.fileName.toString())
            remainingConflicts--
            val info = ConflictInfo(
                name = src.fileName.toString(),
                incomingSize = src.treeSize(), incomingModified = runCatching { Files.getLastModifiedTime(src).toMillis() }.getOrNull(),
                existingSize = plain.treeSize(), existingModified = runCatching { Files.getLastModifiedTime(plain).toMillis() }.getOrNull(),
                remaining = remainingConflicts.coerceAtLeast(0),
            )
            return when (onConflict(info)) {
                ConflictDecision.Skip -> null
                ConflictDecision.KeepBoth -> uniqueChild(dest, src.fileName.toString())
                ConflictDecision.Replace -> { if (plain.toAbsolutePath() == src.toAbsolutePath()) null else { plain.deleteTree(); plain } }
            }
        }
        val tracker = Tracker(sources.size, total, onProgress, job)
        val created = ArrayList<Path>()
        val targets = ArrayList<String>()
        try {
            when (op) {
                is FileOperation.Copy -> {
                    val dest = Paths.get(op.destination)
                    sources.forEachIndexed { i, src ->
                        tracker.startItem(i, src.fileName.toString())
                        guardNotInside(src, dest.resolve(src.fileName.toString()))
                        val target = targetFor(src, dest) ?: run { tracker.add(src.treeSize()); return@forEachIndexed }
                        created.add(target)
                        copyTree(src, target, tracker)
                        created.remove(target)
                        targets += target.toString()
                    }
                    result = EngineResult(op.destination, targets.size, targets = targets)
                }
                is FileOperation.Move -> {
                    val dest = Paths.get(op.destination)
                    sources.forEachIndexed { i, src ->
                        tracker.startItem(i, src.fileName.toString())
                        val size = src.treeSize()
                        if (src.parent == dest) { tracker.add(size); return@forEachIndexed }
                        guardNotInside(src, dest.resolve(src.fileName.toString()))
                        val target = targetFor(src, dest) ?: run { tracker.add(size); return@forEachIndexed }
                        try {
                            if (src.isRestricted() || target.isRestricted()) throw IOException("restricted")
                            Files.move(src, target)
                            tracker.add(size)
                        } catch (_: IOException) {
                            created.add(target)
                            copyTree(src, target, tracker)
                            created.remove(target)
                            src.deleteTree()
                        }
                        targets += target.toString()
                    }
                    result = EngineResult(op.destination, targets.size, targets = targets)
                }
                is FileOperation.Compress -> {
                    val dir = Paths.get(op.destination)
                    val fileName = op.archiveName.removeSuffix("." + op.format.extension) + "." + op.format.extension
                    if (replaceArchive) dir.resolve(fileName).deleteTree()
                    val out = uniqueChild(dir, fileName)
                    created.add(out)
                    tracker.startItem(0, out.fileName.toString())
                    archive.create(op.format, sources.map { it.toFile() }, out.toFile(), op.level, op.password, { tracker.add(it) }, { tracker.checkCancelled() }, op.options)
                    val splitSize = op.splitSizeMb
                    if (splitSize != null) {
                        created.remove(out)
                        created.addAll(archive.split(out.toFile(), splitSize * 1024L * 1024L).map { it.toPath() })
                    }
                    created.clear()
                    result = EngineResult(op.destination, 1)
                }
                is FileOperation.Extract -> {
                    var last = 0L
                    val unsafe = ArrayList<String>(); var damaged = 0
                    val n = archive.extract(
                        file = Paths.get(op.archive).toFile(), password = op.password, selected = op.entries, dest = Paths.get(op.destination).toFile(),
                        onConflict = { name -> onConflict(ConflictInfo(name)) },
                        onProgress = { p ->
                            val now = System.nanoTime()
                            if (now - last > 100_000_000L || p.bytesDone >= p.bytesTotal) {
                                last = now
                                onProgress(EngineProgress((p.itemIndex - 1).coerceAtLeast(0), p.itemCount.coerceAtLeast(1), p.currentName, p.bytesDone, p.bytesTotal))
                            }
                        },
                        checkCancelled = { tracker.checkCancelled() },
                        tolerant = op.tolerant,
                        onUnsafe = { unsafe += it },
                        onDamaged = { damaged++ },
                    )
                    result = EngineResult(op.destination, n, unsafe, damaged)
                }
            }
            if (op !is FileOperation.Extract) tracker.finish()
        } catch (e: Throwable) {
            created.forEach { runCatching { it.deleteTree() } }
            throw e
        }
        result
    }

    private fun destinationOf(op: FileOperation): String? = when (op) {
        is FileOperation.Copy -> op.destination
        is FileOperation.Move -> op.destination
        is FileOperation.Compress -> op.destination
        is FileOperation.Extract -> op.destination
    }

    internal fun preflight(op: FileOperation, sources: List<Path>, total: Long): List<OperationProblem> {
        val destPath = destinationOf(op) ?: return emptyList()
        val dest = Paths.get(destPath)
        val out = ArrayList<OperationProblem>()
        if (dest.isRestricted()) {
            if (!RestrictedStorage.hasAccess(destPath)) return listOf(OperationProblem.ReadOnly(destPath))
            if (op is FileOperation.Copy && sources.isNotEmpty() && sources.all { it.parent == dest }) out += OperationProblem.SameFolder
            return out
        }
        val existing = generateSequence(dest) { it.parent }.firstOrNull { Files.exists(it) }
        if (existing == null || !Files.isWritable(existing)) return listOf(OperationProblem.ReadOnly(destPath))
        if (op is FileOperation.Copy && sources.isNotEmpty() && sources.all { it.parent == dest }) out += OperationProblem.SameFolder
        val sameVolume = op is FileOperation.Move && sources.all { s -> runCatching { Files.getFileStore(s) == Files.getFileStore(existing) }.getOrDefault(false) }
        val needed = when (op) {
            is FileOperation.Move -> if (sameVolume) 0L else total
            is FileOperation.Extract -> 0L
            else -> total
        }
        val free = existing.toFile().usableSpace
        if (needed > 0 && free in 0 until needed + SAFETY_MARGIN) out += OperationProblem.NoSpace(needed, free, volumeOf(existing))
        if (op is FileOperation.Compress) {
            val name = op.archiveName.removeSuffix("." + op.format.extension) + "." + op.format.extension
            if (Files.exists(dest.resolve(name))) out += OperationProblem.ArchiveExists(name, uniqueChild(dest, name).fileName.toString())
        }
        return out
    }

    private fun volumeOf(p: Path): StorageVolumeKind {
        val path = p.toAbsolutePath().toString()
        return when {
            path.startsWith("/storage/emulated") || path.startsWith("/sdcard") || path.startsWith("/data") -> StorageVolumeKind.Phone
            path.contains("usb", ignoreCase = true) -> StorageVolumeKind.Usb
            path.startsWith("/storage/") -> StorageVolumeKind.SdCard
            else -> StorageVolumeKind.Phone
        }
    }

    private fun guardNotInside(src: Path, target: Path) {
        if (Files.isDirectory(src) && target.toAbsolutePath().startsWith(src.toAbsolutePath())) {
            throw IOException("Can't copy or move a folder into itself")
        }
    }

    private fun copyTree(src: Path, target: Path, t: Tracker) {
        if (src.isRestricted() || target.isRestricted()) { copyTreeAny(src, target, t); return }
        if (!Files.isDirectory(src)) { copyFile(src, target, t); return }
        Files.walkFileTree(src, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.createDirectories(target.resolve(src.relativize(dir).toString()))
                return FileVisitResult.CONTINUE
            }
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (attrs.isRegularFile) copyFile(file, target.resolve(src.relativize(file).toString()), t)
                return FileVisitResult.CONTINUE
            }
        })
    }

    private fun copyTreeAny(src: Path, target: Path, t: Tracker) {
        if (src.isDirectoryAny()) {
            if (!target.existsAny()) {
                if (target.isRestricted()) RestrictedStorage.createDirectory(target.parent.toString(), target.fileName.toString())
                else Files.createDirectories(target)
            }
            val children = if (src.isRestricted()) RestrictedStorage.list(src.toString()).map { Paths.get(it.path) }
            else Files.list(src).use { it.toList() }
            children.forEach { copyTreeAny(it, target.resolve(it.fileName.toString()), t) }
        } else {
            val input = if (src.isRestricted()) RestrictedStorage.openInput(src.toString()) else Files.newInputStream(src)
            input.use { inp ->
                val output = if (target.isRestricted()) RestrictedStorage.createFile(target.parent.toString(), target.fileName.toString())
                else Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)
                output.use { out ->
                    val buf = ByteArray(BUFFER)
                    while (true) {
                        t.checkCancelled()
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        t.add(n.toLong())
                    }
                }
            }
        }
    }

    private fun copyFile(src: Path, dst: Path, t: Tracker) {
        Files.newInputStream(src).use { input ->
            Files.newOutputStream(dst, StandardOpenOption.CREATE_NEW).use { out ->
                val buf = ByteArray(BUFFER)
                while (true) {
                    t.checkCancelled()
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    t.add(n.toLong())
                }
            }
        }
        runCatching { Files.setLastModifiedTime(dst, Files.getLastModifiedTime(src)) }
    }

    private class Tracker(
        private val itemCount: Int,
        private val total: Long,
        private val sink: (EngineProgress) -> Unit,
        private val job: Job?,
    ) {
        private var done = 0L
        private var index = 0
        private var name = ""
        private var lastEmit = 0L

        fun checkCancelled() { job?.ensureActiveOrThrow() }

        fun startItem(i: Int, itemName: String) { index = i; name = itemName; checkCancelled(); emit(force = true) }

        fun finish() = emit(force = true)

        fun add(bytes: Long) { done += bytes; emit(force = false) }

        private fun emit(force: Boolean) {
            val now = System.nanoTime()
            if (force || now - lastEmit > 100_000_000L) { lastEmit = now; sink(EngineProgress(index, itemCount, name, done, total)) }
        }
        private fun Job.ensureActiveOrThrow() { if (!isActive) throw CancellationException("cancelled") }
    }

    private companion object {
        const val BUFFER = 256 * 1024
        const val SAFETY_MARGIN = 16L * 1024 * 1024
    }
}
