package com.cyberav3s.core.archive

import com.cyberav3s.core.model.ArchiveFormat
import com.cyberav3s.core.model.ArchiveOptions
import com.cyberav3s.core.model.SevenZipMethod
import com.cyberav3s.core.model.ZipEncryption
import com.cyberav3s.core.model.ZipMethod
import com.cyberav3s.core.model.CompressionLevel
import com.cyberav3s.core.model.ConflictDecision
import com.github.junrar.Archive
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.exception.ZipException
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZMethod
import org.apache.commons.compress.archivers.sevenz.SevenZMethodConfiguration
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.gzip.GzipParameters
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import net.lingala.zip4j.model.enums.CompressionLevel as ZipLevel

class ArchiveEngine(private val native: NativeArchiveBackend? = null) {

    fun list(file: File, password: String? = null): ArchiveListing {
        val fmt = ArchiveFormat.forName(file.name) ?: throw CorruptArchiveException()
        return try {
            when {
                fmt == ArchiveFormat.Zip -> listZip(zipSetMain(file), password)
                fmt == ArchiveFormat.SevenZ -> list7z(file, password)
                fmt == ArchiveFormat.Rar -> rarSetMain(file).let { f -> if (isRar5(f)) rar5().list(f, password) else listRar(f, password) }
                fmt.isTar -> ArchiveListing(fmt, listTar(file, fmt), false, ArchiveDetails(badges = tarBadges(file, fmt)))
                fmt.singleFile -> {
                    val info = singleInfo(file, fmt)
                    ArchiveListing(
                        fmt, listOf(ArchiveEntry(info.innerName, false, info.uncompressedBytes ?: 0, file.length(), info.modifiedMillis ?: file.lastModified())), false,
                        ArchiveDetails(badges = listOf(if (fmt == ArchiveFormat.Xz) "LZMA2" else fmt.label), single = info),
                    )
                }
                fmt.native -> nativeBackend().listNative(file, password, fmt)
                else -> {
                    val iso = IsoReader(file)
                    val img = runCatching { iso.info() }.getOrNull()
                    ArchiveListing(fmt, iso.entries(), false, ArchiveDetails(badges = img?.let { it.fileSystems + listOfNotNull(if (it.bootable) "Bootable" else null) }.orEmpty(), image = img))
                }
            }
        } catch (e: ArchiveException) { throw e } catch (e: Exception) { throw CorruptArchiveException(e) }
    }

    private fun zipSetMain(file: File): File {
        if (!Regex(".*\\.z\\d{2,3}", RegexOption.IGNORE_CASE).matches(file.name)) return file
        val main = File(file.parentFile, file.name.substringBeforeLast('.') + ".zip")
        if (!main.exists()) {
            val base = file.name.substringBeforeLast('.')
            val present = file.parentFile?.listFiles()?.map { it.name }?.filter { Regex(Regex.escape(base) + "\\.z\\d{2,3}", RegexOption.IGNORE_CASE).matches(it) }?.sorted().orEmpty()
            throw MissingPartsException(present.map { ArchivePart(it, true) } + ArchivePart(main.name, false))
        }
        return main
    }

    private fun rarSetMain(file: File): File {
        if (!Regex(".*\\.r\\d{2}", RegexOption.IGNORE_CASE).matches(file.name)) return file
        val main = File(file.parentFile, file.name.substringBeforeLast('.') + ".rar")
        if (!main.exists()) throw MissingPartsException(listOf(ArchivePart(main.name, false), ArchivePart(file.name, true)))
        return main
    }

    private fun tarBadges(file: File, fmt: ArchiveFormat): List<String> {
        val layer = if (fmt == ArchiveFormat.Tar) null else fmt.label
        val flavour = runCatching {
            tarStream(file, fmt).use { s ->
                val h = ByteArray(512); var n = 0
                while (n < 512) { val r = s.read(h, n, 512 - n); if (r < 0) break; n += r }
                val magic = String(h, 257, 8, Charsets.ISO_8859_1)
                when { magic.startsWith("ustar\u0000") -> "POSIX"; magic.startsWith("ustar ") -> "GNU"; else -> "V7" }
            }
        }.getOrNull()
        return listOfNotNull(layer, "TAR", flavour, if (layer == null) "Not compressed" else null)
    }

