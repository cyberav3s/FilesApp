package com.cyberav3s.feature.nearby.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferProtocolTest {
    @Test fun roundTrip() {
        val m = TransferManifest(files = listOf(TransferManifest.Entry(1, "a.jpg", 10), TransferManifest.Entry(2, "b.pdf", 20)))
        assertEquals(m, TransferManifest.decode(TransferManifest.encode(m)))
    }

    @Test fun pathTraversalIsStripped() {
        assertEquals("passwd", sanitizeFileName("../../etc/passwd"))
        assertEquals("evil.txt", sanitizeFileName("..\\..\\evil.txt"))
        assertEquals("hidden", sanitizeFileName(".hidden"))
        assertEquals("file", sanitizeFileName("../.."))
        assertEquals("ab.txt", sanitizeFileName("a\u0000b.txt"))
    }

    @Test fun longNamesKeepTheirExtension() {
        val n = sanitizeFileName("x".repeat(300) + ".jpeg")
        assertEquals(120, n.length)
        assert(n.endsWith(".jpeg"))
    }

    @Test fun rejectsGarbageAndAbuse() {
        assertNull(TransferManifest.decode("hello".toByteArray()))
        assertNull(TransferManifest.decode("""{"version":99,"files":[{"payloadId":1,"name":"a","sizeBytes":1}]}""".toByteArray()))
        assertNull(TransferManifest.decode("""{"version":1,"files":[]}""".toByteArray()))
        assertNull(TransferManifest.decode("""{"version":1,"files":[{"payloadId":1,"name":"a","sizeBytes":-5}]}""".toByteArray()))
        val many = TransferManifest(files = (1..501L).map { TransferManifest.Entry(it, "f$it", 1) })
        assertNull(TransferManifest.decode(TransferManifest.encode(many)))
    }

    @Test fun decodedNamesAreSanitised() {
        val m = TransferManifest.decode("""{"version":1,"files":[{"payloadId":7,"name":"../../x.apk","sizeBytes":3}]}""".toByteArray())!!
        assertEquals("x.apk", m.files.single().name)
    }
}
