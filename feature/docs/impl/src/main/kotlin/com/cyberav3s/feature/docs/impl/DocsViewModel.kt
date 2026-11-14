package com.cyberav3s.feature.docs.impl

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.repository.BookmarkRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.docs.CsvParser
import com.cyberav3s.core.docs.DocBlock
import com.cyberav3s.core.docs.EpubReader
import com.cyberav3s.core.docs.MarkdownParser
import com.cyberav3s.core.docs.MdBlock
import com.cyberav3s.core.docs.Ooxml
import com.cyberav3s.core.docs.Sheet
import com.cyberav3s.core.docs.TextFile
import com.cyberav3s.core.model.Bookmark
import com.cyberav3s.core.model.ReaderFont
import com.cyberav3s.core.model.ReaderTheme
import com.cyberav3s.core.model.UserData
import com.cyberav3s.feature.docs.api.DocumentRoute
import com.cyberav3s.feature.docs.api.DocumentTypes
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DocsUiState(
    val name: String = "",
    val ext: String = "",
    val body: DocBody = DocBody.Loading,
    val prefs: UserData = UserData(),
    val bookmarks: List<Bookmark> = emptyList(),
    val night: Boolean = false,
    val showSource: Boolean = false,
    val source: String? = null,
    val sheet: Int = 0,
    val chapter: Int = 0,
    val findOpen: Boolean = false,
    val query: String = "",
    val matches: List<Int> = emptyList(),
    val currentMatch: Int = 0,
)