    private fun singleInfo(file: File, fmt: ArchiveFormat): SingleFileInfo {
        val fallbackName = file.name.substringBeforeLast('.')
        return when (fmt) {
            ArchiveFormat.Gz -> java.io.RandomAccessFile(file, "r").use { raf ->
                val h = ByteArray(10); raf.readFully(h)
                if (h[0] != 0x1f.toByte() || h[1] != 0x8b.toByte()) throw CorruptArchiveException()
                val flags = h[3].toInt()
                val mtime = ((h[4].toLong() and 0xFF) or ((h[5].toLong() and 0xFF) shl 8) or ((h[6].toLong() and 0xFF) shl 16) or ((h[7].toLong() and 0xFF) shl 24)) * 1000
                if (flags and 4 != 0) { val xlen = raf.read() or (raf.read() shl 8); raf.skipBytes(xlen) }
                var name: String? = null
                if (flags and 8 != 0) {
                    val b = java.io.ByteArrayOutputStream()
                    while (true) { val c = raf.read(); if (c <= 0) break; b.write(c); if (b.size() > 1024) break }
                    name = b.toString("ISO-8859-1").substringAfterLast('/').ifBlank { null }
                }
                raf.seek(file.length() - 4)
                val isize = (raf.read().toLong()) or (raf.read().toLong() shl 8) or (raf.read().toLong() shl 16) or (raf.read().toLong() shl 24)
                SingleFileInfo(name ?: fallbackName, isize.takeIf { file.length() < 0xFFFFFFFFL }, mtime.takeIf { it > 0 })
            }
            ArchiveFormat.Bz2 -> {
                val h = file.inputStream().use { i -> ByteArray(4).also { i.read(it) } }
                if (String(h, 0, 3, Charsets.ISO_8859_1) != "BZh") throw CorruptArchiveException()
                SingleFileInfo(fallbackName, null, null, blockSizeKb = (h[3] - '0'.code.toByte()).coerceIn(1, 9) * 100)
            }
            ArchiveFormat.Xz -> {
                val size = runCatching { org.tukaani.xz.SeekableXZInputStream(org.tukaani.xz.SeekableFileInputStream(file)).use { it.length() } }.getOrNull()
                SingleFileInfo(fallbackName, size, null)
            }
            else -> SingleFileInfo(fallbackName, null, null)
        }
    }

    fun verifySingle(file: File, checkCancelled: () -> Unit = {}): Long {
        val fmt = ArchiveFormat.forName(file.name)?.takeIf { it.singleFile } ?: throw CorruptArchiveException()
        return try {
            tarStream(file, fmt).use { s ->
                val buf = ByteArray(256 * 1024); var total = 0L
                while (true) { checkCancelled(); val n = s.read(buf); if (n < 0) break; total += n }
                total
            }
        } catch (e: java.io.IOException) { throw CorruptArchiveException(e) }
    }

    fun previewSingle(file: File, lines: Int = 200): List<String> {
        val fmt = ArchiveFormat.forName(file.name)?.takeIf { it.singleFile } ?: throw CorruptArchiveException()
        val out = ArrayList<String>()
        tarStream(file, fmt).use { s ->
            val limited = object : java.io.FilterInputStream(s) {
                var left = 2L * 1024 * 1024
                override fun read(b: ByteArray, off: Int, len: Int): Int { if (left <= 0) return -1; val n = super.read(b, off, minOf(len.toLong(), left).toInt()); if (n > 0) left -= n; return n }
            }
            limited.bufferedReader(Charsets.UTF_8).useLines { seq -> seq.take(lines).forEach { out += it } }
        }
        return out
    }

    fun xzMemory(preset: Int, extreme: Boolean): Pair<Long, Long> {
        val o = xzOptions(preset, extreme)
        return o.encoderMemoryUsage.toLong() * 1024 to o.decoderMemoryUsage.toLong() * 1024
    }

    private fun xzOptions(preset: Int, extreme: Boolean) = org.tukaani.xz.LZMA2Options(preset.coerceIn(0, 9)).apply {
        if (extreme) { niceLen = org.tukaani.xz.LZMA2Options.NICE_LEN_MAX; depthLimit = 512; mode = org.tukaani.xz.LZMA2Options.MODE_NORMAL }
    }

    private fun clean(p: String) = p.replace('\\', '/').trim('/')

    private fun rar5(): NativeArchiveBackend = native ?: throw UnsupportedArchiveException()

    private fun nativeBackend(): NativeArchiveBackend = native ?: throw UnsupportedArchiveException()

