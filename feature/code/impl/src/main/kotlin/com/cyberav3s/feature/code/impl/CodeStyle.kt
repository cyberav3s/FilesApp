package com.cyberav3s.feature.code.impl

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.cyberav3s.core.docs.Span
import com.cyberav3s.core.docs.TokenKind
import com.cyberav3s.core.model.CodeTheme

internal class CodePalette(
    val bg: Color, val text: Color, val gutter: Color, val guide: Color, val currentLine: Color, val match: Color, val matchCurrent: Color, val error: Color,
    val keyword: Color, val type: Color, val string: Color, val comment: Color, val number: Color, val function: Color, val tag: Color, val attribute: Color, val property: Color,
    val boldKeywords: Boolean = false,
)

internal fun paletteFor(theme: CodeTheme): CodePalette = when (theme) {
    CodeTheme.FilesDark -> CodePalette(
        bg = Color(0xFF0A0A0A), text = Color(0xFFE5E7EB), gutter = Color(0xFF52525B), guide = Color(0x22FFFFFF), currentLine = Color(0x14FFFFFF), match = Color(0x55FBBF24), matchCurrent = Color(0xAAF59E0B), error = Color(0x33DC2626),
        keyword = Color(0xFFC084FC), type = Color(0xFF38BDF8), string = Color(0xFF86EFAC), comment = Color(0xFF6B7280), number = Color(0xFFFBBF24), function = Color(0xFF93C5FD), tag = Color(0xFFF87171), attribute = Color(0xFFFBBF24), property = Color(0xFF7DD3FC),
    )
    CodeTheme.HighContrast -> CodePalette(
        bg = Color.Black, text = Color.White, gutter = Color(0xFFA1A1AA), guide = Color(0x44FFFFFF), currentLine = Color(0x26FFFFFF), match = Color(0x88FFFF00), matchCurrent = Color(0xCCFF9500), error = Color(0x66FF0000),
        keyword = Color(0xFFFF79C6), type = Color(0xFF00E5FF), string = Color(0xFF69FF94), comment = Color(0xFFB0B0B0), number = Color(0xFFFFD700), function = Color(0xFF82B1FF), tag = Color(0xFFFF5252), attribute = Color(0xFFFFD740), property = Color(0xFF40C4FF),
    )
    CodeTheme.Mono -> CodePalette(
        bg = Color(0xFF0F0F0F), text = Color(0xFFD4D4D8), gutter = Color(0xFF52525B), guide = Color(0x22FFFFFF), currentLine = Color(0x14FFFFFF), match = Color(0x44FFFFFF), matchCurrent = Color(0x88FFFFFF), error = Color(0x33DC2626),
        keyword = Color.White, type = Color(0xFFE4E4E7), string = Color(0xFFA1A1AA), comment = Color(0xFF71717A), number = Color(0xFFE4E4E7), function = Color(0xFFF4F4F5), tag = Color.White, attribute = Color(0xFFD4D4D8), property = Color(0xFFE4E4E7),
        boldKeywords = true,
    )
}

private fun CodePalette.styleFor(k: TokenKind): SpanStyle? = when (k) {
    TokenKind.Keyword -> SpanStyle(color = keyword, fontWeight = if (boldKeywords) FontWeight.Bold else null)
    TokenKind.Type -> SpanStyle(color = type)
    TokenKind.String -> SpanStyle(color = string)
    TokenKind.Comment -> SpanStyle(color = comment, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
    TokenKind.Number -> SpanStyle(color = number)
    TokenKind.Function -> SpanStyle(color = function)
    TokenKind.Tag -> SpanStyle(color = tag)
    TokenKind.Attribute -> SpanStyle(color = attribute)
    TokenKind.Property -> SpanStyle(color = property)
    TokenKind.Color -> SpanStyle(color = number)
    TokenKind.Plain -> null
}

internal fun styledLine(line: String, spans: List<Span>, p: CodePalette, hits: List<Pair<IntRange, Boolean>>): AnnotatedString = buildAnnotatedString {
    var pos = 0
    fun plain(to: Int) { if (to > pos) { append(line.substring(pos, to)); pos = to } }
    spans.sortedBy { it.start }.forEach { s ->
        if (s.start < pos) return@forEach
        plain(s.start)
        val style = p.styleFor(s.kind)
        if (style != null) withStyle(style) { append(line.substring(s.start, s.end)) } else append(line.substring(s.start, s.end))
        pos = s.end
        if (s.kind == TokenKind.Color) withStyle(SpanStyle(color = Color(s.argb))) { append(" ■") }
    }
    plain(line.length)
    hits.forEach { (r, current) -> if (r.first < length) addStyle(SpanStyle(background = if (current) p.matchCurrent else p.match), r.first, minOf(r.last + 1, length)) }
}
