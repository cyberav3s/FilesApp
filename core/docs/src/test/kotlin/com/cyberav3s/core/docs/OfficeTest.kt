package com.cyberav3s.core.docs

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfficeTest {
    private fun zip(vararg parts: Pair<String, String>): File {
        val f = File.createTempFile("office", ".zip")
        ZipOutputStream(f.outputStream()).use { z -> parts.forEach { (n, c) -> z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() } }
        return f
    }

    @Test fun docxReadsHeadingsRunsAndTables() {
        val xml = """<w:document><w:body>
            <w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>Project brief</w:t></w:r></w:p>
            <w:p><w:r><w:rPr><w:b/></w:rPr><w:t>Bold</w:t></w:r><w:r><w:t xml:space="preserve"> and plain</w:t></w:r></w:p>
            <w:tbl><w:tr><w:tc><w:p><w:r><w:t>A</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>B</w:t></w:r></w:p></w:tc></w:tr></w:tbl>
            </w:body></w:document>"""
        val blocks = Ooxml.readDocx(zip("word/document.xml" to xml))
        val h = blocks[0] as DocBlock.Paragraph
        assertEquals(1, h.heading); assertEquals("Project brief", h.plain)
        val p = blocks[1] as DocBlock.Paragraph
        assertTrue(p.runs[0].bold && !p.runs[1].bold); assertEquals("Bold and plain", p.plain)
        assertEquals(listOf(listOf("A", "B")), (blocks[2] as DocBlock.Table).rows)
    }

    @Test fun xlsxResolvesSharedStringsAndColumns() {
        val shared = "<sst><si><t>Item</t></si><si><t>Design</t></si></sst>"
        val wb = """<workbook><sheets><sheet name="Budget" sheetId="1"/></sheets></workbook>"""
        val sheet = """<worksheet><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1"><v>42</v></c></row>
            <row r="2"><c r="A2" t="s"><v>1</v></c></row></sheetData></worksheet>"""
        val sheets = Ooxml.readXlsx(zip("xl/sharedStrings.xml" to shared, "xl/workbook.xml" to wb, "xl/worksheets/sheet1.xml" to sheet))
        assertEquals("Budget", sheets[0].name)
        assertEquals(listOf("Item", "", "42"), sheets[0].rows[0])
        assertEquals(listOf("Design", "", ""), sheets[0].rows[1])
    }

    @Test fun pptxReadsTitleBodyAndNotes() {
        val slide = """<p:sld><p:cSld><p:spTree>
            <p:sp><p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr><p:txBody><a:p><a:r><a:t>Files, rebuilt.</a:t></a:r></a:p></p:txBody></p:sp>
            <p:sp><p:txBody><a:p><a:r><a:t>Fast. Calm.</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
        val notes = """<p:notes><p:sp><p:txBody><a:p><a:r><a:t>Say hello</a:t></a:r></a:p></p:txBody></p:sp></p:notes>"""
        val s = Ooxml.readPptx(zip("ppt/slides/slide1.xml" to slide, "ppt/notesSlides/notesSlide1.xml" to notes)).single()
        assertEquals("Files, rebuilt.", s.title); assertEquals(listOf("Fast. Calm."), s.lines); assertEquals("Say hello", s.notes)
    }

    @Test fun epubSpineTitlesAndSafeExtraction() {
        val container = """<container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
        val opf = """<package><metadata><dc:title>The Quiet Shore</dc:title></metadata>
            <manifest><item id="c1" href="ch1.xhtml"/><item id="c2" href="ch2.xhtml"/><item id="n" href="toc.ncx"/></manifest>
            <spine toc="n"><itemref idref="c1"/><itemref idref="c2"/></spine></package>"""
        val ncx = """<ncx><navMap><navPoint><navLabel><text>Low tide</text></navLabel><content src="ch1.xhtml"/></navPoint></navMap></ncx>"""
        val f = zip("META-INF/container.xml" to container, "OEBPS/content.opf" to opf, "OEBPS/toc.ncx" to ncx, "OEBPS/ch1.xhtml" to "<p>a</p>", "OEBPS/ch2.xhtml" to "<p>b</p>", "../evil.txt" to "x")
        val cache = java.nio.file.Files.createTempDirectory("epub").toFile()
        val book = EpubReader.open(f, cache)
        assertEquals("The Quiet Shore", book.title)
        assertEquals(listOf("Low tide", "Chapter 2"), book.chapters.map { it.title })
        assertTrue(book.chapters[0].file.exists())
        assertTrue(!File(cache.parentFile, "evil.txt").exists())
    }
}
