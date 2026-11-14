package com.cyberav3s.core.model

import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipFile

object FileSniffer {
    private const val HEAD = 64

    fun sniff(file: File): String? = runCatching {
        if (!file.isFile || file.length() == 0L) return@runCatching null
        val head = ByteArray(HEAD)
        val n = file.inputStream().use { it.read(head) }.coerceAtLeast(0)
        val h = head.copyOf(n)
        detect(h, file)
    }.getOrNull()

    private fun ByteArray.at(offset: Int, vararg bytes: Int): Boolean =
        size >= offset + bytes.size && bytes.indices.all { this[offset + it] == bytes[it].toByte() }

    private fun ByteArray.ascii(offset: Int, text: String): Boolean =
        size >= offset + text.length && text.indices.all { this[offset + it] == text[it].code.toByte() }

    private fun detect(h: ByteArray, file: File): String? = when {
        h.ascii(0, "%PDF-") -> "pdf"
        h.at(0, 0x50, 0x4B, 0x03, 0x04) || h.at(0, 0x50, 0x4B, 0x05, 0x06) -> zipFlavor(file)
        h.ascii(0, "Rar!\u001A\u0007") -> "rar"
        h.at(0, 0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> "7z"
        h.at(0, 0x1F, 0x8B) -> "gz"
        h.ascii(0, "BZh") -> "bz2"
        h.at(0, 0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00) -> "xz"
        h.at(0, 0x28, 0xB5, 0x2F, 0xFD) -> "zst"
        h.at(0, 0x04, 0x22, 0x4D, 0x18) -> "lz4"
        h.ascii(0, "LZIP") -> "lz"
        h.ascii(0, "MSCF") -> "cab"
        h.at(0, 0x60, 0xEA) -> "arj"
        h.ascii(0, "MSWIM") -> "wim"
        h.ascii(0, "!<arch>") -> "deb"
        h.at(0, 0xED, 0xAB, 0xEE, 0xDB) -> "rpm"
        h.at(0, 0x89, 0x50, 0x4E, 0x47) -> "png"
        h.at(0, 0xFF, 0xD8, 0xFF) -> "jpg"
        h.ascii(0, "GIF8") -> "gif"
        h.ascii(0, "RIFF") && h.ascii(8, "WEBP") -> "webp"
        h.ascii(0, "RIFF") && h.ascii(8, "WAVE") -> "wav"
        h.ascii(0, "RIFF") && h.ascii(8, "AVI ") -> "avi"
        h.ascii(0, "BM") && h.size > 14 && h[6] == 0.toByte() && h[7] == 0.toByte() -> "bmp"
        h.at(0, 0x49, 0x49, 0x2A, 0x00) || h.at(0, 0x4D, 0x4D, 0x00, 0x2A) -> "tiff"
        h.ascii(0, "8BPS") -> "psd"
        h.at(0, 0x00, 0x00, 0x01, 0x00) -> "ico"
        h.ascii(4, "ftyp") -> ftyp(h)
        h.at(0, 0x1A, 0x45, 0xDF, 0xA3) -> if (String(h, Charsets.ISO_8859_1).contains("webm")) "webm" else "mkv"
        h.ascii(0, "OggS") -> if (String(h, Charsets.ISO_8859_1).contains("OpusHead")) "opus" else "ogg"
        h.ascii(0, "fLaC") -> "flac"
        h.ascii(0, "ID3") -> "mp3"
        h.size > 1 && h[0] == 0xFF.toByte() && (h[1].toInt() and 0xE0) == 0xE0 && (h[1].toInt() and 0x06) != 0 -> "mp3"
        h.size > 1 && h[0] == 0xFF.toByte() && (h[1].toInt() and 0xF6) == 0xF0 -> "aac"
        h.ascii(0, "#!AMR") -> "amr"
        h.ascii(0, "FLV") -> "flv"
        h.at(0, 0x00, 0x00, 0x01, 0xBA) -> "mpg"
        isMpegTs(h, file) -> "ts"
        h.ascii(0, "SQLite format 3") -> "sqlite"
        h.at(0, 0x00, 0x01, 0x00, 0x00, 0x00) -> "ttf"
        h.ascii(0, "OTTO") -> "otf"
        h.ascii(0, "BEGIN:VCARD") -> "vcf"
        h.ascii(0, "d8:announce") || h.ascii(0, "d13:announce") -> "torrent"
        isIso(file) -> "iso"
        else -> textFlavor(h)
    }

    private fun ftyp(h: ByteArray): String {
        val brand = String(h, 8, minOf(4, h.size - 8), Charsets.ISO_8859_1)
        return when {
            brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("mif1") || brand.startsWith("msf1") -> "heic"
            brand.startsWith("avif") || brand.startsWith("avis") -> "avif"
            brand.startsWith("M4A") || brand.startsWith("M4B") -> "m4a"
            brand.startsWith("qt") -> "mov"
            brand.startsWith("3g2") -> "3g2"
            brand.startsWith("3g") -> "3gp"
            brand.startsWith("crx") -> "cr3"
            else -> "mp4"
        }
    }

    private fun isMpegTs(h: ByteArray, file: File): Boolean {
        if (h.isEmpty()) return false
        val offsets = when (0x47.toByte()) { h[0] -> 0; h.getOrNull(4) -> 4; else -> return false }
        val packet = if (offsets == 0) 188 else 192
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                (1..3).all { i ->
                    val pos = offsets + packet.toLong() * i
                    pos < raf.length() && run { raf.seek(pos); raf.read() == 0x47 }
                }
            }
        }.getOrDefault(false)
    }

    private fun isIso(file: File): Boolean = file.length() > 0x8006 && runCatching {
        RandomAccessFile(file, "r").use { raf -> raf.seek(0x8001); val b = ByteArray(5); raf.readFully(b); String(b, Charsets.ISO_8859_1) == "CD001" }
    }.getOrDefault(false)

    private fun zipFlavor(file: File): String = runCatching {
        ZipFile(file).use { z ->
            val mimetype = z.getEntry("mimetype")?.let { e -> z.getInputStream(e).use { String(it.readBytes(), Charsets.US_ASCII).trim() } }
            when {
                mimetype == "application/epub+zip" -> "epub"
                mimetype == "application/vnd.oasis.opendocument.text" -> "odt"
                mimetype == "application/vnd.oasis.opendocument.spreadsheet" -> "ods"
                mimetype == "application/vnd.oasis.opendocument.presentation" -> "odp"
                z.getEntry("word/document.xml") != null -> "docx"
                z.getEntry("xl/workbook.xml") != null -> "xlsx"
                z.getEntry("ppt/presentation.xml") != null -> "pptx"
                z.getEntry("AndroidManifest.xml") != null && z.getEntry("classes.dex") != null -> "apk"
                z.getEntry("META-INF/MANIFEST.MF") != null -> "jar"
                else -> "zip"
            }
        }
    }.getOrDefault("zip")

    private fun textFlavor(h: ByteArray): String? {
        if (h.isEmpty()) return null
        val printable = h.count { b -> val c = b.toInt() and 0xFF; c == 9 || c == 10 || c == 13 || c >= 32 }
        if (printable < h.size * 0.95) return null
        val s = String(h, Charsets.UTF_8).trimStart('﻿', ' ', '\n', '\r', '\t').lowercase()
        return when {
            s.startsWith("<svg") || (s.startsWith("<?xml") && s.contains("<svg")) -> "svg"
            s.startsWith("<!doctype html") || s.startsWith("<html") -> "html"
            s.startsWith("<?xml") -> "xml"
            s.startsWith("{\\rtf") -> "rtf"
            s.startsWith("{") || s.startsWith("[") -> "json"
            s.startsWith("#!") -> "sh"
            s.startsWith("webvtt") -> "vtt"
            s.startsWith("#extm3u") -> "m3u"
            s.startsWith("begin:vcalendar") -> "ics"
            s.startsWith("-----begin") -> "pem"
            else -> "txt"
        }
    }
}
