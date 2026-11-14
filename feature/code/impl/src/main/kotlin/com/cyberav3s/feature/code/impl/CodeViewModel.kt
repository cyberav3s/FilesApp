package com.cyberav3s.feature.code.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.docs.JsonNode
import com.cyberav3s.core.docs.JsonParseException
import com.cyberav3s.core.docs.JsonParser
import com.cyberav3s.core.docs.JsonRow
import com.cyberav3s.core.docs.JsonTree
import com.cyberav3s.core.docs.LangSpec
import com.cyberav3s.core.docs.Languages
import com.cyberav3s.core.docs.Span
import com.cyberav3s.core.docs.SyntaxHighlighter
import com.cyberav3s.core.docs.TextFile
import com.cyberav3s.core.model.CodeTheme
import com.cyberav3s.core.model.UserData
import com.cyberav3s.feature.code.api.CodeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CodeMode { Raw, Tree }
data class FindMatch(val line: Int, val start: Int, val end: Int)

data class CodeContent(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val binary: Boolean = false,
    val name: String = "",
    val language: LangSpec? = null,
    val charset: String = "UTF-8",
    val detectedCharset: String = "UTF-8",
    val lines: List<String> = emptyList(),
    val spans: List<List<Span>> = emptyList(),
    val hasMore: Boolean = false,
    val large: Boolean = false,
    val jsonRoot: JsonNode? = null,
    val jsonError: JsonParseException? = null,
)

data class CodeUiState(
    val content: CodeContent = CodeContent(),
    val prefs: UserData = UserData(),
    val mode: CodeMode = CodeMode.Raw,
    val expanded: Set<String> = emptySet(),
    val selectedPath: String? = null,
    val treeRows: List<JsonRow> = emptyList(),
    val findOpen: Boolean = false,
    val query: String = "",
    val matches: List<FindMatch> = emptyList(),
    val currentMatch: Int = 0,
    val cursorLine: Int = 1,
    val cursorCol: Int = 1,
    val gotoOpen: Boolean = false,
    val displayOpen: Boolean = false,
    val menuOpen: Boolean = false,
    val encodingOpen: Boolean = false,
)

sealed interface CodeEvent {
    data class ScrollTo(val line: Int) : CodeEvent
    data class Copy(val text: String) : CodeEvent
}

