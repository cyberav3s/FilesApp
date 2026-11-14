package com.cyberav3s.feature.scanner.impl

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

data class Pt(val x: Float, val y: Float) {
    operator fun minus(o: Pt) = Pt(x - o.x, y - o.y)
    fun distanceTo(o: Pt) = hypot(x - o.x, y - o.y)
}

data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    val points: List<Pt> get() = listOf(tl, tr, br, bl)

    val area: Float get() {
        val p = points
        var s = 0f
        for (i in p.indices) { val a = p[i]; val b = p[(i + 1) % 4]; s += a.x * b.y - b.x * a.y }
        return abs(s) / 2f
    }

    val isConvex: Boolean get() {
        val p = points
        var sign = 0
        for (i in p.indices) {
            val a = p[i]; val b = p[(i + 1) % 4]; val c = p[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (cross == 0f) continue
            val s = if (cross > 0) 1 else -1
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return sign != 0
    }

    fun outputSize(): Pair<Int, Int> {
        val w = max(tl.distanceTo(tr), bl.distanceTo(br))
        val h = max(tl.distanceTo(bl), tr.distanceTo(br))
        return w.roundToInt().coerceAtLeast(1) to h.roundToInt().coerceAtLeast(1)
    }

    fun scaled(sx: Float, sy: Float = sx) = Quad(Pt(tl.x * sx, tl.y * sy), Pt(tr.x * sx, tr.y * sy), Pt(br.x * sx, br.y * sy), Pt(bl.x * sx, bl.y * sy))

    fun with(index: Int, p: Pt): Quad = when (index) { 0 -> copy(tl = p); 1 -> copy(tr = p); 2 -> copy(br = p); else -> copy(bl = p) }

    fun rotatedClockwise(h: Int): Quad {
        fun r(p: Pt) = Pt(h - p.y, p.x)
        return Quad(tl = r(bl), tr = r(tl), br = r(tr), bl = r(br))
    }

    fun clampedTo(w: Int, h: Int) = Quad(tl.clamp(w, h), tr.clamp(w, h), br.clamp(w, h), bl.clamp(w, h))

    fun closeTo(other: Quad, diagonal: Float, tolerance: Float = 0.02f): Boolean =
        points.zip(other.points).all { (a, b) -> a.distanceTo(b) <= diagonal * tolerance }

    companion object {
        fun full(w: Int, h: Int) = Quad(Pt(0f, 0f), Pt(w.toFloat(), 0f), Pt(w.toFloat(), h.toFloat()), Pt(0f, h.toFloat()))

        fun ordered(p: List<Pt>): Quad {
            require(p.size == 4)
            val tl = p.minBy { it.x + it.y }; val br = p.maxBy { it.x + it.y }
            val rest = p - setOf(tl, br)
            val (tr, bl) = if (rest.size == 2) rest.minBy { it.y - it.x } to rest.maxBy { it.y - it.x }
            else p.minBy { it.y - it.x } to p.maxBy { it.y - it.x }
            return Quad(tl, tr, br, bl)
        }
    }
}

private fun Pt.clamp(w: Int, h: Int) = Pt(x.coerceIn(0f, w.toFloat()), y.coerceIn(0f, h.toFloat()))
