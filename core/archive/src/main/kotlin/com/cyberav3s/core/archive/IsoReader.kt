package com.cyberav3s.core.archive

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile

internal class IsoReader(private val file: File) {
    private data class Extent(val lba: Long, val size: Long)
    private val extents = HashMap<String, Extent>()

    fun entries(): List<ArchiveEntry> {
        val out = ArrayList<ArchiveEntry>()
        RandomAccessFile(file, "r").use { raf ->
            var root: ByteArray? = null; var joliet = false; var sector = 16L
            while (true) {
                val b = read(raf, sector * 2048, 2048)
                if (b.size < 2048 || String(b, 1, 5, Charsets.ISO_8859_1) != "CD001") throw CorruptArchiveException()
                val type = b[0].toInt() and 0xFF
                if (type == 255) break
                if (type == 1 && root == null) root = b.copyOfRange(156, 190)
                if (type == 2) { val esc = String(b, 88, 3, Charsets.ISO_8859_1); if (esc == "%/@" || esc == "%/C" || esc == "%/E") { root = b.copyOfRange(156, 190); joliet = true } }
                sector++
                if (sector > 64) break
            }
            val r = root ?: throw CorruptArchiveException()
            walk(raf, le32(r, 2), le32(r, 10), "", joliet, out, 0)
        }
        return out
    }

    private fun walk(raf: RandomAccessFile, lba: Long, size: Long, dir: String, joliet: Boolean, out: MutableList<ArchiveEntry>, depth: Int) {
        if (depth > 32 || size <= 0 || size > 64L * 1024 * 1024) return
        val data = read(raf, lba * 2048, size.toInt()); var p = 0
        while (p < data.size) {
            val len = data[p].toInt() and 0xFF
            if (len == 0) { p = ((p / 2048) + 1) * 2048; continue }
            if (p + len > data.size) break
            val nameLen = data[p + 32].toInt() and 0xFF
            val raw = data.copyOfRange(p + 33, p + 33 + nameLen)
            val isDir = (data[p + 25].toInt() and 2) != 0
            val self = nameLen == 1 && (raw[0].toInt() == 0 || raw[0].toInt() == 1)
            if (!self) {
                var name = if (joliet) String(raw, Charsets.UTF_16BE) else String(raw, Charsets.ISO_8859_1)
                name = name.substringBefore(';').trimEnd('.')
                val path = if (dir.isEmpty()) name else "$dir/$name"
                val eLba = le32(data, p + 2); val eSize = le32(data, p + 10)
                val mtime = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
                    set((data[p + 18].toInt() and 0xFF) + 1900, (data[p + 19].toInt() and 0xFF) - 1, data[p + 20].toInt() and 0xFF, data[p + 21].toInt() and 0xFF, data[p + 22].toInt() and 0xFF, data[p + 23].toInt() and 0xFF)
                }.timeInMillis
                out += ArchiveEntry(path, isDir, if (isDir) 0 else eSize, eSize, mtime)
                if (isDir) walk(raf, eLba, eSize, path, joliet, out, depth + 1) else extents[path] = Extent(eLba, eSize)
            }
            p += len
        }
    }

    fun info(): DiskImageInfo {
        RandomAccessFile(file, "r").use { raf ->
            var label: String? = null; var publisher: String? = null; var created: Long? = null; var blocks = 0L
            var boot = false; var udf = false
            var sector = 16L
            while (sector < 16 + 64) {
                val b = read(raf, sector * 2048, 2048)
                if (b.size < 2048) break
                val id = String(b, 1, 5, Charsets.ISO_8859_1)
                when {
                    id == "CD001" -> when (b[0].toInt() and 0xFF) {
                        0 -> if (String(b, 7, 23, Charsets.ISO_8859_1).startsWith("EL TORITO")) boot = true
                        1 -> {
                            label = String(b, 40, 32, Charsets.ISO_8859_1).trim().ifEmpty { null }
                            publisher = String(b, 318, 128, Charsets.ISO_8859_1).trim().takeUnless { it.isEmpty() || it.startsWith("_") }
                            blocks = le32(b, 80)
                            created = isoDate(String(b, 813, 16, Charsets.ISO_8859_1))
                        }
                    }
                    id == "NSR02" || id == "NSR03" -> udf = true
                    id == "BEA01" || id == "TEA01" -> Unit
                    else -> if (sector > 18 && label != null) break
                }
                sector++
            }
            return DiskImageInfo(
                volumeLabel = label,
                fileSystems = listOfNotNull("ISO 9660", if (udf) "UDF" else null),
                bootable = boot, bootDetail = if (boot) "El Torito" else null,
                createdMillis = created, publisher = publisher,
                sizeBytes = if (blocks > 0) blocks * 2048 else file.length(),
            )
        }
    }

    private fun isoDate(s: String): Long? = runCatching {
        if (s.all { it == '0' || it == ' ' }) return null
        java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC")).apply {
            set(s.substring(0, 4).toInt(), s.substring(4, 6).toInt() - 1, s.substring(6, 8).toInt(), s.substring(8, 10).toInt(), s.substring(10, 12).toInt(), s.substring(12, 14).toInt())
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }.getOrNull()

    fun open(path: String): InputStream {
        val e = extents[path] ?: throw CorruptArchiveException()
        val raf = RandomAccessFile(file, "r"); raf.seek(e.lba * 2048)
        return object : InputStream() {
            var left = e.size
            override fun read(): Int { if (left <= 0) return -1; left--; return raf.read() }
            override fun read(b: ByteArray, off: Int, len: Int): Int { if (left <= 0) return -1; val n = raf.read(b, off, minOf(len.toLong(), left).toInt()); if (n > 0) left -= n; return n }
            override fun close() = raf.close()
        }
    }

    private fun read(raf: RandomAccessFile, pos: Long, len: Int): ByteArray { val b = ByteArray(len); raf.seek(pos); var n = 0; while (n < len) { val r = raf.read(b, n, len - n); if (r < 0) break; n += r }; return if (n == len) b else b.copyOf(n) }
    private fun le32(b: ByteArray, o: Int): Long = (b[o].toLong() and 0xFF) or ((b[o + 1].toLong() and 0xFF) shl 8) or ((b[o + 2].toLong() and 0xFF) shl 16) or ((b[o + 3].toLong() and 0xFF) shl 24)
}
