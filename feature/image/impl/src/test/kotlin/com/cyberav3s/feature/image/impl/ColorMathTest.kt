package com.cyberav3s.feature.image.impl

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorMathTest {
    @Test fun neutralSlidersAndOriginalFilterAreIdentity() {
        assertArrayEquals(ColorMath.identity(), ColorMath.build(0.5f, 0.5f, 0.5f, EditFilter.Original), 1e-4f)
    }

    @Test fun zeroSaturationMakesRowsEqualLuminance() {
        val m = ColorMath.saturation(0f)
        assertArrayEquals(m.copyOfRange(0, 3), m.copyOfRange(5, 8), 1e-5f)
        assertEquals(0.213f + 0.715f + 0.072f, m[0] + m[1] + m[2], 1e-4f)
    }

    @Test fun concatAppliesFirstThenSecond() {
        val m = ColorMath.concat(ColorMath.brightness(10f), ColorMath.channels(2f, 2f, 2f))
        assertEquals(2f, m[0], 1e-5f)
        assertEquals(20f, m[4], 1e-5f)
    }

    @Test fun brighterSliderRaisesOffset() {
        assertEquals(40f, ColorMath.build(0.75f, 0.5f, 0.5f, EditFilter.Original)[4], 1e-3f)
    }
}