    private fun listZip(file: File, pw: String?): ArchiveListing {
        val z = ZipFile(file, pw?.toCharArray())
        if (!z.isValidZipFile) throw CorruptArchiveException()
        val headers = z.fileHeaders; val enc = z.isEncrypted
        if (enc) {
            if (pw == null) throw PasswordRequiredException()
            val probe = headers.firstOrNull { !it.isDirectory && it.isEncrypted && it.uncompressedSize > 0 }
            if (probe != null) try { z.getInputStream(probe).use { it.read(ByteArray(64)) } } catch (e: ZipException) {
                if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPasswordException() else throw e
            }
        }
        val badges = buildList {
            headers.firstOrNull { !it.isDirectory }?.let { h ->
                add(when (h.compressionMethod) { net.lingala.zip4j.model.enums.CompressionMethod.STORE -> "Store"; else -> "Deflate" })
            }
            headers.firstOrNull { it.isEncrypted }?.let { h ->
                add(when {
                    h.encryptionMethod == EncryptionMethod.ZIP_STANDARD -> "ZipCrypto"
                    h.aesExtraDataRecord?.aesKeyStrength == AesKeyStrength.KEY_STRENGTH_128 -> "AES‑128"
                    else -> "AES‑256"
                })
            }
            if (headers.any { it.zip64ExtendedInfo != null } || headers.size >= 0xFFFF) add("Zip64")
        }
        val parts = if (runCatching { z.isSplitArchive }.getOrDefault(false)) {
            runCatching { z.splitZipFiles }.getOrNull()?.map { ArchivePart(it.name, it.exists()) }.orEmpty()
        } else emptyList()
        return ArchiveListing(
            ArchiveFormat.Zip, headers.map { ArchiveEntry(clean(it.fileName), it.isDirectory, it.uncompressedSize, it.compressedSize, it.lastModifiedTimeEpoch) }, enc,
            ArchiveDetails(badges = badges + listOfNotNull(if (parts.size > 1) "Split · ${parts.size} parts" else null), parts = parts),
        )
    }

    @Suppress("DEPRECATION")
    private fun open7z(file: File, pw: String?) = try { SevenZFile(file, pw?.toCharArray()) } catch (e: org.apache.commons.compress.PasswordRequiredException) { throw PasswordRequiredException() }

    private fun list7z(file: File, pw: String?): ArchiveListing {
        open7z(file, pw).use { sz ->
            val entries = sz.entries.toList()
            val probe = entries.firstOrNull { !it.isDirectory && it.size > 0 }
            var encrypted = false
            if (probe != null) try { sz.getInputStream(probe).use { it.read(ByteArray(64)) } } catch (e: org.apache.commons.compress.PasswordRequiredException) {
                throw PasswordRequiredException()
            } catch (e: java.io.IOException) { if (pw != null) throw WrongPasswordException() else throw CorruptArchiveException(e) }
            if (pw != null) encrypted = true
            val methods = entries.firstOrNull { !it.isDirectory && it.hasStream() }?.contentMethods?.mapNotNull { c ->
                when (c.method) {
                    SevenZMethod.LZMA2 -> "LZMA2"; SevenZMethod.LZMA -> "LZMA"; SevenZMethod.BZIP2 -> "BZip2"; SevenZMethod.DEFLATE -> "Deflate"
                    SevenZMethod.COPY -> "Store"; else -> null
                }
            }.orEmpty()
            return ArchiveListing(
                ArchiveFormat.SevenZ,
                entries.map { ArchiveEntry(clean(it.name), it.isDirectory, it.size, it.size, if (it.hasLastModifiedDate) it.lastModifiedDate.time else 0L) },
                encrypted,
                ArchiveDetails(badges = methods.distinct() + listOfNotNull(if (encrypted) "AES‑256" else null)),
            )
        }
    }

