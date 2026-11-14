package com.cyberav3s.core.docs

import java.io.File
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

object OpenDocument {
    private fun ZipFile.parse(name: String, h: DefaultHandler): Boolean {
        val e = getEntry(name) ?: return false
        getInputStream(e).use { SAXParserFactory.newInstance().apply { isNamespaceAware = false }.newSAXParser().parse(it, h) }
        return true
    }

    private class Styles : DefaultHandler() {
        val bold = HashSet<String>(); val italic = HashSet<String>()
        var current: String? = null
        override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
            if (q == "style:style") current = a.getValue("style:name")
            if (q == "style:text-properties") current?.let { n ->
                if (a.getValue("fo:font-weight") == "bold") bold += n
                if (a.getValue("fo:font-style") == "italic") italic += n
            }
        }
        override fun endElement(u: String?, l: String?, q: String) { if (q == "style:style") current = null }
    }

    fun readText(file: File): List<DocBlock> {
        val blocks = ArrayList<DocBlock>()
        ZipFile(file).use { zip ->
            val styles = Styles().also { zip.parse("styles.xml", it); zip.parse("content.xml", it) }
            zip.parse("content.xml", object : DefaultHandler() {
                var runs = ArrayList<Run>(); val text = StringBuilder()
                var heading: Int? = null; var listDepth = 0; var inPara = 0
                val spanStack = ArrayList<String?>()
                var tableDepth = 0; var rows = ArrayList<List<String>>(); var cells = ArrayList<String>(); val cell = StringBuilder()
                var skip = 0

                fun flush() {
                    if (text.isEmpty()) return
                    val style = spanStack.lastOrNull { it != null }
                    runs += Run(text.toString(), style in styles.bold, style in styles.italic)
                    text.setLength(0)
                }

                override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                    if (skip > 0) { skip++; return }
                    when (q) {
                        "office:annotation", "text:note", "draw:frame" -> skip = 1
                        "text:list" -> listDepth++
                        "text:p", "text:h" -> {
                            if (inPara == 0) { runs = ArrayList(); heading = if (q == "text:h") (a.getValue("text:outline-level")?.toIntOrNull() ?: 1) else null }
                            inPara++
                            spanStack += a.getValue("text:style-name")
                        }
                        "text:span" -> { flush(); spanStack += a.getValue("text:style-name") }
                        "text:s" -> text.append(" ".repeat(a.getValue("text:c")?.toIntOrNull() ?: 1))
                        "text:tab" -> text.append('\t')
                        "text:line-break" -> text.append('\n')
                        "table:table" -> { tableDepth++; if (tableDepth == 1) rows = ArrayList() }
                        "table:table-row" -> if (tableDepth == 1) cells = ArrayList()
                        "table:table-cell" -> if (tableDepth == 1) cell.setLength(0)
                    }
                }

                override fun characters(ch: CharArray, s: Int, len: Int) { if (skip == 0 && inPara > 0) text.append(ch, s, len) }

                override fun endElement(u: String?, l: String?, q: String) {
                    if (skip > 0) { skip--; return }
                    when (q) {
                        "text:span" -> { flush(); spanStack.removeLastOrNull() }
                        "text:p", "text:h" -> {
                            flush(); spanStack.removeLastOrNull(); inPara--
                            if (inPara == 0) {
                                if (tableDepth > 0) { if (cell.isNotEmpty()) cell.append('\n'); cell.append(runs.joinToString("") { it.text }) }
                                else blocks += DocBlock.Paragraph(runs.toList(), heading, listDepth > 0)
                            }
                        }
                        "text:list" -> listDepth--
                        "table:table-cell" -> if (tableDepth == 1) cells += cell.toString().trim()
                        "table:table-row" -> if (tableDepth == 1) rows += cells.toList()
                        "table:table" -> { tableDepth--; if (tableDepth == 0) blocks += DocBlock.Table(rows.toList()) }
                    }
                }
            })
        }
        val out = ArrayList<DocBlock>()
        blocks.forEach { b -> if (!(b is DocBlock.Paragraph && b.plain.isBlank() && (out.lastOrNull() as? DocBlock.Paragraph)?.plain?.isBlank() != false)) out += b }
        return out
    }

    fun readSheets(file: File, maxRows: Int = 2000, maxCols: Int = 60): List<Sheet> {
        val sheets = ArrayList<Sheet>()
        ZipFile(file).use { zip ->
            zip.parse("content.xml", object : DefaultHandler() {
                var name = ""; var rows = ArrayList<List<String>>(); var row = ArrayList<String>(); val cell = StringBuilder()
                var rowRepeat = 1; var colRepeat = 1; var inCell = false; var truncated = false; var cellText = 0; var valueAttr: String? = null
                override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                    when (q) {
                        "table:table" -> { name = a.getValue("table:name") ?: "Sheet${sheets.size + 1}"; rows = ArrayList(); truncated = false }
                        "table:table-row" -> { row = ArrayList(); rowRepeat = (a.getValue("table:number-rows-repeated")?.toIntOrNull() ?: 1).coerceIn(1, maxRows) }
                        "table:table-cell", "table:covered-table-cell" -> {
                            inCell = true; cell.setLength(0); colRepeat = (a.getValue("table:number-columns-repeated")?.toIntOrNull() ?: 1).coerceIn(1, maxCols)
                            valueAttr = a.getValue("office:value") ?: a.getValue("office:date-value") ?: a.getValue("office:boolean-value")
                        }
                        "text:p" -> { if (inCell) { if (cellText > 0) cell.append('\n'); cellText++ } }
                        "text:s" -> if (inCell) cell.append(' ')
                    }
                }
                override fun characters(ch: CharArray, s: Int, len: Int) { if (inCell && cellText > 0) cell.append(ch, s, len) }
                override fun endElement(u: String?, l: String?, q: String) {
                    when (q) {
                        "table:table-cell", "table:covered-table-cell" -> {
                            val shown = cell.toString().ifBlank { valueAttr.orEmpty() }
                            repeat(colRepeat) { if (row.size < maxCols) row += shown.trim() else if (shown.isNotBlank()) truncated = true }
                            inCell = false; cellText = 0
                        }
                        "table:table-row" -> {
                            val trimmed = row.dropLastWhile { it.isEmpty() }
                            repeat(rowRepeat) { if (rows.size < maxRows) rows += trimmed else if (trimmed.isNotEmpty()) truncated = true }
                        }
                        "table:table" -> {
                            val used = rows.dropLastWhile { r -> r.all { it.isEmpty() } }
                            val width = used.maxOfOrNull { it.size } ?: 0
                            sheets += Sheet(name, used.map { r -> r + List(width - r.size) { "" } }, truncated)
                        }
                    }
                }
            })
        }
        return sheets
    }

    fun readSlides(file: File): List<Slide> {
        val slides = ArrayList<Slide>()
        ZipFile(file).use { zip ->
            zip.parse("content.xml", object : DefaultHandler() {
                var title: String? = null; var lines = ArrayList<String>(); var notes = StringBuilder()
                var inPage = false; var inNotes = false; var titleFrame = false; val p = StringBuilder(); var inP = false
                override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
                    when (q) {
                        "draw:page" -> { inPage = true; title = null; lines = ArrayList(); notes = StringBuilder() }
                        "presentation:notes" -> inNotes = true
                        "draw:frame" -> titleFrame = a.getValue("presentation:class") == "title"
                        "text:p", "text:h" -> { inP = true; p.setLength(0) }
                        "text:s" -> if (inP) p.append(' ')
                        "text:line-break" -> if (inP) p.append('\n')
                    }
                }
                override fun characters(ch: CharArray, s: Int, len: Int) { if (inP) p.append(ch, s, len) }
                override fun endElement(u: String?, l: String?, q: String) {
                    when (q) {
                        "text:p", "text:h" -> {
                            inP = false
                            val t = p.toString().trim()
                            if (t.isNotEmpty()) when {
                                inNotes -> { if (notes.isNotEmpty()) notes.append('\n'); notes.append(t) }
                                titleFrame && title == null -> title = t
                                else -> lines += t
                            }
                        }
                        "draw:frame" -> titleFrame = false
                        "presentation:notes" -> inNotes = false
                        "draw:page" -> {
                            inPage = false
                            slides += Slide(title ?: lines.firstOrNull().orEmpty(), if (title == null) lines.drop(1) else lines, notes.toString())
                        }
                    }
                }
            })
        }
        return slides
    }
}

