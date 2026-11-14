package com.cyberav3s.core.ui

import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.size.Dimension
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import okio.ByteString.Companion.toByteString

private const val MAX_SOURCE_BYTES = 256L * 1024 * 1024
private const val MAX_PIXELS = 60_000_000L

private fun targetEdge(options: Options): Int {
    val w = (options.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
    val h = (options.size.height as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
    return minOf(maxOf(w, h).coerceAtLeast(1), 4096)
}

private fun scaled(pixels: IntArray, width: Int, height: Int, options: Options): Pair<Bitmap, Boolean> {
    val bmp = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    val edge = targetEdge(options)
    val longest = maxOf(width, height)
    if (longest <= edge) return bmp to false
    val f = edge.toFloat() / longest
    val out = Bitmap.createScaledBitmap(bmp, (width * f).toInt().coerceAtLeast(1), (height * f).toInt().coerceAtLeast(1), true)
    if (out !== bmp) bmp.recycle()
    return out to true
}

private fun ImageSource.readAll(): ByteArray {
    val src = source()
    src.request(MAX_SOURCE_BYTES + 1)
    require(src.buffer.size <= MAX_SOURCE_BYTES) { "Image too large" }
    return src.readByteArray()
}

class TiffDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val (pixels, w, h) = TiffReader(source.readAll()).read()
        val (bmp, sampled) = scaled(pixels, w, h, options)
        return DecodeResult(bmp.asImage(), sampled)
    }

    class Factory : Decoder.Factory {
        private val le = byteArrayOf(0x49, 0x49, 0x2A, 0x00).toByteString()
        private val be = byteArrayOf(0x4D, 0x4D, 0x00, 0x2A).toByteString()
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? {
            val s = result.source.source()
            return if (s.rangeEquals(0, le) || s.rangeEquals(0, be)) TiffDecoder(result.source, options) else null
        }
    }
}

class PsdDecoder(private val source: ImageSource, private val options: Options) : Decoder {
    override suspend fun decode(): DecodeResult {
        val (pixels, w, h) = PsdReader(source.readAll()).read()
        val (bmp, sampled) = scaled(pixels, w, h, options)
        return DecodeResult(bmp.asImage(), sampled)
    }

    class Factory : Decoder.Factory {
        private val magic = byteArrayOf(0x38, 0x42, 0x50, 0x53, 0x00, 0x01).toByteString()
        override fun create(result: SourceFetchResult, options: Options, imageLoader: ImageLoader): Decoder? =
            if (result.source.source().rangeEquals(0, magic)) PsdDecoder(result.source, options) else null
    }
}

internal class TiffReader(private val d: ByteArray) {
    private val little = d[0] == 0x49.toByte()

    private fun u16(o: Int): Int = if (little) (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)
    else ((d[o].toInt() and 0xFF) shl 8) or (d[o + 1].toInt() and 0xFF)

    private fun u32(o: Int): Long = if (little) (u16(o).toLong()) or (u16(o + 2).toLong() shl 16)
    else (u16(o).toLong() shl 16) or u16(o + 2).toLong()

    private fun values(o: Int): List<Long> {
        val type = u16(o + 2); val count = u32(o + 4).toInt()
        val size = when (type) { 1, 2, 6, 7 -> 1; 3, 8 -> 2; 4, 9 -> 4; else -> 4 }
        val base = if (size * count <= 4) o + 8 else u32(o + 8).toInt()
        return List(count) { i ->
            when (size) {
                1 -> (d[base + i].toInt() and 0xFF).toLong()
                2 -> u16(base + i * 2).toLong()
                else -> u32(base + i * 4)
            }
        }
    }

    fun read(): Triple<IntArray, Int, Int> {
        val ifd = u32(4).toInt()
        val tags = HashMap<Int, List<Long>>()
        val n = u16(ifd)
        for (i in 0 until n) { val e = ifd + 2 + i * 12; tags[u16(e)] = values(e) }
        val width = tags[256]!!.first().toInt(); val height = tags[257]!!.first().toInt()
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_PIXELS) { "Unsupported TIFF size" }
        val bits = tags[258]?.first()?.toInt() ?: 1
        val compression = tags[259]?.first()?.toInt() ?: 1
        val photometric = tags[262]?.first()?.toInt() ?: 1
        val spp = tags[277]?.first()?.toInt() ?: 1
        val planar = tags[284]?.first()?.toInt() ?: 1
        val predictor = tags[317]?.first()?.toInt() ?: 1
        val colorMap = tags[320]
        require(planar == 1) { "Planar TIFF not supported" }
        require(compression in setOf(1, 5, 8, 32946, 32773)) { "TIFF compression $compression not supported" }
        require(bits == 1 || bits == 4 || bits == 8 || bits == 16) { "TIFF depth not supported" }

