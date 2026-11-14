package com.cyberav3s.core.ui

import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure-Kotlin readers for image formats Android can't decode itself:
 * DDS (DirectDraw Surface), OpenEXR, FITS, Radiance HDR and XBM.
 * Every reader returns ARGB_8888 pixels plus width and height.
 */
internal class DecodedPixels(val pixels: IntArray, val width: Int, val height: Int)

internal object ExoticImages {
    val extensions: Set<String> = setOf("dds", "exr", "fts", "fits", "fit", "hdr", "pic", "rgbe", "xyze", "xbm")

    private const val PIXEL_LIMIT = 60_000_000L

    fun read(ext: String, data: ByteArray): DecodedPixels? = when (sniff(data) ?: ext.lowercase()) {
        "dds" -> DdsReader(data).read()
        "exr" -> ExrReader(data).read()
        "fts", "fits", "fit" -> FitsReader(data).read()
        "hdr", "pic", "rgbe", "xyze" -> RadianceReader(data).read()
        "xbm" -> XbmReader(data).read()
        else -> null
    }

    /** Recognises the formats by content; returns null when the header isn't one of ours. */
    fun sniff(d: ByteArray): String? {
        fun ascii(o: Int, s: String) = d.size >= o + s.length && s.indices.all { d[o + it] == s[it].code.toByte() }
        return when {
            ascii(0, "DDS ") -> "dds"
            d.size >= 4 && d[0] == 0x76.toByte() && d[1] == 0x2F.toByte() && d[2] == 0x31.toByte() && d[3] == 0x01.toByte() -> "exr"
            ascii(0, "SIMPLE  =") -> "fts"
            ascii(0, "#?RADIANCE") || ascii(0, "#?RGBE") -> "hdr"
            ascii(0, "#define") && String(d, 0, minOf(d.size, 400), Charsets.ISO_8859_1).contains("_width") -> "xbm"
            else -> null
        }
    }

    internal fun checkSize(w: Int, h: Int) {
        require(w > 0 && h > 0 && w.toLong() * h <= PIXEL_LIMIT) { "Unsupported image size ${w}x$h" }
    }

    internal fun inflate(src: ByteArray, off: Int, len: Int, expected: Int): ByteArray {
        val inf = Inflater(); inf.setInput(src, off, len)
        val out = ByteArrayOutputStream(expected.coerceAtLeast(1024)); val buf = ByteArray(64 * 1024)
        try {
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(buf, 0, n)
            }
        } finally { inf.end() }
        return out.toByteArray()
    }

    private fun srgb(v: Float): Int {
        val c = if (v <= 0f) 0f else if (v >= 1f) 1f else if (v <= 0.0031308f) v * 12.92f else 1.055f * v.toDouble().pow(1 / 2.4).toFloat() - 0.055f
        return (c * 255f + 0.5f).toInt().coerceIn(0, 255)
    }

    /**
     * Maps linear HDR RGB(A) to 8-bit sRGB. Images that already sit in 0..1 are shown as-is;
     * brighter scenes are compressed with extended Reinhard so highlights keep detail.
     */
    fun toneMap(r: FloatArray, g: FloatArray, b: FloatArray, a: FloatArray?, w: Int, h: Int): IntArray {
        val n = w * h
        val step = maxOf(1, n / 200_000)
        val lum = ArrayList<Float>(n / step + 1)
        var logSum = 0.0; var count = 0
        var i = 0
        while (i < n) {
            val l = 0.2126f * r[i] + 0.7152f * g[i] + 0.0722f * b[i]
            if (l.isFinite() && l > 0f) { lum += l; logSum += ln(1e-4 + l); count++ }
            i += step
        }
        lum.sort()
        val p99 = if (lum.isEmpty()) 1f else lum[((lum.size - 1) * 0.99).toInt()]
        val hdr = p99 > 1.5f
        val key = if (count > 0) exp(logSum / count).toFloat() else 0.18f
        val exposure = if (hdr) 0.18f / key.coerceAtLeast(1e-4f) else 1f
        val white = if (hdr) (p99 * exposure).coerceAtLeast(1f) else 1f
        val white2 = white * white
        return IntArray(n) { p ->
            var rr = r[p]; var gg = g[p]; var bb = b[p]
            if (!rr.isFinite()) rr = 0f; if (!gg.isFinite()) gg = 0f; if (!bb.isFinite()) bb = 0f
            if (hdr) {
                rr *= exposure; gg *= exposure; bb *= exposure
                val l = 0.2126f * rr + 0.7152f * gg + 0.0722f * bb
                if (l > 0f) {
                    val ld = l * (1f + l / white2) / (1f + l)
                    val s = ld / l
                    rr *= s; gg *= s; bb *= s
                }
            }
            val alpha = a?.let { ((it[p].takeIf { v -> v.isFinite() } ?: 1f).coerceIn(0f, 1f) * 255f + 0.5f).toInt() } ?: 255
            (alpha shl 24) or (srgb(rr) shl 16) or (srgb(gg) shl 8) or srgb(bb)
        }
    }

    fun halfToFloat(h: Int): Float {
        val s = (h shr 15) and 1; val e = (h shr 10) and 0x1F; val m = h and 0x3FF
        val v = when (e) {
            0 -> m / 1024f * 2f.pow(-14)
            31 -> if (m == 0) Float.POSITIVE_INFINITY else Float.NaN
            else -> (1f + m / 1024f) * 2f.pow(e - 15)
        }
        return if (s == 1) -v else v
    }
}

// ---------------------------------------------------------------- DDS

