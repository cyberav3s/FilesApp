package com.cyberav3s.core.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import okio.ByteString.Companion.encodeUtf8

private fun edgeOf(options: Options): Int {
    val w = (options.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
    val h = (options.size.height as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
    return minOf(maxOf(w, h).coerceAtLeast(1), 4096)
}

private fun sampleFor(width: Int, height: Int, edge: Int): Int {
    var s = 1
    while (maxOf(width, height) / (s * 2) >= edge) s *= 2
    return s
}

private fun ImageSource.fileExt(): String = runCatching { fileOrNull()?.name?.substringAfterLast('.', "")?.lowercase() }.getOrNull().orEmpty()

private fun Bitmap.oriented(orientation: Int): Bitmap {
    val m = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        else -> return this
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, m, true).also { if (it !== this) recycle() }
}

object ImageFiles {
    val raw: Set<String> = setOf(
        "dng", "cr2", "cr3", "crw", "nef", "nrw", "arw", "srf", "sr2", "srw", "orf", "rw2", "raf", "pef",
        "raw", "3fr", "erf", "kdc", "dcr", "mrw", "mos", "x3f", "iiq", "rwl",
    )
    val heif: Set<String> = setOf("heic", "heif", "hif", "avif")
    val exotic: Set<String> = ExoticImages.extensions

    private const val MAX_READ = 256L * 1024 * 1024

    fun decode(file: File, maxEdge: Int): Bitmap? {
        val ext = file.extension.lowercase()
        if (ext in exotic) return attempt("exotic", file) { exotic(file, maxEdge) }
        if (ext in heif) return heifChain(file, maxEdge)
        if (ext in raw) return attempt("raw", file) { RawPreview.decode(file, maxEdge) }
            ?: attempt("raw-tiff", file) { tiffPreview(file, maxEdge) }
            ?: attempt("raw-exif", file) { exifThumbnail(file) }
            ?: attempt("sampled", file) { sampled(file, maxEdge) }
        return attempt("sampled", file) { sampled(file, maxEdge) }
            ?: attempt("platform", file) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) platform(file, maxEdge) else null }
            ?: attempt("exotic", file) { exotic(file, maxEdge) }
    }

    /** HEIF/AVIF: the platform decoder first, then BitmapFactory, the media retriever and finally the EXIF thumbnail. */
    private fun heifChain(file: File, maxEdge: Int): Bitmap? =
        attempt("heif-platform", file) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) platform(file, maxEdge) else null }
            ?: attempt("heif-bitmapfactory", file) { sampled(file, maxEdge) }
            ?: attempt("heif-retriever", file) { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) retrieverImage(file, maxEdge) else null }
            ?: attempt("heif-exif", file) { exifThumbnail(file) }

    private inline fun attempt(step: String, file: File, block: () -> Bitmap?): Bitmap? =
        try { block() } catch (t: Throwable) {
            android.util.Log.w("ImageFiles", "$step failed for ${file.name}: $t")
            null
        }

    private fun readBytes(file: File): ByteArray {
        require(file.length() in 1..MAX_READ) { "File too large to decode" }
        return file.readBytes()
    }

    private fun exotic(file: File, maxEdge: Int): Bitmap? {
        val img = ExoticImages.read(file.extension, readBytes(file)) ?: return null
        return toBitmap(img, maxEdge)
    }

    internal fun toBitmap(img: DecodedPixels, maxEdge: Int): Bitmap {
        val bmp = Bitmap.createBitmap(img.pixels, img.width, img.height, Bitmap.Config.ARGB_8888)
        val longest = maxOf(img.width, img.height)
        if (longest <= maxEdge) return bmp
        val f = maxEdge.toFloat() / longest
        return Bitmap.createScaledBitmap(bmp, (img.width * f).toInt().coerceAtLeast(1), (img.height * f).toInt().coerceAtLeast(1), true)
            .also { if (it !== bmp) bmp.recycle() }
    }

    private fun tiffPreview(file: File, maxEdge: Int): Bitmap? {
        val bytes = readBytes(file)
        val orientation = runCatching { ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        return when (val p = RawTiffPreview(bytes).best()) {
            is RawTiffPreview.Jpeg -> {
                val len = minOf(p.length, bytes.size - p.offset)
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, p.offset, len, b)
                BitmapFactory.decodeByteArray(bytes, p.offset, len, BitmapFactory.Options().apply { inSampleSize = sampleFor(b.outWidth, b.outHeight, maxEdge) })?.oriented(orientation)
            }
            is RawTiffPreview.Rgb -> toBitmap(p.image, maxEdge).oriented(orientation)
            null -> null
        }
    }

    private fun exifThumbnail(file: File): Bitmap? {
        val exif = ExifInterface(file)
        val bmp = exif.thumbnailBitmap ?: return null
        return bmp.oriented(exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1))
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    private fun retrieverImage(file: File, maxEdge: Int): Bitmap? = android.media.MediaMetadataRetriever().run {
        try {
            setDataSource(file.path)
            val bmp = primaryImage ?: getImageAtIndex(0) ?: return@run null
            val longest = maxOf(bmp.width, bmp.height)
            if (longest <= maxEdge) bmp
            else Bitmap.createScaledBitmap(bmp, bmp.width * maxEdge / longest, bmp.height * maxEdge / longest, true).also { if (it !== bmp) bmp.recycle() }
        } finally {
            runCatching { release() }
        }
    }

    fun size(file: File): Pair<Int, Int>? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, o)
        if (o.outWidth > 0) return o.outWidth to o.outHeight
        return decode(file, 4096)?.let { (it.width to it.height).also { _ -> it.recycle() } }
    }

    private fun sampled(file: File, maxEdge: Int): Bitmap? {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        if (b.outWidth <= 0) return null
        val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sampleFor(b.outWidth, b.outHeight, maxEdge) }) ?: return null
        val o = runCatching { ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        return bmp.oriented(o)
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.P)
    internal fun platform(file: File, maxEdge: Int): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize(sampleFor(info.size.width, info.size.height, maxEdge))
            runCatching { decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB)) }
        }
}