    private fun listRar(file: File, pw: String?): ArchiveListing {
        val a = try { Archive(file, pw) } catch (e: com.github.junrar.exception.RarException) {
            if (e.message.orEmpty().contains("password", true)) throw (if (pw == null) PasswordRequiredException() else WrongPasswordException()) else throw CorruptArchiveException(e)
        }
        a.use {
            val headers = a.fileHeaders
            val enc = headers.any { it.isEncrypted }
            if (enc) {
                if (pw == null) throw PasswordRequiredException()
                val probe = headers.firstOrNull { !it.isDirectory && it.isEncrypted }
                if (probe != null) try { a.getInputStream(probe).use { it.read(ByteArray(64)) } } catch (e: Exception) { throw WrongPasswordException() }
            }
            val mh = a.mainHeader
            val solid = runCatching { mh.isSolid }.getOrDefault(false)
            val multi = runCatching { mh.isMultiVolume }.getOrDefault(false)
            val recovery = runCatching { mh.javaClass.getMethod("isProtected").invoke(mh) as Boolean }.getOrDefault(false)
            val next = if (multi || headers.any { it.isSplitAfter }) nextRarVolume(file) else null
            val nextMissing = next != null && !next.exists() && headers.any { it.isSplitAfter }
            val parts = if (next != null) listOf(ArchivePart(file.name, true), ArchivePart(next.name, next.exists())) else emptyList()
            return ArchiveListing(
                ArchiveFormat.Rar,
                headers.map { ArchiveEntry(clean(it.fileName), it.isDirectory, it.fullUnpackSize, it.fullPackSize, it.mTime?.time ?: 0L, incomplete = nextMissing && it.isSplitAfter) },
                enc,
                ArchiveDetails(
                    badges = listOfNotNull("RAR4", if (solid) "Solid" else null, if (multi) "Multi-volume" else null),
                    extractOnly = true, recoveryRecord = recovery, parts = if (nextMissing) parts else emptyList(),
                ),
            )
        }
    }

    private fun nextRarVolume(file: File): File? {
        val n = file.name
        Regex("(.*\\.part)(\\d+)(\\.rar)", RegexOption.IGNORE_CASE).matchEntire(n)?.let { m ->
            val num = m.groupValues[2]
            return File(file.parentFile, m.groupValues[1] + (num.toInt() + 1).toString().padStart(num.length, '0') + m.groupValues[3])
        }
        if (n.endsWith(".rar", true)) return File(file.parentFile, n.dropLast(4) + ".r00")
        Regex("(.*\\.r)(\\d{2})", RegexOption.IGNORE_CASE).matchEntire(n)?.let { m -> return File(file.parentFile, m.groupValues[1] + "%02d".format(m.groupValues[2].toInt() + 1)) }
        return null
    }

    private fun tarStream(file: File, fmt: ArchiveFormat): InputStream {
        val raw = BufferedInputStream(FileInputStream(file))
        return when (fmt) {
            ArchiveFormat.TarGz, ArchiveFormat.Gz -> GzipCompressorInputStream(raw)
            ArchiveFormat.TarBz2, ArchiveFormat.Bz2 -> BZip2CompressorInputStream(raw)
            ArchiveFormat.TarXz, ArchiveFormat.Xz -> XZCompressorInputStream(raw)
            ArchiveFormat.TarZst, ArchiveFormat.Zst -> org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream(raw)
            ArchiveFormat.TarLz4, ArchiveFormat.Lz4 -> org.apache.commons.compress.compressors.lz4.FramedLZ4CompressorInputStream(raw, true)
            ArchiveFormat.TarLzma, ArchiveFormat.Lzma -> org.apache.commons.compress.compressors.lzma.LZMACompressorInputStream(raw)
            ArchiveFormat.TarLz, ArchiveFormat.Lz -> lzipStream(raw)
            ArchiveFormat.TarZ, ArchiveFormat.CompressZ -> org.apache.commons.compress.compressors.z.ZCompressorInputStream(raw)
            else -> raw
        }
    }

    private fun lzipStream(raw: InputStream): InputStream {
        val h = ByteArray(6)
        var n = 0
        while (n < 6) { val r = raw.read(h, n, 6 - n); if (r < 0) break; n += r }
        if (n < 6 || String(h, 0, 4, Charsets.ISO_8859_1) != "LZIP") throw CorruptArchiveException()
        val b = h[5].toInt() and 0xFF
        val base = 1 shl (b and 0x1F)
        val dict = base - (base / 16) * ((b shr 5) and 7)
        return org.tukaani.xz.LZMAInputStream(raw, -1L, 3, 0, 2, dict, null)
    }

    private fun listTar(file: File, fmt: ArchiveFormat): List<ArchiveEntry> {
        val out = ArrayList<ArchiveEntry>()
        TarArchiveInputStream(tarStream(file, fmt)).use { t ->
            while (true) {
                val e = t.nextEntry as TarArchiveEntry? ?: break
                val owner = listOf(e.userName, e.groupName).filter { !it.isNullOrBlank() }.joinToString(":").ifEmpty { null }
                out += ArchiveEntry(clean(e.name), e.isDirectory, e.size, e.size, e.modTime?.time ?: 0L, unixMode = e.mode.takeIf { it != 0 }, owner = owner)
            }
        }
        return out
    }

