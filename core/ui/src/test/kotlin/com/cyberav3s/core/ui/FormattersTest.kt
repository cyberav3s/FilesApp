package com.cyberav3s.core.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    private val en = Locale.US

    @Test fun formatsLikeTheDesign() {
        assertEquals("9MB", formatFileSize(9_000_000, en))
        assertEquals("3.35MB", formatFileSize(3_350_000, en))
        assertEquals("1.35GB", formatFileSize(1_350_000_000, en))
    }

    @Test fun smallValuesStayInBytes() {
        assertEquals("0B", formatFileSize(0, en))
        assertEquals("999B", formatFileSize(999, en))
    }

    @Test fun storageStyleHasSpaceAndOneDecimal() {
        assertEquals("84.2 GB", formatStorage(84_200_000_000, en))
        assertEquals("128 GB", formatStorage(128_000_000_000, en))
        assertEquals("43.8 GB", formatStorage(43_800_000_000, en))
    }

    @Test fun durationFormatsLikeThePlayers() {
        assertEquals("1:24", formatDuration(84_000))
        assertEquals("0:00", formatDuration(-5))
        assertEquals("2:03:20", formatDuration(7_400_000))
        assertEquals("0:42:10", formatDuration(2_530_000, forceHours = true))
    }
}
