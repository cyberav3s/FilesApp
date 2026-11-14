package com.cyberav3s.feature.docs.impl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WrongPdfPasswordException : Exception()

class PageText(val text: String, val boxes: FloatArray) {
    fun left(i: Int) = boxes[i * 4]
    fun top(i: Int) = boxes[i * 4 + 1]
    fun right(i: Int) = boxes[i * 4 + 2]
    fun bottom(i: Int) = boxes[i * 4 + 3]
    fun hasBox(i: Int) = right(i) > left(i)

    fun indexAt(x: Float, y: Float): Int {
        var best = -1; var bestD = Float.MAX_VALUE
        for (i in text.indices) {
            if (!hasBox(i)) continue
            if (x in left(i)..right(i) && y in top(i)..bottom(i)) return i
            val cx = (left(i) + right(i)) / 2; val cy = (top(i) + bottom(i)) / 2
            val d = (cx - x) * (cx - x) + 4 * (cy - y) * (cy - y)
            if (d < bestD) { bestD = d; best = i }
        }
        return best
    }

    fun wordAt(i: Int): IntRange {
        if (i !in text.indices) return IntRange.EMPTY
        var a = i; var b = i
        while (a > 0 && !text[a - 1].isWhitespace()) a--
        while (b < text.lastIndex && !text[b + 1].isWhitespace()) b++
        return a..b
    }

    fun find(query: String): List<IntRange> {
        if (query.isBlank()) return emptyList()
        val out = ArrayList<IntRange>(); var from = 0
        while (true) {
            val at = text.indexOf(query, from, ignoreCase = true)
            if (at < 0) return out
            out += at until at + query.length; from = at + query.length
        }
    }

    companion object { val EMPTY = PageText("", FloatArray(0)) }
}

private class PositionStripper(private val pageW: Float, private val pageH: Float) : PDFTextStripper() {
    val sb = StringBuilder()
    val boxes = ArrayList<Float>()

    init { sortByPosition = true }

    private fun push(text: String, l: Float, t: Float, r: Float, b: Float) {
        sb.append(text)
        repeat(text.length) { boxes += l; boxes += t; boxes += r; boxes += b }
    }

    override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
        for (tp in textPositions) {
            val unicode = tp.unicode ?: continue
            val l = tp.xDirAdj / pageW; val r = (tp.xDirAdj + tp.widthDirAdj) / pageW
            val b = tp.yDirAdj / pageH; val t = (tp.yDirAdj - tp.heightDir * 1.25f) / pageH
            push(unicode, l, t.coerceAtLeast(0f), r, (b + tp.heightDir * 0.25f / pageH).coerceAtMost(1f))
        }
    }

    override fun writeWordSeparator() = push(" ", 0f, 0f, 0f, 0f)
    override fun writeLineSeparator() = push("\n", 0f, 0f, 0f, 0f)
}

class PdfSession private constructor(val file: File, private val ownedTemp: File?) : AutoCloseable {
    private val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(pfd)
    private val mutex = Mutex()
    val pageCount: Int = renderer.pageCount
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) { override fun sizeOf(key: String, v: Bitmap) = v.byteCount }
    private var texts: List<String>? = null
    private val layers = HashMap<Int, PageText>()
    private val textMutex = Mutex()
    private var doc: PDDocument? = null

    private val ratios = arrayOfNulls<Float>(pageCount)

    suspend fun pageRatio(index: Int): Float {
        ratios.getOrNull(index)?.let { return it }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            mutex.withLock {
                ratios[index] ?: renderer.openPage(index).use { page ->
                    (page.width.toFloat() / page.height.coerceAtLeast(1)).also { ratios[index] = it }
                }
            }
        }
    }

    suspend fun render(index: Int, widthPx: Int): Bitmap {
        val key = "$index@$widthPx"
        cache.get(key)?.let { return it }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            mutex.withLock {
                cache.get(key) ?: renderer.openPage(index).use { page ->
                    ratios[index] = page.width.toFloat() / page.height.coerceAtLeast(1)
                    var w = widthPx
                    var h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                    val area = w.toLong() * h
                    if (area > MAX_PIXELS) {
                        val scale = kotlin.math.sqrt(MAX_PIXELS.toDouble() / area)
                        w = (w * scale).toInt().coerceAtLeast(1); h = (h * scale).toInt().coerceAtLeast(1)
                    }
                    Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(key, it)
                    }
                }
            }
        }
    }

    suspend fun pageTexts(context: Context): List<String> = texts ?: (0 until pageCount).map { pageText(context, it).text }.also { texts = it }

    suspend fun pageText(context: Context, index: Int): PageText = textMutex.withLock {
        layers[index] ?: runCatching {
            val d = doc ?: run { PDFBoxResourceLoader.init(context.applicationContext); PDDocument.load(file).also { doc = it } }
            val page = d.getPage(index)
            val box = page.cropBox
            val stripper = PositionStripper(box.width, box.height).apply { startPage = index + 1; endPage = index + 1 }
            stripper.getText(d)
            PageText(stripper.sb.toString(), stripper.boxes.toFloatArray())
        }.getOrDefault(PageText.EMPTY).also { layers[index] = it }
    }

    override fun close() { runCatching { renderer.close() }; runCatching { pfd.close() }; runCatching { doc?.close() }; ownedTemp?.delete() }

    companion object {
        private const val MAX_PIXELS = 6_000_000L

        fun open(context: Context, file: File, password: String?): PdfSession {
            if (password == null) return PdfSession(file, null)
            PDFBoxResourceLoader.init(context.applicationContext)
            val tmp = File.createTempFile("unlocked", ".pdf", context.cacheDir)
            try {
                PDDocument.load(file, password).use { doc -> doc.isAllSecurityToBeRemoved = true; doc.save(tmp) }
            } catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) { tmp.delete(); throw WrongPdfPasswordException() }
            return PdfSession(tmp, tmp)
        }
    }
}
