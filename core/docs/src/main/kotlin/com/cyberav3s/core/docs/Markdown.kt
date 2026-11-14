package com.cyberav3s.core.docs

data class MdSpan(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val link: String? = null)

sealed interface MdBlock {
    data class Heading(val level: Int, val spans: List<MdSpan>) : MdBlock
    data class Paragraph(val spans: List<MdSpan>) : MdBlock
    data class Item(val number: Int?, val indent: Int, val spans: List<MdSpan>) : MdBlock
    data class Code(val language: String?, val text: String) : MdBlock
    data class Quote(val spans: List<MdSpan>) : MdBlock
    data object Rule : MdBlock
}

object MarkdownParser {
    fun parse(text: String): List<MdBlock> {
        val out = ArrayList<MdBlock>(); val para = StringBuilder()
        fun flush() { if (para.isNotBlank()) out += MdBlock.Paragraph(inline(para.toString().trim())); para.clear() }
        val lines = text.lines(); var i = 0
        while (i < lines.size) {
            val raw = lines[i]; val line = raw.trimEnd(); val t = line.trimStart()
            when {
                t.startsWith("```") || t.startsWith("~~~") -> {
                    flush(); val fence = t.take(3); val lang = t.drop(3).trim().ifEmpty { null }; val sb = StringBuilder(); i++
                    while (i < lines.size && !lines[i].trimStart().startsWith(fence)) { sb.appendLine(lines[i]); i++ }
                    out += MdBlock.Code(lang, sb.toString().trimEnd('\n'))
                }
                t.isEmpty() -> flush()
                Regex("^#{1,6}\\s+.*").matches(t) -> { flush(); val lv = t.takeWhile { it == '#' }.length; out += MdBlock.Heading(lv, inline(t.drop(lv).trim().trimEnd('#').trim())) }
                Regex("^(-{3,}|\\*{3,}|_{3,})$").matches(t) -> { flush(); out += MdBlock.Rule }
                t.startsWith(">") -> { flush(); out += MdBlock.Quote(inline(t.removePrefix(">").trim())) }
                Regex("^[-*+]\\s+.*").matches(t) -> { flush(); out += MdBlock.Item(null, (line.length - t.length) / 2, inline(t.drop(2).trim())) }
                Regex("^\\d+[.)]\\s+.*").matches(t) -> { flush(); val n = t.takeWhile { it.isDigit() }.toInt(); out += MdBlock.Item(n, (line.length - t.length) / 2, inline(t.dropWhile { it.isDigit() }.drop(1).trim())) }
                else -> { if (para.isNotEmpty()) para.append(' '); para.append(t) }
            }
            i++
        }
        flush()
        return out
    }

    fun inline(s: String): List<MdSpan> {
        val out = ArrayList<MdSpan>(); val buf = StringBuilder(); var bold = false; var italic = false; var i = 0
        fun flush() { if (buf.isNotEmpty()) { out += MdSpan(buf.toString(), bold, italic); buf.clear() } }
        while (i < s.length) {
            val c = s[i]
            when {
                c == '`' -> { val e = s.indexOf('`', i + 1); if (e > i) { flush(); out += MdSpan(s.substring(i + 1, e), code = true); i = e + 1 } else { buf.append(c); i++ } }
                (s.startsWith("**", i) || s.startsWith("__", i)) -> { flush(); bold = !bold; i += 2 }
                (c == '*' || c == '_') && (i == 0 || !s[i - 1].isLetterOrDigit() || c == '*') -> { flush(); italic = !italic; i++ }
                c == '[' -> {
                    val close = s.indexOf(']', i + 1)
                    if (close > i && close + 1 < s.length && s[close + 1] == '(') {
                        val end = s.indexOf(')', close + 2)
                        if (end > close) { flush(); out += MdSpan(s.substring(i + 1, close), bold, italic, link = s.substring(close + 2, end)); i = end + 1; continue }
                    }
                    buf.append(c); i++
                }
                else -> { buf.append(c); i++ }
            }
        }
        flush()
        return out
    }
}
