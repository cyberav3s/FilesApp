package com.cyberav3s.feature.image.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropTest {
    @Test fun lockedRatioIsPreservedWhenResizingACorner() {
        val start = NCrop(0.25f, 0.25f, 0.75f, 0.75f)
        val out = resizeCorner(start, corner = 3, dx = 0.1f, dy = 0f, ratio = 1f, imgAspect = 4f / 3f)
        val pxW = (out.r - out.l) * 4000f; val pxH = (out.b - out.t) * 3000f
        assertEquals(1f, pxW / pxH, 0.02f)
    }

    @Test fun cropNeverLeavesTheImageOrCollapses() {
        val out = resizeCorner(NCrop(0f, 0f, 1f, 1f), corner = 0, dx = 5f, dy = 5f, ratio = null, imgAspect = 1.5f)
        assertTrue(out.l >= 0f && out.t >= 0f && out.r <= 1f && out.b <= 1f)
        assertTrue(out.r - out.l >= 0.099f && out.b - out.t >= 0.099f)
    }
}
