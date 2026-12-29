package com.cyberav3s.core.data.repository

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.database.dao.SafeItemDao
import com.cyberav3s.core.model.BreakdownCategory
import com.cyberav3s.core.model.CleanCategory
import com.cyberav3s.core.model.CleanKind
import com.cyberav3s.core.model.CleanScan
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.model.FileTypes
import com.cyberav3s.core.model.ScanProgress
import com.cyberav3s.core.model.StorageBreakdown
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.EnumMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

interface StorageAnalysisRepository {
    suspend fun breakdown(): StorageBreakdown

    val lastScan: StateFlow<CleanScan?>

    suspend fun scan(): CleanScan

    val scanProgress: StateFlow<ScanProgress?>

    fun observeSafeItemCount(): Flow<Int>

    fun freeBytes(): Long

    fun forget(paths: Collection<String>)
}

@Singleton
internal class DefaultStorageAnalysisRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val safeItemDao: SafeItemDao,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : StorageAnalysisRepository {

    private val _lastScan = MutableStateFlow<CleanScan?>(null)
    override val lastScan: StateFlow<CleanScan?> = _lastScan.asStateFlow()
    private val _progress = MutableStateFlow<ScanProgress?>(null)
    override val scanProgress: StateFlow<ScanProgress?> = _progress.asStateFlow()

    override fun observeSafeItemCount(): Flow<Int> = safeItemDao.observeCount()

    override fun freeBytes(): Long = runCatching { StatFs(Environment.getExternalStorageDirectory().absolutePath).availableBytes }.getOrDefault(0L)

    override suspend fun breakdown(): StorageBreakdown = withContext(io) {
        val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
        val sums = EnumMap<BreakdownCategory, Long>(BreakdownCategory::class.java)
        BreakdownCategory.entries.forEach { sums[it] = 0L }
        val uri = MediaStore.Files.getContentUri("external")
        val name = MediaStore.Files.FileColumns.DISPLAY_NAME
        val size = MediaStore.Files.FileColumns.SIZE
        context.contentResolver.query(uri, arrayOf(name, size), "format != 12289 AND $size > 0", null, null)?.use { c ->
            while (c.moveToNext()) {
                val cat = when (FileTypes.kindOf(c.getString(0).orEmpty(), false)) {
                    FileKind.Image -> BreakdownCategory.Images
                    FileKind.Video -> BreakdownCategory.Videos
                    FileKind.Audio -> BreakdownCategory.Audio
                    FileKind.Document -> BreakdownCategory.Documents
                    FileKind.Archive -> BreakdownCategory.Archives
                    else -> null
                }
                if (cat != null) sums[cat] = (sums[cat] ?: 0L) + c.getLong(1)
            }
        }
        val used = (stat.totalBytes - stat.availableBytes).coerceAtLeast(0)
        sums[BreakdownCategory.AppsOther] = (used - sums.values.sum()).coerceAtLeast(0)
        StorageBreakdown(stat.totalBytes, stat.availableBytes, sums)
    }

    override suspend fun scan(): CleanScan = withContext(io) {
        val job = coroutineContext[Job]
        val root = Environment.getExternalStorageDirectory().toPath()
        val junk = ArrayList<FileItem>()
        val large = ArrayList<FileItem>()
        val installers = ArrayList<FileItem>()
        val bySize = HashMap<Long, MutableList<FileItem>>()
        val used = runCatching { StatFs(root.toString()).let { it.totalBytes - it.availableBytes } }.getOrDefault(0L).coerceAtLeast(1L)
        var seen = 0; var bytesSeen = 0L; var lastEmit = 0L
        _progress.value = ScanProgress(0, 0f)

        try { Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                job?.ensureActive()
                if (dir == root) return FileVisitResult.CONTINUE
                val name = dir.fileName?.toString().orEmpty()
                return when {
                    dir.parent == root && name == "Android" -> FileVisitResult.SKIP_SUBTREE
                    name == VolumeResolver.TRASH_DIR_NAME -> FileVisitResult.SKIP_SUBTREE
                    name.startsWith(".") && name != ".thumbnails" -> FileVisitResult.SKIP_SUBTREE
                    else -> FileVisitResult.CONTINUE
                }
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                val name = file.fileName.toString()
                val ext = FileTypes.extensionOf(name)
                val size = attrs.size()
                val item = FileItem(file.toString(), name, false, size, attrs.lastModifiedTime().toMillis())
                seen++; bytesSeen += size
                val now = System.nanoTime()
                if (now - lastEmit > 150_000_000L) { lastEmit = now; _progress.value = ScanProgress(seen, (bytesSeen.toFloat() / used).coerceIn(0f, 0.97f)) }
                val inThumbs = file.parent?.fileName?.toString() == ".thumbnails"
                val isJunk = inThumbs || ext in JUNK_EXTENSIONS
                if (isJunk) junk += item
                if (ext in FileTypes.apk) installers += item
                if (size >= LARGE_BYTES) large += item
                if (!isJunk && size >= MIN_DUPLICATE_BYTES) bySize.getOrPut(size) { ArrayList() } += item
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                val rel = root.relativize(dir).toString()
                if (dir != root && dir.parent != root && rel !in KEEP_EMPTY && runCatching { dir.toFile().list()?.isEmpty() == true }.getOrDefault(false)) {
                    junk += FileItem(dir.toString(), dir.fileName.toString(), true, 0, runCatching { Files.getLastModifiedTime(dir).toMillis() }.getOrDefault(0L))
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
        }) } catch (e: Throwable) { _progress.value = null; throw e }

