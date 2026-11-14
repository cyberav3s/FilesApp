package com.cyberav3s.feature.scanner.impl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.roundToInt

enum class ScanFilter { Original, Auto, BlackWhite, Grayscale }

object ScanProcessor {
    @Volatile private var ready = false

    fun init(): Boolean {
        if (!ready) ready = runCatching { OpenCVLoader.initLocal() }.getOrDefault(false)
        return ready
    }

    fun detect(bitmap: Bitmap): Quad? {
        if (!init()) return null
        val rgba = Mat(); Utils.bitmapToMat(bitmap, rgba)
        val gray = Mat(); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        rgba.release()
        return try { detectGray(gray) } finally { gray.release() }
    }

    fun detectGray(gray: Mat): Quad? {
        if (!init()) return null
        val scale = 480.0 / max(gray.cols(), gray.rows())
        val small = Mat()
        if (scale < 1.0) Imgproc.resize(gray, small, Size(), scale, scale, Imgproc.INTER_AREA) else gray.copyTo(small)
        val s = if (scale < 1.0) scale else 1.0
        try {
            Imgproc.GaussianBlur(small, small, Size(5.0, 5.0), 0.0)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(9.0, 9.0))
            Imgproc.morphologyEx(small, small, Imgproc.MORPH_CLOSE, kernel)
            kernel.release()
            val edges = Mat(); Imgproc.Canny(small, edges, 40.0, 140.0)
            Imgproc.dilate(edges, edges, Mat())
            val contours = ArrayList<MatOfPoint>()
            Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            edges.release()
            val minArea = small.cols() * small.rows() * 0.15
            var best: Quad? = null; var bestArea = 0.0
            for (c in contours.sortedByDescending { Imgproc.contourArea(it) }.take(8)) {
                val c2f = MatOfPoint2f(*c.toArray())
                val peri = Imgproc.arcLength(c2f, true)
                val approx = MatOfPoint2f()
                Imgproc.approxPolyDP(c2f, approx, 0.02 * peri, true)
                val pts = approx.toArray()
                if (pts.size == 4) {
                    val area = Imgproc.contourArea(approx)
                    if (area > minArea && area > bestArea && Imgproc.isContourConvex(MatOfPoint(*pts))) {
                        best = Quad.ordered(pts.map { Pt((it.x / s).toFloat(), (it.y / s).toFloat()) }); bestArea = area
                    }
                }
                c2f.release(); approx.release()
            }
            contours.forEach { it.release() }
            return best
        } finally { small.release() }
    }

    fun warp(src: Bitmap, quad: Quad, maxSide: Int = 3508): Bitmap {
        if (!init()) return src
        var (w, h) = quad.outputSize()
        val k = maxSide.toFloat() / max(w, h); if (k < 1f) { w = (w * k).roundToInt(); h = (h * k).roundToInt() }
        val from = MatOfPoint2f(*quad.points.map { Point(it.x.toDouble(), it.y.toDouble()) }.toTypedArray())
        val to = MatOfPoint2f(Point(0.0, 0.0), Point(w.toDouble(), 0.0), Point(w.toDouble(), h.toDouble()), Point(0.0, h.toDouble()))
        val m = Imgproc.getPerspectiveTransform(from, to)
        val inMat = Mat(); Utils.bitmapToMat(src, inMat)
        val out = Mat()
        Imgproc.warpPerspective(inMat, out, m, Size(w.toDouble(), h.toDouble()), Imgproc.INTER_CUBIC, Core.BORDER_REPLICATE)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(out, bmp)
        listOf(from, to, m, inMat, out).forEach { it.release() }
        return bmp
    }

    fun filter(src: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.Original || !init()) return src
        val rgba = Mat(); Utils.bitmapToMat(src, rgba)
        val out = Mat()
        when (filter) {
            ScanFilter.Grayscale -> {
                Imgproc.cvtColor(rgba, out, Imgproc.COLOR_RGBA2GRAY)
                Imgproc.cvtColor(out, out, Imgproc.COLOR_GRAY2RGBA)
            }
            ScanFilter.BlackWhite -> {
                Imgproc.cvtColor(rgba, out, Imgproc.COLOR_RGBA2GRAY)
                val block = (max(out.cols(), out.rows()) / 40).let { if (it % 2 == 0) it + 1 else it }.coerceAtLeast(15)
                Imgproc.adaptiveThreshold(out, out, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C, Imgproc.THRESH_BINARY, block, 12.0)
                Imgproc.cvtColor(out, out, Imgproc.COLOR_GRAY2RGBA)
            }
            ScanFilter.Auto -> {
                val rgb = Mat(); Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
                val channels = ArrayList<Mat>(); Core.split(rgb, channels)
                val k = (max(rgb.cols(), rgb.rows()) / 30).let { if (it % 2 == 0) it + 1 else it }.coerceAtLeast(21)
                val fixed = channels.map { ch ->
                    val bg = Mat()
                    Imgproc.dilate(ch, bg, Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0)))
                    Imgproc.medianBlur(bg, bg, minOf(k, 255).let { if (it % 2 == 0) it - 1 else it })
                    val f = Mat()
                    Core.divide(ch, bg, f, 255.0, CvType.CV_8U)
                    Core.normalize(f, f, 0.0, 255.0, Core.NORM_MINMAX)
                    bg.release(); f
                }
                Core.merge(fixed, rgb)
                Imgproc.cvtColor(rgb, out, Imgproc.COLOR_RGB2RGBA)
                (channels + fixed + rgb).forEach { it.release() }
            }
            ScanFilter.Original -> Unit
        }
        val bmp = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(out, bmp)
        rgba.release(); out.release()
        return bmp
    }

    fun adjust(src: Bitmap, brightness: Float, contrast: Float): Bitmap {
        if (brightness == 0f && contrast == 1f) return src
        val t = 128f * (1f - contrast) + brightness * 255f
        val cm = ColorMatrix(floatArrayOf(contrast, 0f, 0f, 0f, t, 0f, contrast, 0f, 0f, t, 0f, 0f, contrast, 0f, t, 0f, 0f, 0f, 1f, 0f))
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
        return out
    }

    fun rotateClockwise(src: Bitmap): Bitmap {
        val m = android.graphics.Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun fit(src: Bitmap, maxSide: Int): Bitmap {
        val k = maxSide.toFloat() / max(src.width, src.height)
        return if (k >= 1f) src else Bitmap.createScaledBitmap(src, (src.width * k).roundToInt().coerceAtLeast(1), (src.height * k).roundToInt().coerceAtLeast(1), true)
    }
}
