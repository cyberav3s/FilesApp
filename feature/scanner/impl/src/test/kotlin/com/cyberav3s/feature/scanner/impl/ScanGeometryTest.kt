package com.cyberav3s.feature.scanner.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanGeometryTest {
    private val skewed = listOf(Pt(310f, 40f), Pt(20f, 400f), Pt(30f, 20f), Pt(300f, 420f))

    @Test fun `orders arbitrary corners`() {
        val q = Quad.ordered(skewed)
        assertEquals(Pt(30f, 20f), q.tl); assertEquals(Pt(310f, 40f), q.tr)
        assertEquals(Pt(300f, 420f), q.br); assertEquals(Pt(20f, 400f), q.bl)
        assertTrue(q.isConvex)
    }

    @Test fun `output size uses the longer opposite edges`() {
        val (w, h) = Quad.ordered(skewed).outputSize()
        assertEquals(281, w)
        assertEquals(380, h)
    }

    @Test fun `folded quad is not convex`() {
        val q = Quad(Pt(0f, 0f), Pt(100f, 0f), Pt(0f, 100f), Pt(100f, 100f))
        assertFalse(q.isConvex)
    }

    @Test fun `area and full frame`() {
        assertEquals(200f * 100f, Quad.full(200, 100).area, 0.01f)
    }

    @Test fun `rotating the image keeps the page in the same place`() {
        val q = Quad(Pt(0f, 0f), Pt(100f, 0f), Pt(100f, 100f), Pt(0f, 100f))
        val r = q.rotatedClockwise(h = 100)
        assertEquals(Quad(Pt(0f, 0f), Pt(100f, 0f), Pt(100f, 100f), Pt(0f, 100f)), r)
        val q2 = Quad(Pt(100f, 0f), Pt(200f, 0f), Pt(200f, 100f), Pt(100f, 100f))
        assertEquals(Quad(Pt(0f, 100f), Pt(100f, 100f), Pt(100f, 200f), Pt(0f, 200f)), q2.rotatedClockwise(h = 100))
    }

    @Test fun `steadiness tolerance`() {
        val a = Quad.full(1, 1)
        val b = a.scaled(1.01f)
        assertTrue(a.closeTo(b, diagonal = 1.414f, tolerance = 0.02f))
        assertFalse(a.closeTo(a.scaled(1.2f), diagonal = 1.414f, tolerance = 0.02f))
    }
}