        val tiled = tags.containsKey(322)
        val blockW = if (tiled) tags[322]!!.first().toInt() else width
        val blockH = if (tiled) tags[323]!!.first().toInt() else (tags[278]?.first() ?: height.toLong()).coerceIn(1L, height.toLong()).toInt()
        val offsets = (if (tiled) tags[324] else tags[273])!!
        val counts = (if (tiled) tags[325] else tags[279]) ?: List(offsets.size) { (d.size - offsets[it]).coerceAtLeast(0) }
        val across = if (tiled) (width + blockW - 1) / blockW else 1
        val bytesPerSample = if (bits == 16) 2 else 1
        val rowBytes = if (bits < 8) (blockW * spp * bits + 7) / 8 else blockW * spp * bytesPerSample

        val out = IntArray(width * height)
        offsets.forEachIndexed { index, off ->
            val raw = d.copyOfRange(off.toInt(), (off + counts[index]).toInt().coerceAtMost(d.size))
            val data = when (compression) {
                1 -> raw
                5 -> lzw(raw, rowBytes * blockH)
                8, 32946 -> inflate(raw, rowBytes * blockH)
                32773 -> packBits(raw, rowBytes * blockH)
                else -> raw
            }
            if (predictor == 2 && bits == 8) for (r in 0 until blockH) {
                val start = r * rowBytes
                for (x in spp until rowBytes) { val p = start + x; if (p < data.size) data[p] = (data[p] + data[p - spp]).toByte() }
            }
            val bx = if (tiled) (index % across) * blockW else 0
            val by = if (tiled) (index / across) * blockH else index * blockH
            for (r in 0 until blockH) {
                val y = by + r; if (y >= height) break
                for (c in 0 until blockW) {
                    val x = bx + c; if (x >= width) break
                    out[y * width + x] = pixel(data, r * rowBytes, c, bits, spp, photometric, colorMap)
                }
            }
        }
        return Triple(out, width, height)
    }

    private fun sample(data: ByteArray, rowStart: Int, index: Int, bits: Int): Int = when (bits) {
        8 -> data.getOrElse(rowStart + index) { 0 }.toInt() and 0xFF
        16 -> { val p = rowStart + index * 2; if (little) data.getOrElse(p + 1) { 0 }.toInt() and 0xFF else data.getOrElse(p) { 0 }.toInt() and 0xFF }
        4 -> { val b = data.getOrElse(rowStart + index / 2) { 0 }.toInt() and 0xFF; if (index % 2 == 0) b shr 4 else b and 0x0F }
        else -> { val b = data.getOrElse(rowStart + index / 8) { 0 }.toInt() and 0xFF; (b shr (7 - index % 8)) and 1 }
    }

    private fun pixel(data: ByteArray, rowStart: Int, col: Int, bits: Int, spp: Int, photometric: Int, map: List<Long>?): Int {
        fun s(k: Int) = sample(data, rowStart, col * spp + k, bits)
        return when (photometric) {
            2 -> {
                val a = if (spp >= 4) s(3) else 255
                (a shl 24) or (s(0) shl 16) or (s(1) shl 8) or s(2)
            }
            3 -> {
                val i = s(0); val n = (map?.size ?: 0) / 3
                if (map == null || i >= n) 0xFF000000.toInt()
                else (0xFF shl 24) or (((map[i] shr 8).toInt() and 0xFF) shl 16) or (((map[n + i] shr 8).toInt() and 0xFF) shl 8) or ((map[2 * n + i] shr 8).toInt() and 0xFF)
            }
            5 -> {
                val c = s(0); val m = s(1); val y = s(2); val k = s(3)
                val r = 255 - minOf(255, c + k); val g = 255 - minOf(255, m + k); val b = 255 - minOf(255, y + k)
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            else -> {
                var v = s(0)
                v = when (bits) { 1 -> v * 255; 4 -> v * 17; else -> v }
                if (photometric == 0) v = 255 - v
                val a = if (spp >= 2) s(1) else 255
                (a shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
    }

    private fun inflate(src: ByteArray, expected: Int): ByteArray {
        val inf = Inflater(); inf.setInput(src)
        val out = ByteArrayOutputStream(expected.coerceAtLeast(1024)); val buf = ByteArray(64 * 1024)
        while (!inf.finished()) { val n = inf.inflate(buf); if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break; out.write(buf, 0, n) }
        inf.end(); return out.toByteArray()
    }

    private fun packBits(src: ByteArray, expected: Int): ByteArray {
        val out = ByteArrayOutputStream(expected.coerceAtLeast(1024)); var i = 0
        while (i < src.size && out.size() < expected) {
            val n = src[i++].toInt()
            when {
                n in 0..127 -> { val len = minOf(n + 1, src.size - i); out.write(src, i, len); i += len }
                n in -127..-1 -> { if (i < src.size) { val b = src[i++].toInt(); repeat(1 - n) { out.write(b) } } }
            }
        }
        return out.toByteArray()
    }

    private fun lzw(src: ByteArray, expected: Int): ByteArray {
        val out = ByteArrayOutputStream(expected.coerceAtLeast(1024))
        val table = arrayOfNulls<ByteArray>(4096)
        for (i in 0 until 256) table[i] = byteArrayOf(i.toByte())
        var next = 258; var width = 9; var bitPos = 0L; var prev: ByteArray? = null
        val totalBits = src.size * 8L
        fun readCode(): Int {
            if (bitPos + width > totalBits) return 257
            var code = 0
            for (k in 0 until width) {
                val p = bitPos + k
                val bit = (src[(p / 8).toInt()].toInt() shr (7 - (p % 8).toInt())) and 1
                code = (code shl 1) or bit
            }
            bitPos += width; return code
        }
        while (true) {
            val code = readCode()
            if (code == 257) break
            if (code == 256) {
                next = 258; width = 9; prev = null
                val c = readCode(); if (c == 257) break
                val e = table[c] ?: break
                out.write(e); prev = e; continue
            }
            val entry = when {
                code < next && table[code] != null -> table[code]!!
                code == next && prev != null -> prev + prev[0]
                else -> break
            }
            out.write(entry)
            if (prev != null && next < 4096) { table[next++] = prev + entry[0] }
            prev = entry
            width = when { next + 1 >= 2048 -> 12; next + 1 >= 1024 -> 11; next + 1 >= 512 -> 10; else -> 9 }
        }
        return out.toByteArray()
    }
}

internal class PsdReader(private val d: ByteArray) {
    private fun u16(o: Int) = ((d[o].toInt() and 0xFF) shl 8) or (d[o + 1].toInt() and 0xFF)
    private fun u32(o: Int) = (u16(o).toLong() shl 16) or u16(o + 2).toLong()

    fun read(): Triple<IntArray, Int, Int> {
        val channels = u16(12); val height = u32(14).toInt(); val width = u32(18).toInt()
        val depth = u16(22); val mode = u16(24)
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_PIXELS) { "Unsupported PSD size" }
        require(depth == 8 || depth == 16) { "PSD depth not supported" }
        var p = 26
        p += 4 + u32(p).toInt()
        p += 4 + u32(p).toInt()
        p += 4 + u32(p).toInt()
        val compression = u16(p); p += 2
        val bps = depth / 8
        val plane = width * height
        val planes = Array(channels) { ByteArray(plane) }
        if (compression == 0) {
            for (c in 0 until channels) for (i in 0 until plane) {
                val idx = p + (c * plane + i) * bps
                if (idx < d.size) planes[c][i] = d[idx]
            }
        } else {
            require(compression == 1) { "PSD compression not supported" }
            val counts = IntArray(channels * height) { u16(p + it * 2) }
            var src = p + channels * height * 2
            for (c in 0 until channels) for (y in 0 until height) {
                val len = counts[c * height + y]
                var i = src; val end = minOf(src + len, d.size); var x = 0
                val row = planes[c]; val base = y * width
                while (i < end && x < width) {
                    val n = d[i++].toInt()
                    if (n >= 0) { val cnt = minOf(n + 1, width - x, end - i); System.arraycopy(d, i, row, base + x, cnt); i += n + 1; x += cnt }
                    else if (n != -128) { val b = if (i < end) d[i++] else 0; val cnt = minOf(1 - n, width - x); java.util.Arrays.fill(row, base + x, base + x + cnt, b); x += cnt }
                }
                src += len
            }
        }
        fun ch(c: Int, i: Int) = if (c < channels) planes[c][i].toInt() and 0xFF else 255
        val out = IntArray(plane)
        for (i in 0 until plane) {
            out[i] = when (mode) {
                3 -> { val a = if (channels >= 4) ch(3, i) else 255; (a shl 24) or (ch(0, i) shl 16) or (ch(1, i) shl 8) or ch(2, i) }
                4 -> {
                    val c = 255 - ch(0, i); val m = 255 - ch(1, i); val y = 255 - ch(2, i); val k = 255 - ch(3, i)
                    val r = 255 - minOf(255, c + k); val g = 255 - minOf(255, m + k); val b = 255 - minOf(255, y + k)
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                else -> { val v = ch(0, i); val a = if (channels >= 2 && mode == 1) ch(1, i) else 255; (a shl 24) or (v shl 16) or (v shl 8) or v }
            }
        }
        return Triple(out, width, height)
    }
}