internal object RawPreview {
    private const val SCAN_LIMIT = 48L * 1024 * 1024
    private const val MAX_CANDIDATES = 64

    private data class Candidate(val offset: Long, val width: Int, val height: Int)

    fun decode(file: File, maxEdge: Int): Bitmap? {
        val candidates = candidates(file)
        if (candidates.isEmpty()) return null
        val sorted = candidates.sortedBy { maxOf(it.width, it.height) }
        val pick = sorted.firstOrNull { maxOf(it.width, it.height) >= maxEdge } ?: sorted.last()
        val ordered = listOf(pick) + sorted.reversed().filter { it != pick }
        val orientation = runCatching { ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        for (c in ordered) {
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(c.width, c.height, maxEdge) }
            val bmp = open(file, c.offset).use { BitmapFactory.decodeStream(it, null, opts) } ?: continue
            return bmp.oriented(orientation)
        }
        return null
    }

    private fun open(file: File, offset: Long) = BufferedInputStream(FileInputStream(file).also { it.channel.position(offset) }, 64 * 1024)

    private fun candidates(file: File): List<Candidate> {
        val found = ArrayList<Candidate>()
        val offsets = ArrayList<Long>()
        RandomAccessFile(file, "r").use { raf ->
            val limit = minOf(raf.length(), SCAN_LIMIT)
            val buf = ByteArray(1 shl 20)
            var pos = 0L
            while (pos < limit && offsets.size < MAX_CANDIDATES * 4) {
                raf.seek(pos)
                val n = raf.read(buf, 0, minOf(buf.size.toLong(), limit - pos).toInt())
                if (n <= 3) break
                for (i in 0 until n - 3) {
                    if (buf[i] == 0xFF.toByte() && buf[i + 1] == 0xD8.toByte() && buf[i + 2] == 0xFF.toByte()) {
                        val m = buf[i + 3].toInt() and 0xFF
                        if (m in 0xC0..0xFE && m != 0xD8 && m != 0xFF) offsets += pos + i
                    }
                }
                pos += n - 3
            }
        }
        for (off in offsets) {
            if (found.size >= MAX_CANDIDATES) break
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            runCatching { open(file, off).use { BitmapFactory.decodeStream(it, null, o) } }
            if (o.outWidth >= 64 && o.outHeight >= 64 && o.outMimeType == "image/jpeg") found += Candidate(off, o.outWidth, o.outHeight)
        }
        return found
    }
}

class HeifDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val edge = edgeOf(options)
        val bmp = ImageFiles.decode(source.file().toFile(), edge) ?: error("Couldn't decode HEIF image")
        return DecodeResult(bmp.asImage(), true)
    }

    class Factory : Decoder.Factory {
        private val ftyp = "ftyp".encodeUtf8()
        private val brands = listOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1", "avif", "avis").map { it.encodeUtf8() }
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
            if (runCatching { result.source.fileOrNull() }.getOrNull() == null) return null
            val s = result.source.source()
            val byExt = result.source.fileExt() in ImageFiles.heif
            val byMagic = runCatching { s.rangeEquals(4, ftyp) && brands.any { s.rangeEquals(8, it) } }.getOrDefault(false)
            return if (byExt || byMagic) HeifDecoder(result.source, options) else null
        }
    }
}

class RawDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val bmp = ImageFiles.decode(source.file().toFile(), edgeOf(options)) ?: error("No preview in RAW file")
        return DecodeResult(bmp.asImage(), true)
    }

    class Factory : Decoder.Factory {
        private val orf = listOf("IIRO", "IIRS", "MMOR").map { it.encodeUtf8() }
        private val raf = "FUJIFILMCCD-RAW".encodeUtf8()
        private val rw2 = byteArrayOf(0x49, 0x49, 0x55, 0x00)
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (runCatching { result.source.fileOrNull() }.getOrNull() == null) return null
            val ext = result.source.fileExt()
            if (ext in ImageFiles.raw) return RawDecoder(result.source, options)
            val s = result.source.source()
            val magic = runCatching {
                orf.any { s.rangeEquals(0, it) } || s.rangeEquals(0, raf) ||
                    s.rangeEquals(0, okio.ByteString.of(*rw2))
            }.getOrDefault(false)
            return if (magic) RawDecoder(result.source, options) else null
        }
    }
}

/** DDS, OpenEXR, FITS, Radiance HDR and XBM, by extension or by header. */
class ExoticDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val file = runCatching { source.fileOrNull()?.toFile() }.getOrNull()
        val edge = edgeOf(options)
        val img = if (file != null) ExoticImages.read(file.extension, file.readBytes())
        else ExoticImages.read("", source.source().readByteArray())
        val pixels = img ?: error("Unsupported image")
        val bmp = ImageFiles.toBitmap(pixels, edge)
        return DecodeResult(bmp.asImage(), maxOf(pixels.width, pixels.height) > edge)
    }

    class Factory : Decoder.Factory {
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            if (result.source.fileExt() in ImageFiles.exotic) return ExoticDecoder(result.source, options)
            val head = runCatching {
                val peek = result.source.source().peek()
                peek.request(512)
                peek.readByteArray(minOf(512L, peek.buffer.size))
            }.getOrNull() ?: return null
            return if (ExoticImages.sniff(head) != null) ExoticDecoder(result.source, options) else null
        }
    }
}