object Rtf {
    fun toText(src: String): String {
        val out = StringBuilder()
        val skipStack = ArrayList<Boolean>()
        var skip = false
        var ucSkip = 1
        var pendingSkip = 0
        var i = 0
        val destinations = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer", "headerl", "headerr", "footerl", "footerr", "listtable", "listoverridetable", "rsidtbl", "generator", "themedata", "colorschememapping", "latentstyles", "datastore", "xmlnstbl", "fldinst", "bkmkstart", "bkmkend")
        while (i < src.length) {
            val c = src[i]
            when {
                c == '{' -> { skipStack += skip; i++ }
                c == '}' -> { skip = skipStack.removeLastOrNull() ?: false; i++ }
                c == '\\' -> {
                    i++
                    if (i >= src.length) break
                    val n = src[i]
                    when {
                        n == '\\' || n == '{' || n == '}' -> { if (!skip) out.append(n); i++ }
                        n == '*' -> { skip = true; i++ }
                        n == '\'' -> {
                            val hex = src.substring(i + 1, minOf(i + 3, src.length))
                            if (pendingSkip > 0) pendingSkip-- else if (!skip) hex.toIntOrNull(16)?.let { out.append(String(byteArrayOf(it.toByte()), Charsets.ISO_8859_1)) }
                            i += 3
                        }
                        n == '~' -> { if (!skip) out.append(' '); i++ }
                        n == '-' || n == '_' -> i++
                        n == '\n' || n == '\r' -> { if (!skip) out.append('\n'); i++ }
                        n.isLetter() -> {
                            val start = i
                            while (i < src.length && src[i].isLetter()) i++
                            val word = src.substring(start, i)
                            val numStart = i
                            if (i < src.length && (src[i] == '-' || src[i].isDigit())) { i++; while (i < src.length && src[i].isDigit()) i++ }
                            val param = src.substring(numStart, i).toIntOrNull()
                            if (i < src.length && src[i] == ' ') i++
                            when (word) {
                                in destinations -> skip = true
                                "par", "line", "sect", "page" -> if (!skip) out.append('\n')
                                "tab" -> if (!skip) out.append('\t')
                                "cell" -> if (!skip) out.append('\t')
                                "row" -> if (!skip) out.append('\n')
                                "uc" -> ucSkip = param ?: 1
                                "u" -> if (param != null) { if (!skip) out.append((if (param < 0) param + 65536 else param).toChar()); pendingSkip = ucSkip }
                                "emdash" -> if (!skip) out.append('—')
                                "endash" -> if (!skip) out.append('–')
                                "bullet" -> if (!skip) out.append('•')
                                "lquote" -> if (!skip) out.append('‘')
                                "rquote" -> if (!skip) out.append('’')
                                "ldblquote" -> if (!skip) out.append('“')
                                "rdblquote" -> if (!skip) out.append('”')
                            }
                        }
                        else -> i++
                    }
                }
                c == '\r' || c == '\n' -> i++
                else -> {
                    if (pendingSkip > 0) pendingSkip-- else if (!skip) out.append(c)
                    i++
                }
            }
        }
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }
}