    fun extract(
        file: File,
        password: String?,
        selected: Set<String>?,
        dest: File,
        onConflict: (relativePath: String) -> ConflictDecision,
        onProgress: (ExtractProgress) -> Unit,
        checkCancelled: () -> Unit,
        tolerant: Boolean = false,
        onUnsafe: (String) -> Unit = {},
        onDamaged: (String) -> Unit = {},
    ): Int {
        val file = when (ArchiveFormat.forName(file.name)) { ArchiveFormat.Zip -> zipSetMain(file); ArchiveFormat.Rar -> rarSetMain(file); else -> file }
        val listing = list(file, password)
        val incomplete = listing.entries.filter { it.incomplete }.map { it.path }.toSet()
        val baseWanted: (String) -> Boolean = { p -> selected == null || selected.any { s -> val c = clean(s); p == c || p.startsWith("$c/") } }
        val wanted: (String) -> Boolean = { p -> baseWanted(p) && !(tolerant && p in incomplete) }
        if (tolerant) incomplete.filter(baseWanted).forEach(onDamaged)
        val chosen = listing.entries.filter { !it.isDirectory && wanted(it.path) }
        val total = chosen.sumOf { it.size }
        val root = dest.apply { mkdirs() }.canonicalFile
        var done = 0L; var index = 0; var written = 0
        listing.entries.filter { it.isDirectory && wanted(it.path) }.forEach { d -> File(root, d.path).canonicalFile.takeIf { it.path.startsWith(root.path) }?.mkdirs() }

        fun report(name: String) = onProgress(ExtractProgress(done, total, minOf(index + 1, chosen.size), chosen.size, name))
        val buf = ByteArray(256 * 1024)

        fun sink(entry: ArchiveEntry, input: InputStream) {
            checkCancelled(); report(entry.name)
            val target = File(root, entry.path).canonicalFile
            if (!target.path.startsWith(root.path + File.separator)) { onUnsafe(entry.path); done += entry.size; index++; return }
            var out = target
            if (target.exists()) when (onConflict(entry.path)) {
                ConflictDecision.Skip -> { done += entry.size; index++; return }
                ConflictDecision.Replace -> target.deleteRecursively()
                ConflictDecision.KeepBoth -> out = unique(target)
            }
            out.parentFile?.mkdirs()
            try {
                FileOutputStream(out).use { o ->
                    while (true) { checkCancelled(); val n = input.read(buf); if (n < 0) break; o.write(buf, 0, n); done += n; report(entry.name) }
                }
            } catch (e: java.io.IOException) {
                if (!tolerant) throw e
                out.delete(); onDamaged(entry.path); index++; return
            }
            entry.unixMode?.let { applyMode(out, it) }
            if (entry.modifiedMillis > 0) runCatching { out.setLastModified(entry.modifiedMillis) }
            written++; index++
        }

        try {
            when (listing.format) {
                ArchiveFormat.Zip -> {
                    val z = ZipFile(file, password?.toCharArray())
                    z.fileHeaders.filter { !it.isDirectory && wanted(clean(it.fileName)) }.forEach { h ->
                        try {
                            z.getInputStream(h).use { sink(ArchiveEntry(clean(h.fileName), false, h.uncompressedSize, h.compressedSize, h.lastModifiedTimeEpoch), it) }
                        } catch (e: ZipException) {
                            if (!tolerant || e.type == ZipException.Type.WRONG_PASSWORD) throw e
                            onDamaged(clean(h.fileName))
                        }
                    }
                }
                ArchiveFormat.SevenZ -> open7z(file, password).use { sz ->
                    val ins = object : InputStream() {
                        override fun read() = sz.read()
                        override fun read(b: ByteArray, off: Int, len: Int) = sz.read(b, off, len)
                    }
                    while (true) {
                        val e = sz.nextEntry ?: break
                        val p = clean(e.name)
                        if (!e.isDirectory && wanted(p)) sink(ArchiveEntry(p, false, e.size, 0, if (e.hasLastModifiedDate) e.lastModifiedDate.time else 0L), ins)
                    }
                }
                ArchiveFormat.Rar -> if (isRar5(file)) rar5().extract(file, password, wanted, ::sink) else Archive(file, password).use { a ->
                    a.fileHeaders.filter { !it.isDirectory && wanted(clean(it.fileName)) }.forEach { h ->
                        try {
                            a.getInputStream(h).use { sink(ArchiveEntry(clean(h.fileName), false, h.fullUnpackSize, h.fullPackSize, h.mTime?.time ?: 0L), it) }
                        } catch (e: Exception) {
                            if (!tolerant || e is java.util.concurrent.CancellationException) throw e
                            onDamaged(clean(h.fileName))
                        }
                    }
                }
                ArchiveFormat.Tar, ArchiveFormat.TarGz, ArchiveFormat.TarBz2, ArchiveFormat.TarXz,
                ArchiveFormat.TarZst, ArchiveFormat.TarLz4, ArchiveFormat.TarLzma, ArchiveFormat.TarLz, ArchiveFormat.TarZ -> TarArchiveInputStream(tarStream(file, listing.format)).use { t ->
                    while (true) {
                        val e = t.nextEntry as TarArchiveEntry? ?: break
                        val p = clean(e.name)
                        if (!e.isDirectory && wanted(p)) sink(ArchiveEntry(p, false, e.size, e.size, e.modTime?.time ?: 0L, unixMode = e.mode.takeIf { it != 0 }), t)
                    }
                }
                ArchiveFormat.Gz, ArchiveFormat.Bz2, ArchiveFormat.Xz, ArchiveFormat.Zst, ArchiveFormat.Lz4, ArchiveFormat.Lzma, ArchiveFormat.Lz, ArchiveFormat.CompressZ ->
                    tarStream(file, listing.format).use { sink(listing.entries.single(), it) }
                ArchiveFormat.Iso -> { val iso = IsoReader(file); iso.entries(); chosen.forEach { e -> iso.open(e.path).use { sink(e, it) } } }
                ArchiveFormat.Img, ArchiveFormat.Dmg, ArchiveFormat.Udf, ArchiveFormat.Wim, ArchiveFormat.Cab, ArchiveFormat.Arj,
                ArchiveFormat.Lzh, ArchiveFormat.Cpio, ArchiveFormat.Rpm, ArchiveFormat.Deb, ArchiveFormat.Xar, ArchiveFormat.Vhd ->
                    nativeBackend().extractNative(file, password, listing.format, wanted, ::sink)
            }
        } catch (e: ZipException) {
            if (e.type == ZipException.Type.WRONG_PASSWORD) throw WrongPasswordException() else throw CorruptArchiveException(e)
        }
        done = total; index = chosen.size; report("")
        return written
    }

