package com.cyberav3s.core.docs

import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false)

sealed interface DocBlock {
    data class Paragraph(val runs: List<Run>, val heading: Int? = null, val bullet: Boolean = false) : DocBlock {
        val plain: String get() = runs.joinToString("") { it.text }
    }
    data class Table(val rows: List<List<String>>) : DocBlock
}

data class Sheet(val name: String, val rows: List<List<String>>, val truncated: Boolean)
data class Slide(val title: String, val lines: List<String>, val notes: String)

object Ooxml {
    private fun parse(ins: InputStream, h: DefaultHandler) {
        val f = SAXParserFactory.newInstance().apply { isNamespaceAware = false }
        f.newSAXParser().parse(ins, h)
    }
    private fun ZipFile.read(name: String, h: DefaultHandler): Boolean { val e = getEntry(name) ?: return false; getInputStream(e).use { parse(it, h) }; return true }

    fun readDocx(file: File): List<DocBlock> {
        val blocks = ArrayList<DocBlock>()
        ZipFile(file).use { zip ->
            zip.read("word/document.xml", object : DefaultHandler() {
                var runs = ArrayList<Run>(); var heading: Int? = null; var bullet = false
                var bold = false; var italic = false; var inT = false; val t = StringBuilder()
                var tableDepth = 0; var rows = ArrayList<List<String>>(); var cells = ArrayList<String>(); val cell = StringBuilder()

                override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                    when (q) {
                        "w:p" -> { runs = ArrayList(); heading = null; bullet = false }
                        "w:pStyle" -> a.getValue("w:val")?.let { v -> Regex("(?i)heading\\s*(\\d)").find(v)?.let { heading = it.groupValues[1].toInt() } ; if (v.equals("Title", true)) heading = 1 }
                        "w:numPr" -> bullet = true
                        "w:r" -> { bold = false; italic = false }
                        "w:b" -> bold = a.getValue("w:val").let { it == null || (it != "0" && it != "false") }
                        "w:i" -> italic = a.getValue("w:val").let { it == null || (it != "0" && it != "false") }
                        "w:t" -> { inT = true; t.setLength(0) }
                        "w:tab" -> runs += Run("\t", bold, italic)
                        "w:br" -> runs += Run("\n", bold, italic)
                        "w:tbl" -> { tableDepth++; if (tableDepth == 1) rows = ArrayList() }
                        "w:tr" -> if (tableDepth == 1) cells = ArrayList()
                        "w:tc" -> if (tableDepth == 1) cell.setLength(0)
                    }
                }
                override fun characters(ch: CharArray, s: Int, len: Int) { if (inT) t.append(ch, s, len) }
                override fun endElement(u: String?, l: String?, q: String) {
                    when (q) {
                        "w:t" -> { inT = false; runs += Run(t.toString(), bold, italic) }
                        "w:p" -> if (tableDepth > 0) { if (cell.isNotEmpty()) cell.append('\n'); cell.append(runs.joinToString("") { it.text }) }
                                 else if (runs.isNotEmpty() || true) blocks += DocBlock.Paragraph(runs.toList(), heading, bullet)
                        "w:tc" -> if (tableDepth == 1) cells += cell.toString().trim()
                        "w:tr" -> if (tableDepth == 1) rows += cells.toList()
                        "w:tbl" -> { tableDepth--; if (tableDepth == 0) blocks += DocBlock.Table(rows.toList()) }
                    }
                }
            })
        }
        val out = ArrayList<DocBlock>()
        blocks.forEach { b -> if (!(b is DocBlock.Paragraph && b.plain.isBlank() && (out.lastOrNull() as? DocBlock.Paragraph)?.plain?.isBlank() != false)) out += b }
        return out
    }

    fun readXlsx(file: File, maxRows: Int = 2000, maxCols: Int = 60): List<Sheet> {
        ZipFile(file).use { zip ->
            val shared = ArrayList<String>()
            zip.read("xl/sharedStrings.xml", object : DefaultHandler() {
                val sb = StringBuilder(); var inT = false
                override fun startElement(u: String?, l: String?, q: String, a: Attributes) { if (q == "si") sb.setLength(0); if (q == "t") inT = true }
                override fun characters(ch: CharArray, s: Int, len: Int) { if (inT) sb.append(ch, s, len) }
                override fun endElement(u: String?, l: String?, q: String) { if (q == "t") inT = false; if (q == "si") shared += sb.toString() }
            })
            val names = ArrayList<String>()
            zip.read("xl/workbook.xml", object : DefaultHandler() {
                override fun startElement(u: String?, l: String?, q: String, a: Attributes) { if (q == "sheet") names += a.getValue("name") ?: "Sheet${names.size + 1}" }
            })
            val files = zip.entries().asSequence().map { it.name }.filter { Regex("xl/worksheets/sheet\\d+\\.xml").matches(it) }
                .sortedBy { Regex("\\d+").find(it.substringAfterLast('/'))!!.value.toInt() }.toList()
            return files.mapIndexed { idx, name ->
                val rows = ArrayList<MutableList<String>>(); var truncated = false
                zip.read(name, object : DefaultHandler() {
                    var row: MutableList<String>? = null; var col = 0; var type = ""; val v = StringBuilder(); var inV = false; var inIs = false
                    fun colIndex(ref: String): Int { var n = 0; for (ch in ref) { if (ch.isLetter()) n = n * 26 + (ch.uppercaseChar() - 'A' + 1) else break }; return n - 1 }
                    override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                        when (q) {
                            "row" -> row = ArrayList()
                            "c" -> { type = a.getValue("t") ?: "n"; col = a.getValue("r")?.let(::colIndex) ?: ((row?.size) ?: 0); v.setLength(0) }
                            "v", "t" -> { if (q == "v" || inIs) inV = true }
                            "is" -> inIs = true
                        }
                    }
                    override fun characters(ch: CharArray, s: Int, len: Int) { if (inV) v.append(ch, s, len) }
                    override fun endElement(u: String?, l: String?, q: String) {
                        when (q) {
                            "v", "t" -> inV = false
                            "is" -> inIs = false
                            "c" -> {
                                val r = row ?: return
                                if (col >= maxCols) { truncated = true; return }
                                val text = when (type) { "s" -> shared.getOrNull(v.toString().trim().toIntOrNull() ?: -1).orEmpty(); "b" -> if (v.toString() == "1") "TRUE" else "FALSE"; else -> v.toString() }
                                while (r.size <= col) r.add("")
                                r[col] = text
                            }
                            "row" -> { val r = row ?: return; if (rows.size < maxRows) rows += r else truncated = true; row = null }
                        }
                    }
                })
                val width = rows.maxOfOrNull { it.size } ?: 0
                Sheet(names.getOrNull(idx) ?: "Sheet${idx + 1}", rows.map { r -> r + List(width - r.size) { "" } }, truncated)
            }
        }
    }

    fun readPptx(file: File): List<Slide> {
        ZipFile(file).use { zip ->
            fun paragraphs(name: String, skipSlideNumber: Boolean): Pair<String?, List<String>> {
                var title: String? = null; val lines = ArrayList<String>()
                zip.read(name, object : DefaultHandler() {
                    var isTitle = false; var skip = false; val p = StringBuilder(); var inT = false
                    override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                        when (q) {
                            "p:sp" -> { isTitle = false; skip = false }
                            "p:ph" -> { val t = a.getValue("type"); if (t == "title" || t == "ctrTitle") isTitle = true; if (skipSlideNumber && (t == "sldNum" || t == "sldImg")) skip = true }
                            "a:p" -> p.setLength(0)
                            "a:t" -> inT = true
                        }
                    }
                    override fun characters(ch: CharArray, s: Int, len: Int) { if (inT) p.append(ch, s, len) }
                    override fun endElement(u: String?, l: String?, q: String) {
                        if (q == "a:t") inT = false
                        if (q == "a:p" && !skip && p.isNotBlank()) { if (isTitle && title == null) title = p.toString() else lines += p.toString() }
                    }
                })
                return title to lines
            }
            fun num(n: String) = Regex("\\d+").find(n.substringAfterLast('/'))!!.value.toInt()
            return zip.entries().asSequence().map { it.name }.filter { Regex("ppt/slides/slide\\d+\\.xml").matches(it) }.sortedBy(::num).map { name ->
                val (title, lines) = paragraphs(name, false)
                val notes = paragraphs("ppt/notesSlides/notesSlide${num(name)}.xml", true).let { (t, l) -> (listOfNotNull(t) + l).joinToString("\n") }
                Slide(title ?: lines.firstOrNull().orEmpty(), if (title == null) lines.drop(1) else lines, notes)
            }.toList()
        }
    }
}