object IWork {
    sealed interface Preview {
        data class Pdf(val file: File) : Preview
        data class Image(val file: File) : Preview
    }

    fun extractPreview(file: File, cacheDir: File): Preview? {
        if (file.isDirectory) {
            listOf("QuickLook/Preview.pdf", "preview.pdf").map { File(file, it) }.firstOrNull { it.isFile }?.let { return Preview.Pdf(it) }
            listOf("preview.jpg", "QuickLook/Thumbnail.jpg").map { File(file, it) }.firstOrNull { it.isFile }?.let { return Preview.Image(it) }
            return null
        }
        ZipFile(file).use { zip ->
            val entries = zip.entries().asSequence().map { it.name }.toList()
            val pdf = entries.firstOrNull { it.equals("QuickLook/Preview.pdf", true) || it.equals("preview.pdf", true) }
            val img = entries.firstOrNull { it.equals("preview.jpg", true) } ?: entries.firstOrNull { it.equals("QuickLook/Thumbnail.jpg", true) }
            val name = pdf ?: img ?: return null
            val out = File(cacheDir, "iwork/${file.nameWithoutExtension}_${file.length()}.${name.substringAfterLast('.')}")
            if (!out.isFile) {
                out.parentFile?.mkdirs()
                zip.getInputStream(zip.getEntry(name)).use { i -> out.outputStream().use { i.copyTo(it) } }
            }
            return if (pdf != null) Preview.Pdf(out) else Preview.Image(out)
        }
    }
}
