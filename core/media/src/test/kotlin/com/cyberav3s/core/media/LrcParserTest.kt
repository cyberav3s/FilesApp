package com.cyberav3s.core.media

import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {
    @Test fun parsesTimestampsAndIgnoresMetadataTags() {
        val lines = LrcParser.parse("[ar:Someone]\n[00:12.50]Hold the line\n[01:02.5]Every light\n")
        assertEquals(listOf(12_500L, 62_500L), lines.map { it.timeMs })
        assertEquals("Hold the line", lines[0].text)
    }

    @Test fun supportsMultipleTimestampsPerLineAndSortsThem() {
        val lines = LrcParser.parse("[00:30.00][00:10.00]Chorus\n[00:20.00]Verse")
        assertEquals(listOf("Chorus", "Verse", "Chorus"), lines.map { it.text })
    }

    @Test fun currentIndexTracksPosition() {
        val lines = LrcParser.parse("[00:10.00]a\n[00:20.00]b\n[00:30.00]c")
        assertEquals(-1, LrcParser.currentIndex(lines, 5_000))
        assertEquals(0, LrcParser.currentIndex(lines, 10_000))
        assertEquals(1, LrcParser.currentIndex(lines, 25_000))
        assertEquals(2, LrcParser.currentIndex(lines, 99_000))
    }
}
