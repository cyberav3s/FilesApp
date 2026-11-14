package com.cyberav3s.core.docs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsersTest {
    @Test fun jsonParsesAndFlattensWithPaths() {
        val root = JsonParser.parse("""{"name":"files","scripts":{"build":"dart compile"},"tags":["a","b"]}""")
        val rows = JsonTree.flatten(root, setOf("$", "$.scripts"))
        assertEquals(listOf("$", "$.name", "$.scripts", "$.scripts.build", "$.tags"), rows.map { it.path })
        assertEquals("{3}", rows.first().summary)
        assertTrue("$.tags" in JsonTree.containerPaths(root))
    }

    @Test fun jsonErrorReportsLineAndColumn() {
        val e = runCatching { JsonParser.parse("{\n  \"a\": 1\n  \"b\": 2\n}") }.exceptionOrNull() as JsonParseException
        assertEquals(3, e.line)
        assertTrue(e.message!!.contains("Expected"))
    }

    @Test fun markdownBlocksAndInline() {
        val md = MarkdownParser.parse("# Files\n\nA **fast**, `calm` app.\n\n- one\n- two\n\n```sh\n\$ files --open\n```")
        assertTrue(md[0] is MdBlock.Heading && (md[0] as MdBlock.Heading).level == 1)
        val para = (md[1] as MdBlock.Paragraph).spans
        assertTrue(para.any { it.text == "fast" && it.bold })
        assertTrue(para.any { it.text == "calm" && it.code })
        assertEquals(2, md.count { it is MdBlock.Item })
        assertEquals("\$ files --open", (md.last() as MdBlock.Code).text)
    }

    @Test fun csvHandlesQuotesAndDelimiters() {
        val rows = CsvParser.parse("name,city\n\"Mehta, Aarav\",\"Jodh\"\"pur\"\r\nIsha,Jaipur\n")
        assertEquals(listOf("Mehta, Aarav", "Jodh\"pur"), rows[1])
        assertEquals(3, rows.size)
        assertEquals(';', CsvParser.detectDelimiter("a;b;c\n1;2;3"))
    }

    @Test fun binaryDetectionAndCharsets() {
        assertTrue(TextFile.looksBinary(byteArrayOf(1, 2, 0, 4)))
        assertFalse(TextFile.looksBinary("hello\nworld".toByteArray()))
        assertEquals("UTF-8", TextFile.detectCharset("héllo".toByteArray()).second)
        assertEquals("Windows-1252", TextFile.detectCharset(byteArrayOf(0x68, 0xE9.toByte(), 0x6C)).second)
    }
}