@HiltViewModel
class CodeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val userData: UserDataRepository,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
    @Dispatcher(FilesDispatchers.Default) private val default: CoroutineDispatcher,
) : ViewModel() {

    val path: String = savedStateHandle.toRoute<CodeRoute>().path
    private val file = File(path)
    private val content = MutableStateFlow(CodeContent(name = file.name, language = Languages.forFileName(file.name)))
    private val ui = MutableStateFlow(CodeUiState())
    private val _events = Channel<CodeEvent>(Channel.BUFFERED)
    val events: Flow<CodeEvent> = _events.receiveAsFlow()
    private var reader: TextFile.LineReader? = null

    val state: StateFlow<CodeUiState> = combine(content, ui, userData.userData) { c, u, prefs ->
        val rows = if (u.mode == CodeMode.Tree && c.jsonRoot != null) JsonTree.flatten(c.jsonRoot, u.expanded) else emptyList()
        u.copy(content = c, prefs = prefs, treeRows = rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CodeUiState())

    init { viewModelScope.launch { load() } }

    private suspend fun load(forced: String? = null) {
        val result = withContext(io) {
            runCatching {
                val sample = TextFile.readSample(file)
                if (forced == null && TextFile.looksBinary(sample)) return@runCatching content.value.copy(loading = false, binary = true)
                val (detected, detectedLabel) = TextFile.detectCharset(sample)
                val (cs, label) = forced?.let { java.nio.charset.Charset.forName(ENCODINGS.getValue(it)) to it } ?: (detected to detectedLabel)
                runCatching { reader?.close() }
                val large = file.length() > LARGE_BYTES
                val r = TextFile.LineReader(file, cs); reader = r
                val lines = r.next(if (large) CHUNK else Int.MAX_VALUE)
                val spec = content.value.language
                val spans = withContext(default) { SyntaxHighlighter.highlight(lines, spec) }
                var root: JsonNode? = null; var err: JsonParseException? = null
                if (spec?.id == "json" && !large) runCatching { root = JsonParser.parse(lines.joinToString("\n")) }.onFailure { err = it as? JsonParseException }
                content.value.copy(loading = false, binary = false, charset = label, detectedCharset = if (forced == null) detectedLabel else content.value.detectedCharset, lines = lines, spans = spans, hasMore = large && !r.finished, large = large, jsonRoot = root, jsonError = err)
            }.getOrElse { content.value.copy(loading = false, failed = true) }
        }
        content.value = result
        if (result.jsonRoot != null) ui.update { it.copy(expanded = setOf("$")) }
        result.jsonError?.let { e -> _events.trySend(CodeEvent.ScrollTo(e.line - 1)) }
    }

    fun loadMore() {
        val r = reader ?: return
        viewModelScope.launch {
            val (more, spans) = withContext(io) { val l = r.next(CHUNK); l to withContext(default) { SyntaxHighlighter.highlight(l, content.value.language) } }
            content.update { it.copy(lines = it.lines + more, spans = it.spans + spans, hasMore = !r.finished) }
            if (ui.value.query.isNotEmpty()) setQuery(ui.value.query)
        }
    }

    fun setMode(m: CodeMode) = ui.update { it.copy(mode = m, selectedPath = null) }
    fun toggleNode(p: String) = ui.update { it.copy(expanded = if (p in it.expanded) it.expanded - p else it.expanded + p) }
    fun selectNode(p: String) = ui.update { it.copy(selectedPath = if (it.selectedPath == p) null else p) }
    fun expandAll() { content.value.jsonRoot?.let { r -> ui.update { it.copy(expanded = JsonTree.containerPaths(r)) } } }
    fun collapseAll() = ui.update { it.copy(expanded = setOf("$")) }

    fun toggleFind() = ui.update { if (it.findOpen) it.copy(findOpen = false, query = "", matches = emptyList()) else it.copy(findOpen = true) }

    fun setQuery(q: String) {
        val lines = content.value.lines
        viewModelScope.launch {
            val found = withContext(default) {
                if (q.isEmpty()) emptyList() else buildList {
                    lines.forEachIndexed { i, l ->
                        var from = 0
                        while (true) { val at = l.indexOf(q, from, ignoreCase = true); if (at < 0 || size >= MAX_MATCHES) break; add(FindMatch(i, at, at + q.length)); from = at + q.length.coerceAtLeast(1) }
                    }
                }
            }
            ui.update { it.copy(query = q, matches = found, currentMatch = 0) }
            found.firstOrNull()?.let { _events.trySend(CodeEvent.ScrollTo(it.line)) }
        }
    }

    fun stepMatch(delta: Int) {
        val u = ui.value; if (u.matches.isEmpty()) return
        val next = (u.currentMatch + delta + u.matches.size) % u.matches.size
        ui.update { it.copy(currentMatch = next) }
        _events.trySend(CodeEvent.ScrollTo(u.matches[next].line))
    }

    fun setCursor(line: Int, col: Int) = ui.update { it.copy(cursorLine = line, cursorCol = col.coerceAtLeast(1)) }
    fun openGoto(open: Boolean) = ui.update { it.copy(gotoOpen = open, menuOpen = false) }
    fun goTo(line: Int) {
        val n = content.value.lines.size
        if (line in 1..n) { setCursor(line, 1); _events.trySend(CodeEvent.ScrollTo(line - 1)) }
        openGoto(false)
    }
    fun openMenu(open: Boolean) = ui.update { it.copy(menuOpen = open) }
    fun openEncoding(open: Boolean) = ui.update { it.copy(encodingOpen = open, menuOpen = false) }

    fun setEncoding(label: String) {
        ui.update { it.copy(encodingOpen = false, query = "", matches = emptyList()) }
        content.update { it.copy(loading = true) }
        viewModelScope.launch { load(forced = label) }
    }
    fun openDisplay(open: Boolean) = ui.update { it.copy(displayOpen = open) }

    fun copyAll() { _events.trySend(CodeEvent.Copy(content.value.lines.joinToString("\n"))); openMenu(false) }
    fun copyLine() { val s = state.value; _events.trySend(CodeEvent.Copy(content.value.lines.getOrNull(s.cursorLine - 1).orEmpty())) }
    fun copyTreePath() { state.value.selectedPath?.let { _events.trySend(CodeEvent.Copy(it)) } }
    fun copyTreeValue() {
        val s = state.value; val p = s.selectedPath ?: return
        _events.trySend(CodeEvent.Copy(s.treeRows.firstOrNull { it.path == p }?.summary.orEmpty().trim('"')))
    }

    fun setDisplay(size: Int = state.value.prefs.codeFontSize, theme: CodeTheme = state.value.prefs.codeTheme, wrap: Boolean = state.value.prefs.codeWrap,
                   lineNumbers: Boolean = state.value.prefs.codeLineNumbers, guides: Boolean = state.value.prefs.codeIndentGuides) {
        viewModelScope.launch { userData.setCodeDisplay(size, theme, wrap, lineNumbers, guides) }
    }

    internal companion object {
        val ENCODINGS = linkedMapOf(
            "UTF-8" to "UTF-8", "Windows-1252" to "windows-1252", "ISO-8859-1" to "ISO-8859-1",
            "Shift JIS" to "Shift_JIS", "GBK" to "GBK", "UTF-16" to "UTF-16", "EUC-KR" to "EUC-KR", "Windows-1251" to "windows-1251",
        )
 const val LARGE_BYTES = 2L * 1024 * 1024; const val CHUNK = 5_000; const val MAX_MATCHES = 5_000 }
}