@HiltViewModel
class DocsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val userData: UserDataRepository,
    private val bookmarkRepo: BookmarkRepository,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<DocumentRoute>()
    val path: String = route.path
    private val file = File(path)
    private val ext = (route.type ?: file.extension).lowercase()
    private val ui = MutableStateFlow(DocsUiState(name = file.name, ext = ext))
    private var pdfFile: File = file

    val state: StateFlow<DocsUiState> = combine(ui, userData.userData, bookmarkRepo.observe(path)) { u, prefs, marks -> u.copy(prefs = prefs, bookmarks = marks) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DocsUiState())

    init { viewModelScope.launch { load() } }

    private fun set(body: DocBody) = ui.update { it.copy(body = body) }

    private suspend fun load() {
        val body = withContext(io) {
            runCatching {
                when (ext) {
                    "pdf" -> try { DocBody.Pdf(PdfSession.open(context, file, null)) } catch (_: SecurityException) { DocBody.NeedsPassword(false) }
                    "docx", "docm", "dotx" -> DocBody.Reflow(docBlocks(Ooxml.readDocx(file)), ReflowKind.Docx, null)
                    "odt", "ott" -> DocBody.Reflow(docBlocks(com.cyberav3s.core.docs.OpenDocument.readText(file)), ReflowKind.Docx, null)
                    "xlsx", "xlsm", "xltx" -> Ooxml.readXlsx(file).let { s -> DocBody.Grid(s.ifEmpty { listOf(Sheet("Sheet1", emptyList(), false)) }, s.any { it.truncated }) }
                    "ods", "ots" -> com.cyberav3s.core.docs.OpenDocument.readSheets(file).let { s -> DocBody.Grid(s.ifEmpty { listOf(Sheet("Sheet1", emptyList(), false)) }, s.any { it.truncated }) }
                    "pptx", "pptm", "ppsx", "potx" -> DocBody.Slides(Ooxml.readPptx(file))
                    "odp", "otp" -> DocBody.Slides(com.cyberav3s.core.docs.OpenDocument.readSlides(file))
                    "txt", "text" -> readText().let { t -> DocBody.Reflow(textBlocks(t), ReflowKind.Text, null) }
                    "rtf" -> com.cyberav3s.core.docs.Rtf.toText(readText()).let { t -> DocBody.Reflow(textBlocks(t), ReflowKind.Text, null) }
                    "md", "markdown" -> readText().let { t -> DocBody.Reflow(markdownBlocks(t), ReflowKind.Markdown, t) }
                    "csv", "tsv" -> readText().let { t ->
                        val rows = if (ext == "tsv") CsvParser.parse(t, '\t') else CsvParser.parse(t)
                        DocBody.Grid(listOf(Sheet(file.nameWithoutExtension, rows.take(MAX_ROWS), rows.size > MAX_ROWS)), rows.size > MAX_ROWS)
                    }
                    "epub" -> EpubReader.open(file, File(context.cacheDir, "epub/${file.nameWithoutExtension}_${file.length()}")).let { b ->
                        if (b.chapters.isEmpty()) DocBody.Failed else DocBody.Web("file://" + b.chapters[0].file.path, b.chapters, true)
                    }
                    "html", "htm" -> DocBody.Web("file://$path", emptyList(), false)
                    "pages", "numbers", "key" -> when (val p = com.cyberav3s.core.docs.IWork.extractPreview(file, context.cacheDir)) {
                        is com.cyberav3s.core.docs.IWork.Preview.Pdf -> try { pdfFile = p.file; DocBody.Pdf(PdfSession.open(context, p.file, null)) } catch (_: SecurityException) { DocBody.Unsupported }
                        is com.cyberav3s.core.docs.IWork.Preview.Image -> DocBody.Web("file://" + htmlPage("iwork", "<img src=\"file://${p.file.path}\" style=\"width:100%;height:auto\">").path, emptyList(), false)
                        null -> DocBody.Unsupported
                    }
                    "ttf", "otf" -> DocBody.Web("file://" + fontPage().path, emptyList(), false)
                    "db", "sqlite", "sqlite3", "db3" -> SqliteReader.read(file)?.let { s -> DocBody.Grid(s.ifEmpty { listOf(Sheet("—", emptyList(), false)) }, s.any { it.truncated }) } ?: DocBody.Unsupported
                    else -> DocBody.Unsupported
                }
            }.getOrElse { DocBody.Failed }
        }
        set(body)
    }

    private fun readText(): String {
        val sample = TextFile.readSample(file)
        val (cs, _) = TextFile.detectCharset(sample)
        return String(readUpTo(file, MAX_TEXT_BYTES), cs).removePrefix("\uFEFF")
    }

    private fun htmlPage(kind: String, body: String): File {
        val out = File(context.cacheDir, "docs_$kind/${file.nameWithoutExtension}_${file.length()}.html")
        out.parentFile?.mkdirs()
        out.writeText("<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"></head><body style=\"margin:16px\">$body</body></html>")
        return out
    }

    private fun fontPage(): File {
        require(file.length() <= 12L * 1024 * 1024) { "Font too large" }
        val mime = if (ext == "otf") "font/otf" else "font/ttf"
        val src = "data:$mime;base64," + android.util.Base64.encodeToString(file.readBytes(), android.util.Base64.NO_WRAP)
        val sample = "The quick brown fox jumps over the lazy dog"
        val sizes = listOf(12, 16, 20, 28, 36, 48, 64).joinToString("") { "<p style=\"font-size:${it}px;margin:12px 0\">$sample</p>" }
        val body = "<style>@font-face{font-family:Preview;src:url('$src');}body{font-family:Preview,sans-serif}</style>" +
            "<p style=\"font-size:40px;margin:0 0 8px\">Aa Bb Cc</p>" +
            "<p style=\"font-size:18px;line-height:1.6\">ABCDEFGHIJKLMNOPQRSTUVWXYZ<br>abcdefghijklmnopqrstuvwxyz<br>0123456789 !?&amp;@#%(){}[]</p>" + sizes
        return htmlPage("font", body)
    }

    private fun docBlocks(blocks: List<DocBlock>): List<RBlock> = blocks.map { b ->
        when (b) {
            is DocBlock.Table -> RBlock.Table(b.rows)
            is DocBlock.Paragraph -> when {
                b.plain.isBlank() -> RBlock.Spacer
                b.heading != null -> RBlock.Heading(b.heading!!.coerceIn(1, 4), b.runs.map { RunSpan(it.text, it.bold, it.italic) })
                b.bullet -> RBlock.Bullet(null, 0, b.runs.map { RunSpan(it.text, it.bold, it.italic) })
                else -> RBlock.Para(b.runs.map { RunSpan(it.text, it.bold, it.italic) })
            }
        }
    }

    private fun textBlocks(t: String): List<RBlock> = t.lines().map { if (it.isBlank()) RBlock.Spacer else RBlock.Para(listOf(RunSpan(it))) }

    private fun markdownBlocks(t: String): List<RBlock> = MarkdownParser.parse(t).map { b ->
        fun spans(s: List<com.cyberav3s.core.docs.MdSpan>) = s.map { RunSpan(it.text, it.bold, it.italic, it.code, it.link) }
        when (b) {
            is MdBlock.Heading -> RBlock.Heading(b.level.coerceIn(1, 4), spans(b.spans))
            is MdBlock.Paragraph -> RBlock.Para(spans(b.spans))
            is MdBlock.Item -> RBlock.Bullet(b.number, b.indent, spans(b.spans))
            is MdBlock.Code -> RBlock.Code(b.text)
            is MdBlock.Quote -> RBlock.Quote(spans(b.spans))
            MdBlock.Rule -> RBlock.Rule
        }
    }

    fun submitPassword(pw: String) {
        viewModelScope.launch {
            val r = withContext(io) { runCatching { PdfSession.open(context, file, pw) } }
            val left = ((ui.value.body as? DocBody.NeedsPassword)?.attemptsLeft ?: MAX_PASSWORD_ATTEMPTS) - 1
            r.onSuccess { set(DocBody.Pdf(it)) }.onFailure { set(if (it is WrongPdfPasswordException) DocBody.NeedsPassword(true, left.coerceAtLeast(0)) else DocBody.Failed) }
        }
    }

    fun toggleNight() = ui.update { it.copy(night = !it.night) }
    fun setSheet(i: Int) {
        ui.update { it.copy(sheet = i, matches = emptyList(), currentMatch = 0) }
        if (ui.value.query.isNotEmpty()) setQuery(ui.value.query)
    }
    fun setChapter(i: Int) = ui.update { it.copy(chapter = i) }

    fun toggleSource() {
        ui.update { it.copy(showSource = !it.showSource) }
        if (ui.value.showSource && ui.value.source == null && (ui.value.body as? DocBody.Web)?.isEpub == false) {
            viewModelScope.launch { val t = withContext(io) { runCatching { String(readUpTo(file, MAX_TEXT_BYTES)) }.getOrDefault("") }; ui.update { it.copy(source = t) } }
        }
    }

    fun setReader(size: Int = state.value.prefs.readerFontSize, theme: ReaderTheme = state.value.prefs.readerTheme, font: ReaderFont = state.value.prefs.readerFont) {
        viewModelScope.launch { userData.setReaderDisplay(size, theme, font) }
    }

    fun toggleFind() = ui.update { if (it.findOpen) it.copy(findOpen = false, query = "", matches = emptyList(), currentMatch = 0) else it.copy(findOpen = true) }

    fun setQuery(q: String) {
        ui.update { it.copy(query = q) }
        viewModelScope.launch {
            val s = ui.value
            val found = if (q.isBlank()) emptyList() else withContext(io) {
                fun count(text: String): Int { var n = 0; var i = 0; while (true) { i = text.indexOf(q, i, ignoreCase = true); if (i < 0) break; n++; i += q.length }; return n }
                runCatching {
                    when (val b = s.body) {
                        is DocBody.Pdf -> b.session.pageTexts(context).flatMapIndexed { p, t -> List(count(t)) { p } }
                        is DocBody.Reflow -> b.blocks.flatMapIndexed { i, bl -> List(count(bl.plain)) { i } }
                        is DocBody.Grid -> b.sheets.getOrNull(s.sheet)?.rows.orEmpty().flatMapIndexed { r, row -> List(row.sumOf { count(it) }) { r } }
                        is DocBody.Slides -> b.slides.flatMapIndexed { i, sl -> List(count(sl.title + "\n" + sl.lines.joinToString("\n") + "\n" + sl.notes)) { i } }
                        else -> emptyList()
                    }
                }.getOrDefault(emptyList())
            }
            ui.update { it.copy(matches = found, currentMatch = 0) }
        }
    }

    fun stepMatch(delta: Int) = ui.update { if (it.matches.isEmpty()) it else it.copy(currentMatch = (it.currentMatch + delta + it.matches.size) % it.matches.size) }

    fun addBookmark(index: Int, label: String) { viewModelScope.launch { bookmarkRepo.add(path, index.toString(), label) } }
    fun removeBookmark(id: Long) { viewModelScope.launch { bookmarkRepo.remove(id) } }

    override fun onCleared() { (ui.value.body as? DocBody.Pdf)?.session?.close(); super.onCleared() }

    private fun readUpTo(f: File, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
        f.inputStream().use { ins -> while (out.size() < max) { val n = ins.read(buf, 0, minOf(buf.size, max - out.size())); if (n < 0) break; out.write(buf, 0, n) } }
        return out.toByteArray()
    }

    private companion object { const val MAX_ROWS = 50_000; const val MAX_TEXT_BYTES = 2 * 1024 * 1024 }
}