internal class DdsReader(private val d: ByteArray) {
    private fun u32(o: Int): Long = (d[o].toLong() and 0xFF) or ((d[o + 1].toLong() and 0xFF) shl 8) or ((d[o + 2].toLong() and 0xFF) shl 16) or ((d[o + 3].toLong() and 0xFF) shl 24)
    private fun u16(o: Int): Int = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)

    fun read(): DecodedPixels {
        require(d.size >= 128 && String(d, 0, 4, Charsets.ISO_8859_1) == "DDS ") { "Not a DDS file" }
        val height = u32(12).toInt(); val width = u32(16).toInt()
        ExoticImages.checkSize(width, height)
        val pfFlags = u32(80); val fourCC = String(d, 84, 4, Charsets.ISO_8859_1)
        val bitCount = u32(88).toInt()
        val masks = longArrayOf(u32(92), u32(96), u32(100), u32(104))
        var off = 128
        val format: String = if (pfFlags and 0x4L != 0L) {
            if (fourCC == "DX10") {
                val dxgi = u32(128).toInt(); off = 148
                when (dxgi) {
                    70, 71, 72 -> "BC1"; 73, 74, 75 -> "BC2"; 76, 77, 78 -> "BC3"
                    79, 80 -> "BC4"; 81 -> "BC4S"; 82, 83 -> "BC5"; 84 -> "BC5S"
                    27, 28, 29 -> "RGBA8"; 87, 91 -> "BGRA8"; 88, 93 -> "BGRX8"
                    else -> error("DDS DXGI format $dxgi not supported")
                }
            } else when (fourCC) {
                "DXT1" -> "BC1"; "DXT2", "DXT3" -> "BC2"; "DXT4", "DXT5" -> "BC3"
                "ATI1", "BC4U" -> "BC4"; "BC4S" -> "BC4S"; "ATI2", "BC5U" -> "BC5"; "BC5S" -> "BC5S"
                else -> error("DDS format $fourCC not supported")
            }
        } else "MASK"
        val out = IntArray(width * height)
        when (format) {
            "BC1", "BC2", "BC3", "BC4", "BC4S", "BC5", "BC5S" -> blocks(format, off, width, height, out)
            "RGBA8", "BGRA8", "BGRX8" -> for (i in 0 until width * height) {
                val p = off + i * 4; if (p + 3 >= d.size) break
                val b0 = d[p].toInt() and 0xFF; val b1 = d[p + 1].toInt() and 0xFF; val b2 = d[p + 2].toInt() and 0xFF; val b3 = d[p + 3].toInt() and 0xFF
                out[i] = when (format) {
                    "RGBA8" -> (b3 shl 24) or (b0 shl 16) or (b1 shl 8) or b2
                    "BGRA8" -> (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
                    else -> (0xFF shl 24) or (b2 shl 16) or (b1 shl 8) or b0
                }
            }
            else -> masked(off, width, height, bitCount, masks, pfFlags, out)
        }
        return DecodedPixels(out, width, height)
    }

    private fun masked(off: Int, w: Int, h: Int, bits: Int, masks: LongArray, flags: Long, out: IntArray) {
        require(bits in setOf(8, 16, 24, 32)) { "DDS bit depth $bits not supported" }
        val bpp = bits / 8
        val pitch = ((w * bits + 7) / 8)
        val alphaOnly = flags and 0x2L != 0L && flags and 0x40L == 0L && flags and 0x20000L == 0L
        val luminance = flags and 0x20000L != 0L
        val hasAlpha = flags and 0x1L != 0L || alphaOnly
        fun channel(v: Long, mask: Long): Int {
            if (mask == 0L) return -1
            val shift = java.lang.Long.numberOfTrailingZeros(mask)
            val max = mask ushr shift
            return (((v and mask) ushr shift) * 255 / max).toInt()
        }
        for (y in 0 until h) for (x in 0 until w) {
            val p = off + y * pitch + x * bpp; if (p + bpp > d.size) return
            var v = 0L; for (k in 0 until bpp) v = v or ((d[p + k].toLong() and 0xFF) shl (8 * k))
            val i = y * w + x
            out[i] = when {
                alphaOnly -> (channel(v, masks[3].takeIf { it != 0L } ?: 0xFF).coerceAtLeast(0) shl 24) or 0xFFFFFF
                luminance -> {
                    val l = channel(v, masks[0]).coerceAtLeast(0)
                    val a = if (hasAlpha) channel(v, masks[3]).let { if (it < 0) 255 else it } else 255
                    (a shl 24) or (l shl 16) or (l shl 8) or l
                }
                else -> {
                    val r = channel(v, masks[0]).coerceAtLeast(0); val g = channel(v, masks[1]).coerceAtLeast(0); val b = channel(v, masks[2]).coerceAtLeast(0)
                    val a = if (hasAlpha) channel(v, masks[3]).let { if (it < 0) 255 else it } else 255
                    (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }

    private fun blocks(format: String, off: Int, w: Int, h: Int, out: IntArray) {
        val blockBytes = if (format == "BC1" || format == "BC4" || format == "BC4S") 8 else 16
        val bw = (w + 3) / 4; val bh = (h + 3) / 4
        val px = IntArray(16)
        var p = off
        for (by in 0 until bh) for (bx in 0 until bw) {
            if (p + blockBytes > d.size) return
            when (format) {
                "BC1" -> color(p, px, true, null)
                "BC2" -> { val a = IntArray(16) { i -> ((d[p + i / 2].toInt() shr ((i % 2) * 4)) and 0xF) * 17 }; color(p + 8, px, false, a) }
                "BC3" -> { val a = alphaBlock(p, false); color(p + 8, px, false, a) }
                "BC4", "BC4S" -> { val r = alphaBlock(p, format == "BC4S"); for (i in 0 until 16) px[i] = (0xFF shl 24) or (r[i] shl 16) or (r[i] shl 8) or r[i] }
                else -> {
                    val signed = format == "BC5S"
                    val r = alphaBlock(p, signed); val g = alphaBlock(p + 8, signed)
                    for (i in 0 until 16) {
                        val nx = r[i] / 127.5f - 1f; val ny = g[i] / 127.5f - 1f
                        val nz = sqrt((1f - nx * nx - ny * ny).coerceAtLeast(0f))
                        val b = ((nz + 1f) * 127.5f).toInt().coerceIn(0, 255)
                        px[i] = (0xFF shl 24) or (r[i] shl 16) or (g[i] shl 8) or b
                    }
                }
            }
            for (i in 0 until 16) {
                val x = bx * 4 + i % 4; val y = by * 4 + i / 4
                if (x < w && y < h) out[y * w + x] = px[i]
            }
            p += blockBytes
        }
    }

    private fun rgb565(c: Int) = intArrayOf(((c shr 11) and 0x1F) * 255 / 31, ((c shr 5) and 0x3F) * 255 / 63, (c and 0x1F) * 255 / 31)

    private fun color(p: Int, out: IntArray, bc1: Boolean, alpha: IntArray?) {
        val c0 = u16(p); val c1 = u16(p + 2)
        val a = rgb565(c0); val b = rgb565(c1)
        val pal = Array(4) { IntArray(4) }
        pal[0] = intArrayOf(a[0], a[1], a[2], 255); pal[1] = intArrayOf(b[0], b[1], b[2], 255)
        if (!bc1 || c0 > c1) {
            pal[2] = IntArray(4) { k -> if (k == 3) 255 else (2 * a[k] + b[k]) / 3 }
            pal[3] = IntArray(4) { k -> if (k == 3) 255 else (a[k] + 2 * b[k]) / 3 }
        } else {
            pal[2] = IntArray(4) { k -> if (k == 3) 255 else (a[k] + b[k]) / 2 }
            pal[3] = intArrayOf(0, 0, 0, 0)
        }
        val idx = u32(p + 4)
        for (i in 0 until 16) {
            val c = pal[((idx shr (2 * i)) and 3).toInt()]
            val al = alpha?.get(i) ?: c[3]
            out[i] = (al shl 24) or (c[0] shl 16) or (c[1] shl 8) or c[2]
        }
    }

    private fun alphaBlock(p: Int, signed: Boolean): IntArray {
        var a0 = d[p].toInt(); var a1 = d[p + 1].toInt()
        if (signed) { a0 = (a0.coerceAtLeast(-127) + 127) * 255 / 254; a1 = (a1.coerceAtLeast(-127) + 127) * 255 / 254 }
        else { a0 = a0 and 0xFF; a1 = a1 and 0xFF }
        val pal = IntArray(8)
        pal[0] = a0; pal[1] = a1
        if (a0 > a1) for (i in 1..6) pal[i + 1] = ((7 - i) * a0 + i * a1) / 7
        else { for (i in 1..4) pal[i + 1] = ((5 - i) * a0 + i * a1) / 5; pal[6] = 0; pal[7] = 255 }
        var bits = 0L
        for (k in 0 until 6) bits = bits or ((d[p + 2 + k].toLong() and 0xFF) shl (8 * k))
        return IntArray(16) { i -> pal[((bits shr (3 * i)) and 7).toInt()] }
    }
}

// ---------------------------------------------------------------- OpenEXR

internal class ExrReader(private val d: ByteArray) {
    private class Channel(val name: String, val type: Int) { val bytes get() = if (type == 1) 2 else 4 }

    private fun i32(o: Int): Int = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or ((d[o + 2].toInt() and 0xFF) shl 16) or ((d[o + 3].toInt() and 0xFF) shl 24)
    private fun i64(o: Int): Long = (i32(o).toLong() and 0xFFFFFFFFL) or (i32(o + 4).toLong() shl 32)

    fun read(): DecodedPixels {
        require(d.size > 8 && i32(0) == 20000630) { "Not an OpenEXR file" }
        val flags = i32(4)
        require(flags and 0x800 == 0 && flags and 0x1000 == 0) { "Multi-part and deep EXR files aren't supported" }
        val tiled = flags and 0x200 != 0
        var p = 8
        val channels = ArrayList<Channel>()
        var compression = 0; var xMin = 0; var yMin = 0; var xMax = -1; var yMax = -1
        var tileW = 0; var tileH = 0
        while (true) {
            val nameEnd = indexOfZero(p); val name = String(d, p, nameEnd - p, Charsets.ISO_8859_1); p = nameEnd + 1
            if (name.isEmpty()) break
            val typeEnd = indexOfZero(p); val type = String(d, p, typeEnd - p, Charsets.ISO_8859_1); p = typeEnd + 1
            val size = i32(p); p += 4
            when {
                name == "channels" && type == "chlist" -> {
                    var q = p
                    while (d[q] != 0.toByte()) {
                        val e = indexOfZero(q); val cn = String(d, q, e - q, Charsets.ISO_8859_1); q = e + 1
                        channels += Channel(cn, i32(q)); q += 16
                    }
                }
                name == "compression" -> compression = d[p].toInt() and 0xFF
                name == "dataWindow" -> { xMin = i32(p); yMin = i32(p + 4); xMax = i32(p + 8); yMax = i32(p + 12) }
                name == "tiles" -> { tileW = i32(p); tileH = i32(p + 4) }
            }
            p += size
        }
        val width = xMax - xMin + 1; val height = yMax - yMin + 1
        ExoticImages.checkSize(width, height)
        require(channels.isNotEmpty()) { "EXR has no channels" }
        require(compression in setOf(0, 1, 2, 3, 4, 5)) { "EXR compression $compression isn't supported" }

        val pick = pickChannels(channels)
        val planes = Array(channels.size) { if (it in pick.values) FloatArray(width * height) else null }

        if (!tiled) {
            val lines = when (compression) { 0, 1, 2 -> 1; 3, 5 -> 16; else -> 32 }
            val chunks = (height + lines - 1) / lines
            for (c in 0 until chunks) {
                val off = i64(p + c * 8).toInt()
                if (off <= 0 || off + 8 > d.size) continue
                val y0 = i32(off) - yMin; val size = i32(off + 4)
                val ny = minOf(lines, height - y0); if (ny <= 0) continue
                val raw = uncompress(compression, off + 8, size, width, ny, channels)
                scatter(raw, channels, planes, 0, y0, width, ny, width, height)
            }
        } else {
            require(tileW > 0 && tileH > 0) { "EXR tile description missing" }
            val tx = (width + tileW - 1) / tileW; val ty = (height + tileH - 1) / tileH
            for (t in 0 until tx * ty) {
                val off = i64(p + t * 8).toInt()
                if (off <= 0 || off + 20 > d.size) continue
                val cx = i32(off); val cy = i32(off + 4); val lx = i32(off + 8); val ly = i32(off + 12); val size = i32(off + 16)
                if (lx != 0 || ly != 0) continue
                val x0 = cx * tileW; val y0 = cy * tileH
                val nx = minOf(tileW, width - x0); val ny = minOf(tileH, height - y0)
                if (nx <= 0 || ny <= 0) continue
                val raw = uncompress(compression, off + 20, size, nx, ny, channels)
                scatter(raw, channels, planes, x0, y0, nx, ny, width, height)
            }
        }
        val r = pick["R"]?.let { planes[it] }; val g = pick["G"]?.let { planes[it] }; val b = pick["B"]?.let { planes[it] }
        val y = pick["Y"]?.let { planes[it] }; val a = pick["A"]?.let { planes[it] }
        val red = r ?: y ?: g ?: b ?: planes.firstNotNullOf { it }
        val green = g ?: y ?: red; val blue = b ?: y ?: red
        return DecodedPixels(ExoticImages.toneMap(red, green, blue, a, width, height), width, height)
    }

    private fun pickChannels(channels: List<Channel>): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (key in listOf("R", "G", "B", "A", "Y")) {
            val exact = channels.indexOfFirst { it.name == key || it.name.equals(key, true) }
            val layered = channels.indexOfFirst { it.name.endsWith(".$key") }
            val idx = if (exact >= 0) exact else layered
            if (idx >= 0) out[key] = idx
        }
        if (out.isEmpty()) out["Y"] = 0
        return out
    }

    /** Raw block layout: for each line, for each channel, nx samples (little endian). */
    private fun scatter(raw: ByteArray, channels: List<Channel>, planes: Array<FloatArray?>, x0: Int, y0: Int, w: Int, ny: Int, width: Int, height: Int) {
        var q = 0
        for (line in 0 until ny) {
            val y = y0 + line
            for ((ci, ch) in channels.withIndex()) {
                val plane = planes[ci]
                for (x in 0 until w) {
                    if (q + ch.bytes > raw.size) return
                    if (plane != null && y in 0 until height && x0 + x < width) {
                        val v = when (ch.type) {
                            1 -> ExoticImages.halfToFloat((raw[q].toInt() and 0xFF) or ((raw[q + 1].toInt() and 0xFF) shl 8))
                            2 -> Float.fromBits(le32(raw, q))
                            else -> (le32(raw, q).toLong() and 0xFFFFFFFFL).toFloat() / 0xFFFFFFFFL.toFloat()
                        }
                        plane[y * width + x0 + x] = v
                    }
                    q += ch.bytes
                }
            }
        }
    }

    private fun le32(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun uncompress(compression: Int, off: Int, size: Int, nx: Int, ny: Int, channels: List<Channel>): ByteArray {
        val expected = nx * ny * channels.sumOf { it.bytes }
        val end = minOf(d.size, off + size)
        if (size >= expected || compression == 0) return d.copyOfRange(off, minOf(end, off + expected))
        return when (compression) {
            1 -> predictInterleave(rle(off, end, expected))
            2, 3 -> predictInterleave(ExoticImages.inflate(d, off, end - off, expected))
            4 -> Piz(d, off, end, nx, ny, channels.map { it.bytes / 2 }).decode()
            5 -> pxr24(ExoticImages.inflate(d, off, end - off, expected), nx, ny, channels)
            else -> error("unsupported")
        }
    }

    private fun rle(off: Int, end: Int, expected: Int): ByteArray {
        val out = ByteArrayOutputStream(expected); var i = off
        while (i < end && out.size() < expected) {
            val n = d[i++].toInt()
            if (n < 0) { val len = minOf(-n, end - i); out.write(d, i, len); i += len }
            else if (i < end) { val b = d[i++].toInt(); repeat(n + 1) { out.write(b) } }
        }
        return out.toByteArray()
    }

    private fun predictInterleave(t: ByteArray): ByteArray {
        for (i in 1 until t.size) t[i] = (t[i - 1] + t[i] - 128).toByte()
        val out = ByteArray(t.size); val half = (t.size + 1) / 2
        var a = 0; var b = half; var o = 0
        while (o < t.size) { out[o++] = t[a++]; if (o < t.size) out[o++] = t[b++] }
        return out
    }

    private fun pxr24(t: ByteArray, nx: Int, ny: Int, channels: List<Channel>): ByteArray {
        val out = ByteArray(nx * ny * channels.sumOf { it.bytes }); var o = 0; var q = 0
        for (y in 0 until ny) for (ch in channels) {
            when (ch.type) {
                0 -> { var pix = 0; val p0 = q; val p1 = p0 + nx; val p2 = p1 + nx; val p3 = p2 + nx; q = p3 + nx
                    for (x in 0 until nx) {
                        val diff = ((t.getOrElse(p0 + x) { 0 }.toInt() and 0xFF) shl 24) or ((t.getOrElse(p1 + x) { 0 }.toInt() and 0xFF) shl 16) or ((t.getOrElse(p2 + x) { 0 }.toInt() and 0xFF) shl 8) or (t.getOrElse(p3 + x) { 0 }.toInt() and 0xFF)
                        pix += diff; for (k in 0 until 4) out[o++] = (pix shr (8 * k)).toByte()
                    } }
                1 -> { var pix = 0; val p0 = q; val p1 = p0 + nx; q = p1 + nx
                    for (x in 0 until nx) {
                        val diff = ((t.getOrElse(p0 + x) { 0 }.toInt() and 0xFF) shl 8) or (t.getOrElse(p1 + x) { 0 }.toInt() and 0xFF)
                        pix = (pix + diff) and 0xFFFF; out[o++] = pix.toByte(); out[o++] = (pix shr 8).toByte()
                    } }
                else -> { var pix = 0; val p0 = q; val p1 = p0 + nx; val p2 = p1 + nx; q = p2 + nx
                    for (x in 0 until nx) {
                        val diff = ((t.getOrElse(p0 + x) { 0 }.toInt() and 0xFF) shl 24) or ((t.getOrElse(p1 + x) { 0 }.toInt() and 0xFF) shl 16) or ((t.getOrElse(p2 + x) { 0 }.toInt() and 0xFF) shl 8)
                        pix += diff; for (k in 0 until 4) out[o++] = (pix shr (8 * k)).toByte()
                    } }
            }
        }
        return out
    }

    private fun indexOfZero(from: Int): Int { var i = from; while (i < d.size && d[i] != 0.toByte()) i++; require(i < d.size) { "Truncated EXR header" }; return i }
}

/** OpenEXR PIZ: Huffman-coded, wavelet-transformed 16-bit words. Port of the reference decoder. */
private class Piz(private val d: ByteArray, private val off: Int, private val end: Int, private val nx: Int, private val ny: Int, private val words: List<Int>) {
    private fun u16(o: Int) = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8)
    private fun i32(o: Int) = (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) or ((d[o + 2].toInt() and 0xFF) shl 16) or ((d[o + 3].toInt() and 0xFF) shl 24)

    fun decode(): ByteArray {
        val bitmap = ByteArray(8192)
        var p = off
        val minNz = u16(p); val maxNz = u16(p + 2); p += 4
        if (minNz <= maxNz) { System.arraycopy(d, p, bitmap, minNz, maxNz - minNz + 1); p += maxNz - minNz + 1 }
        val lut = IntArray(65536)
        val maxValue = reverseLut(bitmap, lut)
        val length = i32(p); p += 4
        val total = words.sum() * nx * ny
        val buf = IntArray(total)
        Huffman(d, p, minOf(length, end - p), buf).decode()
        var start = 0
        for (w in words) {
            for (j in 0 until w) wav2Decode(buf, start + j, nx, w, ny, nx * w, maxValue)
            start += nx * ny * w
        }
        for (i in buf.indices) buf[i] = lut[buf[i] and 0xFFFF]
        val out = ByteArray(total * 2); var o = 0
        val cursors = IntArray(words.size); var acc = 0
        for ((i, w) in words.withIndex()) { cursors[i] = acc; acc += nx * ny * w }
        for (y in 0 until ny) for ((i, w) in words.withIndex()) {
            val n = nx * w
            for (k in 0 until n) { val v = buf[cursors[i] + k]; out[o++] = v.toByte(); out[o++] = (v shr 8).toByte() }
            cursors[i] += n
        }
        return out
    }

    private fun reverseLut(bitmap: ByteArray, lut: IntArray): Int {
        var k = 0
        for (i in 0 until 65536) if (i == 0 || (bitmap[i shr 3].toInt() and (1 shl (i and 7))) != 0) lut[k++] = i
        val n = k - 1
        while (k < 65536) lut[k++] = 0
        return n
    }

    private fun wav2Decode(b: IntArray, base: Int, nx: Int, ox: Int, ny: Int, oy: Int, mx: Int) {
        val w14 = mx < (1 shl 14)
        val n = if (nx > ny) ny else nx
        var p = 1
        while (p <= n) p = p shl 1
        p = p shr 1
        var p2 = p
        p = p shr 1
        val t = IntArray(2)
        while (p >= 1) {
            var py = base
            val ey = base + oy * (ny - p2)
            val oy1 = oy * p; val oy2 = oy * p2; val ox1 = ox * p; val ox2 = ox * p2
            while (py <= ey) {
                var px = py
                val ex = py + ox * (nx - p2)
                while (px <= ex) {
                    val p01 = px + ox1; val p10 = px + oy1; val p11 = p10 + ox1
                    dec(w14, b[px], b[p10], t); val i00 = t[0]; val i10 = t[1]
                    dec(w14, b[p01], b[p11], t); val i01 = t[0]; val i11 = t[1]
                    dec(w14, i00, i01, t); b[px] = t[0]; b[p01] = t[1]
                    dec(w14, i10, i11, t); b[p10] = t[0]; b[p11] = t[1]
                    px += ox2
                }
                if (nx and p != 0) {
                    val p10 = px + oy1
                    dec(w14, b[px], b[p10], t); b[p10] = t[1]; b[px] = t[0]
                }
                py += oy2
            }
            if (ny and p != 0) {
                var px = py
                val ex = py + ox * (nx - p2)
                while (px <= ex) {
                    val p01 = px + ox1
                    dec(w14, b[px], b[p01], t); b[p01] = t[1]; b[px] = t[0]
                    px += ox2
                }
            }
            p2 = p
            p = p shr 1
        }
    }

    private fun dec(w14: Boolean, l: Int, h: Int, out: IntArray) {
        if (w14) {
            val ls = l.toShort().toInt(); val hs = h.toShort().toInt()
            val ai = ls + (hs and 1) + (hs shr 1)
            out[0] = ai and 0xFFFF; out[1] = (ai - hs) and 0xFFFF
        } else {
            val m = l and 0xFFFF; val dd = h and 0xFFFF
            val bb = (m - (dd shr 1)) and 0xFFFF
            val aa = (dd + bb - 0x8000) and 0xFFFF
            out[0] = aa; out[1] = bb
        }
    }
}

private class Huffman(private val d: ByteArray, private val off: Int, private val len: Int, private val out: IntArray) {
    private companion object {
        const val ENCSIZE = 65537; const val DECBITS = 14; const val DECSIZE = 1 shl DECBITS; const val DECMASK = DECSIZE - 1
        const val SHORT_ZEROCODE_RUN = 59; const val LONG_ZEROCODE_RUN = 63; const val SHORTEST_LONG_RUN = 2 + LONG_ZEROCODE_RUN - SHORT_ZEROCODE_RUN
    }

    private fun u32(o: Int) = (d[o].toLong() and 0xFF) or ((d[o + 1].toLong() and 0xFF) shl 8) or ((d[o + 2].toLong() and 0xFF) shl 16) or ((d[o + 3].toLong() and 0xFF) shl 24)

    private var c = 0L; private var lc = 0; private var p = 0

    private fun getBits(n: Int): Long {
        while (lc < n) { c = (c shl 8) or (d[p++].toLong() and 0xFF); lc += 8 }
        lc -= n
        return (c shr lc) and ((1L shl n) - 1)
    }

    fun decode() {
        if (out.isEmpty()) return
        val im = u32(off).toInt(); val iM = u32(off + 4).toInt(); val nBits = u32(off + 12).toInt()
        require(im in 0 until ENCSIZE && iM in 0 until ENCSIZE) { "Bad PIZ table" }
        val hcode = LongArray(ENCSIZE)
        p = off + 20; c = 0; lc = 0
        var i = im
        while (i <= iM) {
            val l = getBits(6)
            hcode[i] = l
            if (l == LONG_ZEROCODE_RUN.toLong()) {
                var zerun = getBits(8).toInt() + SHORTEST_LONG_RUN
                require(i + zerun <= iM + 1) { "Bad PIZ table" }
                while (zerun-- > 0) hcode[i++] = 0
                i--
            } else if (l >= SHORT_ZEROCODE_RUN) {
                var zerun = (l - SHORT_ZEROCODE_RUN + 2).toInt()
                require(i + zerun <= iM + 1) { "Bad PIZ table" }
                while (zerun-- > 0) hcode[i++] = 0
                i--
            }
            i++
        }
        canonical(hcode)
        val decLen = IntArray(DECSIZE); val decLit = IntArray(DECSIZE); val decP = arrayOfNulls<IntArray>(DECSIZE)
        for (k in im..iM) {
            val code = hcode[k] shr 6; val l = (hcode[k] and 63).toInt()
            require(code shr l == 0L) { "Bad PIZ code" }
            if (l > DECBITS) {
                val idx = (code shr (l - DECBITS)).toInt()
                require(decLen[idx] == 0) { "Bad PIZ code" }
                decLit[idx]++
                decP[idx] = (decP[idx] ?: IntArray(0)) + k
            } else if (l > 0) {
                var idx = (code shl (DECBITS - l)).toInt()
                for (n in (1 shl (DECBITS - l)) downTo 1) {
                    require(decLen[idx] == 0 && decP[idx] == null) { "Bad PIZ code" }
                    decLen[idx] = l; decLit[idx] = k; idx++
                }
            }
        }
        // decode
        c = 0; lc = 0
        val ie = p + (nBits + 7) / 8
        require(ie <= d.size) { "Truncated PIZ data" }
        var o = 0
        fun put(po: Int) {
            if (po == iM) {
                if (lc < 8) { c = (c shl 8) or (d[p++].toLong() and 0xFF); lc += 8 }
                lc -= 8
                val cs = ((c shr lc) and 0xFF).toInt()
                require(o + cs <= out.size && o > 0) { "Bad PIZ run" }
                val s = out[o - 1]
                repeat(cs) { out[o++] = s }
            } else {
                require(o < out.size) { "PIZ overrun" }
                out[o++] = po
            }
        }
        while (p < ie) {
            c = (c shl 8) or (d[p++].toLong() and 0xFF); lc += 8
            while (lc >= DECBITS) {
                val idx = ((c shr (lc - DECBITS)) and DECMASK.toLong()).toInt()
                if (decLen[idx] != 0) { lc -= decLen[idx]; put(decLit[idx]) }
                else {
                    val list = decP[idx] ?: error("Bad PIZ data")
                    var j = 0
                    while (j < decLit[idx]) {
                        val k = list[j]
                        val l = (hcode[k] and 63).toInt()
                        while (lc < l && p < ie) { c = (c shl 8) or (d[p++].toLong() and 0xFF); lc += 8 }
                        if (lc >= l && (hcode[k] shr 6) == ((c shr (lc - l)) and ((1L shl l) - 1))) { lc -= l; put(k); break }
                        j++
                    }
                    require(j < decLit[idx]) { "Bad PIZ data" }
                }
            }
        }
        val skip = (8 - nBits) and 7
        c = c shr skip; lc -= skip
        while (lc > 0) {
            val idx = ((c shl (DECBITS - lc)) and DECMASK.toLong()).toInt()
            require(decLen[idx] != 0) { "Bad PIZ tail" }
            lc -= decLen[idx]; put(decLit[idx])
        }
    }

    private fun canonical(hcode: LongArray) {
        val n = LongArray(59)
        for (v in hcode) n[v.toInt()]++
        var cc = 0L
        for (i in 58 downTo 1) { val nc = (cc + n[i]) shr 1; n[i] = cc; cc = nc }
        for (i in hcode.indices) { val l = hcode[i].toInt(); if (l > 0) hcode[i] = l.toLong() or (n[l]++ shl 6) }
    }
}

// ---------------------------------------------------------------- FITS

internal class FitsReader(private val d: ByteArray) {
    fun read(): DecodedPixels {
        var hdu = 0
        while (hdu + 2880 <= d.size) {
            val cards = HashMap<String, String>()
            var p = hdu
            var ended = false
            while (!ended && p + 80 <= d.size) {
                val card = String(d, p, 80, Charsets.ISO_8859_1)
                val key = card.substring(0, 8).trim()
                if (key == "END") ended = true
                else if (card.length > 9 && card[8] == '=') cards[key] = card.substring(10).substringBefore('/').trim().trim('\'').trim()
                p += 80
            }
            val dataStart = ((p - hdu + 2879) / 2880) * 2880 + hdu
            val bitpix = cards["BITPIX"]?.toIntOrNull() ?: 8
            val naxis = cards["NAXIS"]?.toIntOrNull() ?: 0
            val dims = (1..naxis).map { cards["NAXIS$it"]?.toLongOrNull() ?: 0L }
            val count = if (naxis == 0) 0L else dims.fold(1L) { a, b -> a * b }
            val bytes = (kotlin.math.abs(bitpix) / 8) * (count + (cards["PCOUNT"]?.toLongOrNull() ?: 0L)) * (cards["GCOUNT"]?.toLongOrNull() ?: 1L)
            if (naxis >= 2 && dims[0] > 0 && dims[1] > 0 && cards["XTENSION"].let { it == null || it.startsWith("IMAGE") }) {
                return image(dataStart, bitpix, dims[0].toInt(), dims[1].toInt(), if (naxis >= 3) dims[2].toInt() else 1,
                    cards["BZERO"]?.toDoubleOrNull() ?: 0.0, cards["BSCALE"]?.toDoubleOrNull() ?: 1.0)
            }
            hdu = dataStart + (((bytes + 2879) / 2880) * 2880).toInt()
        }
        error("FITS file has no image")
    }

    private fun image(start: Int, bitpix: Int, w: Int, h: Int, depth: Int, bzero: Double, bscale: Double): DecodedPixels {
        ExoticImages.checkSize(w, h)
        val bpp = kotlin.math.abs(bitpix) / 8
        val planes = if (depth >= 3) 3 else 1
        val n = w * h
        val buf = java.nio.ByteBuffer.wrap(d).order(java.nio.ByteOrder.BIG_ENDIAN)
        fun value(i: Int): Double {
            val o = start + i * bpp
            if (o + bpp > d.size) return Double.NaN
            val raw = when (bitpix) {
                8 -> (d[o].toInt() and 0xFF).toDouble()
                16 -> buf.getShort(o).toDouble()
                32 -> buf.getInt(o).toDouble()
                64 -> buf.getLong(o).toDouble()
                -32 -> buf.getFloat(o).toDouble()
                -64 -> buf.getDouble(o)
                else -> Double.NaN
            }
            return bzero + bscale * raw
        }
        val vals = Array(planes) { pl -> FloatArray(n) { value(pl * n + it).toFloat() } }
        val sample = ArrayList<Float>()
        val step = maxOf(1, n * planes / 200_000)
        for (pl in 0 until planes) { var i = 0; while (i < n) { val v = vals[pl][i]; if (v.isFinite()) sample += v; i += step } }
        sample.sort()
        val lo = if (sample.isEmpty()) 0f else sample[(sample.size * 0.0025).toInt()]
        val hi = if (sample.isEmpty()) 1f else sample[((sample.size - 1) * 0.9975).toInt()]
        val range = (hi - lo).takeIf { it > 0f } ?: 1f
        fun byte(v: Float) = if (!v.isFinite()) 0 else (((v - lo) / range).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        val out = IntArray(n)
        for (y in 0 until h) for (x in 0 until w) {
            val src = y * w + x
            val dst = (h - 1 - y) * w + x // FITS rows start at the bottom
            val r = byte(vals[0][src]); val g = if (planes == 3) byte(vals[1][src]) else r; val b = if (planes == 3) byte(vals[2][src]) else r
            out[dst] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return DecodedPixels(out, w, h)
    }
}

// ---------------------------------------------------------------- Radiance HDR

internal class RadianceReader(private val d: ByteArray) {
    fun read(): DecodedPixels {
        var p = 0
        fun line(): String { val s = p; while (p < d.size && d[p] != '\n'.code.toByte()) p++; val l = String(d, s, p - s, Charsets.ISO_8859_1); p++; return l }
        var xyz = false
        while (p < d.size) {
            val l = line()
            if (l.isBlank()) break
            if (l.startsWith("FORMAT=")) xyz = l.contains("xyze")
        }
        val res = line().trim().split(Regex("\\s+"))
        require(res.size == 4) { "Bad HDR resolution line" }
        val h = res[1].toInt(); val w = res[3].toInt()
        val flipY = res[0] == "+Y"; val flipX = res[2] == "-X"
        ExoticImages.checkSize(w, h)
        val r = FloatArray(w * h); val g = FloatArray(w * h); val b = FloatArray(w * h)
        val scan = ByteArray(w * 4)
        for (y in 0 until h) {
            if (p + 4 > d.size) break
            if (w in 8..0x7FFF && d[p] == 2.toByte() && d[p + 1] == 2.toByte() && (d[p + 2].toInt() and 0x80) == 0) {
                p += 4
                for (c in 0 until 4) {
                    var x = 0
                    while (x < w && p < d.size) {
                        var count = d[p++].toInt() and 0xFF
                        if (count > 128) {
                            count -= 128; val v = d.getOrElse(p++) { 0 }
                            repeat(minOf(count, w - x)) { scan[(x++) * 4 + c] = v }
                        } else {
                            repeat(minOf(count, w - x)) { scan[(x++) * 4 + c] = d.getOrElse(p++) { 0 } }
                        }
                    }
                }
            } else {
                var x = 0; var shift = 0
                while (x < w && p + 4 <= d.size) {
                    if (d[p] == 1.toByte() && d[p + 1] == 1.toByte() && d[p + 2] == 1.toByte() && x > 0) {
                        val count = (d[p + 3].toInt() and 0xFF) shl shift
                        repeat(minOf(count, w - x)) { System.arraycopy(scan, (x - 1) * 4, scan, x * 4, 4); x++ }
                        shift += 8
                    } else {
                        System.arraycopy(d, p, scan, x * 4, 4); x++; shift = 0
                    }
                    p += 4
                }
            }
            val row = if (flipY) h - 1 - y else y
            for (x in 0 until w) {
                val e = scan[x * 4 + 3].toInt() and 0xFF
                val col = if (flipX) w - 1 - x else x
                val i = row * w + col
                if (e == 0) continue
                val f = Math.scalb(1.0f, e - 136)
                var rr = ((scan[x * 4].toInt() and 0xFF) + 0.5f) * f
                var gg = ((scan[x * 4 + 1].toInt() and 0xFF) + 0.5f) * f
                var bb = ((scan[x * 4 + 2].toInt() and 0xFF) + 0.5f) * f
                if (xyz) {
                    val X = rr; val Y = gg; val Z = bb
                    rr = 3.2404542f * X - 1.5371385f * Y - 0.4985314f * Z
                    gg = -0.9692660f * X + 1.8760108f * Y + 0.0415560f * Z
                    bb = 0.0556434f * X - 0.2040259f * Y + 1.0572252f * Z
                }
                r[i] = rr; g[i] = gg; b[i] = bb
            }
        }
        return DecodedPixels(ExoticImages.toneMap(r, g, b, null, w, h), w, h)
    }
}

// ---------------------------------------------------------------- XBM

internal class XbmReader(private val d: ByteArray) {
    fun read(): DecodedPixels {
        val text = String(d, Charsets.ISO_8859_1)
        val w = Regex("_width\\s+(\\d+)").find(text)?.groupValues?.get(1)?.toInt() ?: error("XBM width missing")
        val h = Regex("_height\\s+(\\d+)").find(text)?.groupValues?.get(1)?.toInt() ?: error("XBM height missing")
        ExoticImages.checkSize(w, h)
        val brace = text.indexOf('{'); require(brace >= 0) { "XBM data missing" }
        val decl = text.substring(0, brace)
        val wide = Regex("\\bshort\\b").containsMatchIn(decl)
        val values = Regex("0[xX][0-9a-fA-F]+|\\d+").findAll(text.substring(brace)).map {
            val t = it.value
            if (t.startsWith("0x") || t.startsWith("0X")) t.substring(2).toInt(16) else t.toInt()
        }.toList()
        val unit = if (wide) 16 else 8
        val perRow = (w + unit - 1) / unit
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val v = values.getOrElse(y * perRow + x / unit) { 0 }
            val on = (v shr (x % unit)) and 1 == 1
            out[y * w + x] = if (on) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return DecodedPixels(out, w, h)
    }
}

// ---------------------------------------------------------------- TIFF-based RAW previews

/**
 * Finds the best embedded preview in a TIFF-structured RAW file (ERF, NEF, DCR, KDC, MOS, 3FR …):
 * either a JPEG (returned as a byte range) or an uncompressed 8-bit RGB thumbnail.
 */
internal class RawTiffPreview(private val d: ByteArray) {
    sealed interface Preview { val pixels: Long }
    class Jpeg(val offset: Int, val length: Int, override val pixels: Long) : Preview
    class Rgb(val image: DecodedPixels) : Preview { override val pixels: Long get() = image.width.toLong() * image.height }

    private val little = d.size > 1 && d[0] == 0x49.toByte()
    private fun u16(o: Int): Int = if (little) (d[o].toInt() and 0xFF) or ((d[o + 1].toInt() and 0xFF) shl 8) else ((d[o].toInt() and 0xFF) shl 8) or (d[o + 1].toInt() and 0xFF)
    private fun u32(o: Int): Long = if (little) u16(o).toLong() or (u16(o + 2).toLong() shl 16) else (u16(o).toLong() shl 16) or u16(o + 2).toLong()

    fun best(): Preview? {
        if (d.size < 8) return null
        val magic = u16(2)
        if (magic != 42 && magic != 0x4F52 && magic != 0x5352 && magic != 0x55) return null
        val found = ArrayList<Preview>()
        val seen = HashSet<Int>()
        val queue = ArrayDeque<Int>()
        queue += u32(4).toInt()
        while (queue.isNotEmpty() && seen.size < 64) {
            val ifd = queue.removeFirst()
            if (ifd <= 0 || ifd + 2 > d.size || !seen.add(ifd)) continue
            val n = u16(ifd); if (n == 0 || ifd + 2 + n * 12 + 4 > d.size) continue
            val tags = HashMap<Int, List<Long>>()
            for (i in 0 until n) { val e = ifd + 2 + i * 12; runCatching { tags[u16(e)] = values(e) } }
            tags[330]?.forEach { queue += it.toInt() } // SubIFDs
            tags[34665]?.firstOrNull()?.let { queue += it.toInt() } // EXIF IFD
            queue += u32(ifd + 2 + n * 12).toInt() // next IFD
            val w = tags[256]?.firstOrNull() ?: 0L; val h = tags[257]?.firstOrNull() ?: 0L
            val jOff = tags[513]?.firstOrNull(); val jLen = tags[514]?.firstOrNull()
            if (jOff != null && jLen != null && isJpeg(jOff.toInt())) found += Jpeg(jOff.toInt(), jLen.toInt(), maxOf(w * h, jLen / 3))
            val compression = tags[259]?.firstOrNull()?.toInt() ?: 1
            val strips = tags[273]; val counts = tags[279]
            if ((compression == 6 || compression == 7) && strips?.size == 1 && counts?.size == 1 && isJpeg(strips[0].toInt())) {
                found += Jpeg(strips[0].toInt(), counts[0].toInt(), maxOf(w * h, counts[0] / 3))
            }
            val bits = tags[258]; val spp = tags[277]?.firstOrNull()?.toInt() ?: 1; val photometric = tags[262]?.firstOrNull()?.toInt() ?: -1
            if (compression == 1 && photometric == 2 && spp == 3 && bits?.all { it == 8L } == true && strips != null && w in 16..4096 && h in 16..4096) {
                rgb(w.toInt(), h.toInt(), strips, tags[278]?.firstOrNull()?.toInt() ?: h.toInt())?.let { found += Rgb(it) }
            }
        }
        return found.maxByOrNull { it.pixels }
    }

    private fun isJpeg(o: Int) = o > 0 && o + 3 < d.size && d[o] == 0xFF.toByte() && d[o + 1] == 0xD8.toByte() && d[o + 2] == 0xFF.toByte()

    private fun rgb(w: Int, h: Int, strips: List<Long>, rowsPerStrip: Int): DecodedPixels? {
        val out = IntArray(w * h)
        var y = 0
        for (s in strips) {
            var o = s.toInt()
            for (r in 0 until rowsPerStrip) {
                if (y >= h) break
                if (o + w * 3 > d.size) return null
                for (x in 0 until w) {
                    out[y * w + x] = (0xFF shl 24) or ((d[o].toInt() and 0xFF) shl 16) or ((d[o + 1].toInt() and 0xFF) shl 8) or (d[o + 2].toInt() and 0xFF)
                    o += 3
                }
                y++
            }
        }
        return if (y == 0) null else DecodedPixels(out, w, h)
    }

    private fun values(o: Int): List<Long> {
        val type = u16(o + 2); val count = u32(o + 4).toInt().coerceAtMost(4096)
        val size = when (type) { 1, 2, 6, 7 -> 1; 3, 8 -> 2; else -> 4 }
        val base = if (size * count <= 4) o + 8 else u32(o + 8).toInt()
        if (base < 0 || base + size * count > d.size) return emptyList()
        return List(count) { i -> when (size) { 1 -> (d[base + i].toInt() and 0xFF).toLong(); 2 -> u16(base + i * 2).toLong(); else -> u32(base + i * 4) } }
    }
}
