package com.cyberav3s.core.docs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightTest {
    private fun kinds(line: String, spans: List<Span>) = spans.map { line.substring(it.start, it.end) to it.kind }

    @Test fun pythonKeywordsStringsAndComments() {
        val line = "def load(path):  # read it"
        val spans = SyntaxHighlighter.highlight(listOf(line), Languages.forFileName("a.py"))[0]
        val k = kinds(line, spans)
        assertTrue("def" to TokenKind.Keyword in k)
        assertTrue("load" to TokenKind.Function in k)
        assertTrue("# read it" to TokenKind.Comment in k)
    }

    @Test fun tripleQuotedStringSpansLines() {
        val lines = listOf("x = \"\"\"hello", "world", "end\"\"\" + y")
        val spans = SyntaxHighlighter.highlight(lines, Languages.forFileName("a.py"))
        assertEquals(TokenKind.String, spans[1].single().kind)
        assertEquals(TokenKind.String, spans[2].first().kind)
    }

    @Test fun blockCommentSpansLines() {
        val spans = SyntaxHighlighter.highlight(listOf("/* a", "b */ int x;"), Languages.forFileName("a.c"))
        assertEquals(TokenKind.Comment, spans[0].single().kind)
        assertEquals(TokenKind.Comment, spans[1].first().kind)
    }

    @Test fun cssColorsCarryTheirValue() {
        val spans = SyntaxHighlighter.highlight(listOf("  color: #2563eb;"), Languages.forFileName("a.css"))[0]
        val c = spans.single { it.kind == TokenKind.Color }
        assertEquals(0xFF2563EB.toInt(), c.argb)
    }

    @Test fun jsonKeysAreProperties() {
        val line = "  \"name\": \"files\","
        val k = kinds(line, SyntaxHighlighter.highlight(listOf(line), Languages.forFileName("p.json"))[0])
        assertTrue("\"name\"" to TokenKind.Property in k)
        assertTrue("\"files\"" to TokenKind.String in k)
    }

    @Test fun htmlTagsAndAttributes() {
        val line = "<a href=\"/x\">hi</a>"
        val k = kinds(line, SyntaxHighlighter.highlight(listOf(line), Languages.forFileName("i.html"))[0])
        assertTrue("a" to TokenKind.Tag in k)
        assertTrue("href" to TokenKind.Attribute in k)
    }

    @Test fun unknownLanguageIsPlain() {
        assertEquals(null, Languages.forFileName("notes.zzz"))
        assertNotNull(Languages.forFileName("main.go"))
    }
}