        _progress.value = ScanProgress(seen, 0.98f)
        val duplicates = findDuplicates(bySize) { job?.ensureActive() }
        val scan = CleanScan(
            listOf(
                CleanCategory(CleanKind.Junk, junk.sortedByDescending { it.sizeBytes }),
                CleanCategory(CleanKind.Duplicates, duplicates.sortedByDescending { it.sizeBytes }),
                CleanCategory(CleanKind.Large, large.sortedByDescending { it.sizeBytes }.take(MAX_LARGE)),
                CleanCategory(CleanKind.Installers, installers.sortedByDescending { it.sizeBytes }),
            ),
        )
        _lastScan.value = scan
        _progress.value = null
        scan
    }

    override fun forget(paths: Collection<String>) {
        val gone = paths.toSet()
        _lastScan.value = _lastScan.value?.let { s -> CleanScan(s.categories.map { c -> c.copy(items = c.items.filterNot { it.path in gone }) }) }
    }

    private fun findDuplicates(bySize: Map<Long, List<FileItem>>, check: () -> Unit): List<FileItem> {
        val result = ArrayList<FileItem>()
        for ((size, sameSize) in bySize) {
            if (sameSize.size < 2 || size > MAX_FULL_HASH_BYTES) continue
            check()
            val byQuick = sameSize.groupBy { runCatching { quickHash(java.nio.file.Paths.get(it.path), size) }.getOrNull() }.filterKeys { it != null }
            for (candidates in byQuick.values) {
                if (candidates.size < 2) continue
                val byFull = candidates.groupBy { runCatching { fullHash(java.nio.file.Paths.get(it.path)) }.getOrNull() }.filterKeys { it != null }
                for (group in byFull.values) {
                    if (group.size < 2) continue
                    result += group.sortedBy { it.modifiedMillis }.drop(1)
                }
            }
        }
        return result
    }

    private fun quickHash(path: Path, size: Long): String {
        val md = MessageDigest.getInstance("SHA-1")
        RandomAccessFile(path.toFile(), "r").use { f ->
            val buf = ByteArray(QUICK_BYTES.toInt())
            val head = f.read(buf); if (head > 0) md.update(buf, 0, head)
            if (size > QUICK_BYTES) { f.seek(size - QUICK_BYTES); val tail = f.read(buf); if (tail > 0) md.update(buf, 0, tail) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fullHash(path: Path): String {
        val md = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(path).use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        val KEEP_EMPTY = setOf("DCIM/Camera", "Pictures/Screenshots", "DCIM/Screenshots", "Movies/Screen recordings")
        val JUNK_EXTENSIONS = setOf("tmp", "temp", "log", "bak", "old", "crdownload", "part", "cache")
        const val LARGE_BYTES = 100L * 1024 * 1024
        const val MAX_LARGE = 100
        const val MIN_DUPLICATE_BYTES = 1024L
        const val MAX_FULL_HASH_BYTES = 500L * 1024 * 1024
        const val QUICK_BYTES = 64L * 1024
    }
}