    private fun applyMode(f: File, mode: Int) {
        runCatching {
            f.setReadable(mode and 0b100_100_100 != 0, mode and 0b000_100_100 == 0)
            f.setWritable(mode and 0b010_000_000 != 0, true)
            f.setExecutable(mode and 0b001_001_001 != 0, mode and 0b000_001_001 == 0)
        }
    }

    private fun unique(f: File): File {
        val dot = f.name.lastIndexOf('.')
        val (base, ext) = if (dot > 0) f.name.substring(0, dot) to f.name.substring(dot) else f.name to ""
        var n = 1; var c = File(f.parentFile, "$base ($n)$ext")
        while (c.exists()) { n++; c = File(f.parentFile, "$base ($n)$ext") }
        return c
    }

    private class Item(val file: File, val name: String, val link: String? = null)

    private fun collect(sources: List<File>, followLinks: Boolean = true): List<Item> = sources.flatMap { s ->
        val base = s.absoluteFile.parentFile.toPath()
        val out = ArrayList<Item>()
        fun rel(p: java.nio.file.Path) = base.relativize(p.toAbsolutePath()).joinToString("/") { it.toString() }
        fun visit(p: java.nio.file.Path, depth: Int) {
            if (depth > 64) return
            if (!followLinks && java.nio.file.Files.isSymbolicLink(p)) {
                out += Item(p.toFile(), rel(p), runCatching { java.nio.file.Files.readSymbolicLink(p).toString() }.getOrDefault("")); return
            }
            out += Item(p.toFile(), rel(p))
            if (java.nio.file.Files.isDirectory(p)) runCatching { java.nio.file.Files.list(p).use { st -> st.sorted().toList() } }.getOrDefault(emptyList()).forEach { visit(it, depth + 1) }
        }
        visit(s.absoluteFile.toPath(), 0)
        out
    }

