package com.cyberav3s.feature.docs.impl

import com.cyberav3s.core.docs.EpubChapter
import com.cyberav3s.core.docs.Sheet
import com.cyberav3s.core.docs.Slide

data class RunSpan(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false, val link: String? = null)

sealed interface RBlock {
    val plain: String
    data class Heading(val level: Int, val runs: List<RunSpan>) : RBlock { override val plain get() = runs.joinToString("") { it.text } }
    data class Para(val runs: List<RunSpan>) : RBlock { override val plain get() = runs.joinToString("") { it.text } }
    data class Bullet(val number: Int?, val indent: Int, val runs: List<RunSpan>) : RBlock { override val plain get() = runs.joinToString("") { it.text } }
    data class Quote(val runs: List<RunSpan>) : RBlock { override val plain get() = runs.joinToString("") { it.text } }
    data class Code(val text: String) : RBlock { override val plain get() = text }
    data class Table(val rows: List<List<String>>) : RBlock { override val plain get() = rows.joinToString("\n") { it.joinToString("\t") } }
    data object Rule : RBlock { override val plain get() = "" }
    data object Spacer : RBlock { override val plain get() = "" }
}

enum class ReflowKind { Docx, Text, Markdown }

sealed interface DocBody {
    data object Loading : DocBody
    data class Reflow(val blocks: List<RBlock>, val kind: ReflowKind, val source: String?) : DocBody
    data class Grid(val sheets: List<Sheet>, val truncated: Boolean) : DocBody
    data class Slides(val slides: List<Slide>) : DocBody
    data class Pdf(val session: PdfSession) : DocBody
    data class Web(val url: String, val chapters: List<EpubChapter>, val isEpub: Boolean) : DocBody
    data class NeedsPassword(val wrong: Boolean, val attemptsLeft: Int = MAX_PASSWORD_ATTEMPTS) : DocBody
    data object Unsupported : DocBody
    data object Failed : DocBody
}

const val MAX_PASSWORD_ATTEMPTS = 3