    fun create(
        format: ArchiveFormat,
        sources: List<File>,
        output: File,
        level: CompressionLevel,
        password: String?,
        onBytes: (Long) -> Unit,
        checkCancelled: () -> Unit,
        options: ArchiveOptions = ArchiveOptions(),
    ): File {
        require(format.canCreate) { "${format.label} archives can't be created" }
        if (format.singleFile) return createSingle(format, sources, output, level, options, onBytes, checkCancelled)
        val tar = format.isTar
        val items = collect(sources, followLinks = !tar || options.followSymlinks)
        if (items.none { it.file.isFile }) throw ArchiveException("Nothing to compress")
        val buf = ByteArray(256 * 1024)
        fun copy(from: File, to: java.io.OutputStream) {
            FileInputStream(from).use { i -> while (true) { checkCancelled(); val n = i.read(buf); if (n < 0) break; to.write(buf, 0, n); onBytes(n.toLong()) } }
        }
        when (format) {
            ArchiveFormat.Zip -> {
                val z = ZipFile(output, password?.toCharArray())
                items.filter { it.file.isFile }.forEach { item ->
                    checkCancelled()
                    val p = ZipParameters().apply {
                        fileNameInZip = item.name
                        if (options.zipMethod == ZipMethod.Store) compressionMethod = net.lingala.zip4j.model.enums.CompressionMethod.STORE
                        else compressionLevel = when (level) { CompressionLevel.Fast -> ZipLevel.FASTEST; CompressionLevel.Normal -> ZipLevel.NORMAL; CompressionLevel.Maximum -> ZipLevel.MAXIMUM }
                        if (password != null) {
                            isEncryptFiles = true
                            if (options.zipEncryption == ZipEncryption.ZipCrypto) encryptionMethod = EncryptionMethod.ZIP_STANDARD
                            else { encryptionMethod = EncryptionMethod.AES; aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256 }
                        }
                    }
                    z.addFile(item.file, p); onBytes(item.file.length())
                }
            }
            ArchiveFormat.SevenZ -> if (password != null || options.solid || options.encryptNames) {
                val writer = native as? NativeArchiveWriter ?: throw UnsupportedArchiveException()
                writer.create7z(
                    sources = items.map { NativeItem(it.file, it.name) }, output = output,
                    level = when (level) { CompressionLevel.Fast -> 1; CompressionLevel.Normal -> 5; CompressionLevel.Maximum -> 9 },
                    solid = options.solid, password = password, encryptNames = options.encryptNames && password != null,
                    onBytes = onBytes, checkCancelled = checkCancelled,
                )
            } else {
                SevenZOutputFile(output).use { out ->
                    val method = when (options.sevenZMethod) {
                        SevenZipMethod.Lzma2 -> SevenZMethod.LZMA2; SevenZipMethod.Lzma -> SevenZMethod.LZMA
                        SevenZipMethod.Bzip2 -> SevenZMethod.BZIP2; SevenZipMethod.Deflate -> SevenZMethod.DEFLATE
                    }
                    val lvl = when (level) { CompressionLevel.Fast -> 1; CompressionLevel.Normal -> 5; CompressionLevel.Maximum -> 9 }
                    out.setContentMethods(listOf(if (method == SevenZMethod.LZMA2 || method == SevenZMethod.LZMA) SevenZMethodConfiguration(method, lvl) else SevenZMethodConfiguration(method)))
                    items.forEach { item ->
                        checkCancelled()
                        out.putArchiveEntry(out.createArchiveEntry(item.file, item.name))
                        if (item.file.isFile) copy(item.file, object : java.io.OutputStream() {
                            override fun write(b: Int) = out.write(b)
                            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
                        })
                        out.closeArchiveEntry()
                    }
                }
            }
            else -> {
                require(password == null) { "${format.label} encryption isn't supported" }
                val raw = java.io.BufferedOutputStream(FileOutputStream(output))
                val comp: java.io.OutputStream = when (format) {
                    ArchiveFormat.TarGz -> GzipCompressorOutputStream(raw, GzipParameters().apply { compressionLevel = when (level) { CompressionLevel.Fast -> 1; CompressionLevel.Normal -> 6; CompressionLevel.Maximum -> 9 } })
                    ArchiveFormat.TarBz2 -> BZip2CompressorOutputStream(raw, when (level) { CompressionLevel.Fast -> 3; CompressionLevel.Normal -> 6; CompressionLevel.Maximum -> 9 })
                    ArchiveFormat.TarXz -> org.tukaani.xz.XZOutputStream(raw, xzOptions(options.numericLevel ?: when (level) { CompressionLevel.Fast -> 1; CompressionLevel.Normal -> 6; CompressionLevel.Maximum -> 9 }, options.xzExtreme))
                    else -> raw
                }
                TarArchiveOutputStream(comp).use { t ->
                    t.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX); t.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                    items.forEach { item ->
                        checkCancelled()
                        val entry = if (item.link != null) {
                            TarArchiveEntry(item.name, TarArchiveEntry.LF_SYMLINK).apply { linkName = item.link }
                        } else TarArchiveEntry(item.file, item.name)
                        if (options.preservePermissions) tarAttributes(item.file, entry)
                        else if (item.link == null) { entry.mode = if (item.file.isDirectory) TarArchiveEntry.DEFAULT_DIR_MODE else TarArchiveEntry.DEFAULT_FILE_MODE; entry.userName = ""; entry.groupName = "" }
                        t.putArchiveEntry(entry)
                        if (item.link == null && item.file.isFile) copy(item.file, t)
                        t.closeArchiveEntry()
                    }
                    t.finish()
                }
            }
        }
        return output
    }

    private fun tarAttributes(f: File, e: TarArchiveEntry) {
        runCatching {
            val attrs = java.nio.file.Files.readAttributes(f.toPath(), java.nio.file.attribute.PosixFileAttributes::class.java, java.nio.file.LinkOption.NOFOLLOW_LINKS)
            var mode = 0
            for (p in attrs.permissions()) mode = mode or when (p!!) {
                java.nio.file.attribute.PosixFilePermission.OWNER_READ -> 0b100_000_000
                java.nio.file.attribute.PosixFilePermission.OWNER_WRITE -> 0b010_000_000
                java.nio.file.attribute.PosixFilePermission.OWNER_EXECUTE -> 0b001_000_000
                java.nio.file.attribute.PosixFilePermission.GROUP_READ -> 0b000_100_000
                java.nio.file.attribute.PosixFilePermission.GROUP_WRITE -> 0b000_010_000
                java.nio.file.attribute.PosixFilePermission.GROUP_EXECUTE -> 0b000_001_000
                java.nio.file.attribute.PosixFilePermission.OTHERS_READ -> 0b000_000_100
                java.nio.file.attribute.PosixFilePermission.OTHERS_WRITE -> 0b000_000_010
                java.nio.file.attribute.PosixFilePermission.OTHERS_EXECUTE -> 0b000_000_001
            }
            e.mode = (e.mode and 0b111_111_111.inv()) or mode
            attrs.owner()?.name?.let { e.userName = it }
            attrs.group()?.name?.let { e.groupName = it }
        }
    }

    private fun createSingle(format: ArchiveFormat, sources: List<File>, output: File, level: CompressionLevel, options: ArchiveOptions, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): File {
        val src = sources.singleOrNull()?.takeIf { it.isFile } ?: throw ArchiveException("${format.label} compresses exactly one file")
        val n = options.numericLevel
        val raw = java.io.BufferedOutputStream(FileOutputStream(output))
        val out: java.io.OutputStream = when (format) {
            ArchiveFormat.Gz -> GzipCompressorOutputStream(raw, GzipParameters().apply {
                compressionLevel = n ?: when (level) { CompressionLevel.Fast -> 1; CompressionLevel.Normal -> 6; CompressionLevel.Maximum -> 9 }
                fileName = src.name; modificationTime = src.lastModified()
            })
            ArchiveFormat.Bz2 -> BZip2CompressorOutputStream(raw, (n ?: when (level) { CompressionLevel.Fast -> 3; CompressionLevel.Normal -> 6; CompressionLevel.Maximum -> 9 }).coerceIn(1, 9))
            else -> org.tukaani.xz.XZOutputStream(raw, xzOptions(n ?: when (level) { CompressionLevel.Fast -> 1; CompressionLevel.Normal -> 6; CompressionLevel.Maximum -> 9 }, options.xzExtreme))
        }
        out.use { o ->
            val buf = ByteArray(256 * 1024)
            FileInputStream(src).use { i -> while (true) { checkCancelled(); val r = i.read(buf); if (r < 0) break; o.write(buf, 0, r); onBytes(r.toLong()) } }
        }
        runCatching { output.setLastModified(src.lastModified()) }
        if (!options.keepOriginal) src.delete()
        return output
    }

    fun split(file: File, partBytes: Long): List<File> {
        require(partBytes > 0)
        val parts = ArrayList<File>()
        FileInputStream(file).use { i ->
            val buf = ByteArray(256 * 1024); var left = 0L; var out: FileOutputStream? = null
            while (true) {
                val n = i.read(buf); if (n < 0) break
                var off = 0
                while (off < n) {
                    if (out == null || left == 0L) { out?.close(); val p = File(file.parentFile, "%s.%03d".format(file.name, parts.size + 1)); parts += p; out = FileOutputStream(p); left = partBytes }
                    val chunk = minOf(left, (n - off).toLong()).toInt(); out.write(buf, off, chunk); off += chunk; left -= chunk
                }
            }
            out?.close()
        }
        file.delete()
        return parts
    }
}
