package com.cyberav3s.feature.docs.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingIndicator
import androidx.compose.ui.res.pluralStringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.webkit.WebView
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.ReaderFont
import com.cyberav3s.core.model.ReaderTheme
import com.cyberav3s.core.ui.openWithChooser
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.docs.api.DocumentRoute
import java.io.File
import java.text.NumberFormat
import kotlinx.coroutines.launch

fun NavGraphBuilder.documentScreen(onBack: () -> Unit) {
    composable<DocumentRoute> { DocsDestination(onBack) }
}

internal class ReaderColors(val bg: Color, val text: Color, val secondary: Color, val codeBg: Color, val rule: Color, val highlight: Color)

internal fun readerColors(t: ReaderTheme) = when (t) {
    ReaderTheme.Dark -> ReaderColors(Color(0xFF0A0A0A), Color(0xFFE5E5E5), Color(0xFF9CA3AF), Color(0xFF171717), Color(0xFF2D2D2D), Color(0x66FBBF24))
    ReaderTheme.Sepia -> ReaderColors(Color(0xFFF4ECD8), Color(0xFF4A3B2A), Color(0xFF8A7560), Color(0xFFE9DFC6), Color(0xFFD8CBAE), Color(0x88F59E0B))
    ReaderTheme.Light -> ReaderColors(Color.White, Color(0xFF111111), Color(0xFF6B7280), Color(0xFFF3F4F6), Color(0xFFE5E7EB), Color(0x88FBBF24))
}

internal fun readerFamily(f: ReaderFont) = when (f) { ReaderFont.Sans -> FontFamily.SansSerif; ReaderFont.Serif -> FontFamily.Serif; ReaderFont.Mono -> FontFamily.Monospace }

private class Tool(val icon: Int, val label: String, val selected: Boolean = false, val onClick: () -> Unit)
private enum class DocSheet { More, Bookmarks, Display, Outline, Pages, Slides, Contents }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DocsDestination(onBack: () -> Unit, vm: DocsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    val body = state.body
    val prefs = state.prefs
    val colors = FilesTheme.colors
    val rc = readerColors(prefs.readerTheme)
    val reader = body is DocBody.Reflow || body is DocBody.Web || body is DocBody.Slides
    val bg = if (reader) rc.bg else colors.bgApp
    val fg = if (reader) rc.text else colors.textPrimary
    val sub = if (reader) rc.secondary else colors.textSecondary

    var sheet by remember { mutableStateOf<DocSheet?>(null) }
    var gotoOpen by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var webFind by remember { mutableStateOf(0 to 0) }
    var zoomed by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val slidePager = rememberPagerState(pageCount = { (body as? DocBody.Slides)?.slides?.size ?: 0 })
    val current = when (body) { is DocBody.Slides -> slidePager.currentPage; is DocBody.Web -> state.chapter; else -> listState.firstVisibleItemIndex }
    val pageCount = when (body) {
        is DocBody.Pdf -> body.session.pageCount
        is DocBody.Reflow -> body.blocks.size
        is DocBody.Grid -> body.sheets.getOrNull(state.sheet)?.rows?.size ?: 0
        is DocBody.Slides -> body.slides.size
        is DocBody.Web -> body.chapters.size
        else -> 0
    }

    fun goTo(i: Int) { scope.launch { when (body) { is DocBody.Slides -> slidePager.animateScrollToPage(i); is DocBody.Web -> vm.setChapter(i); is DocBody.Grid -> listState.animateScrollToItem((i - 1).coerceAtLeast(0)); else -> listState.animateScrollToItem(i.coerceAtLeast(0)) } } }
    LaunchedEffect(state.currentMatch, state.matches) { state.matches.getOrNull(state.currentMatch)?.let(::goTo) }

    val copyDone = stringResource(R.string.msg_copied)
    val bookmarkAdded = stringResource(R.string.bookmark_added)
    val cantOpen = stringResource(R.string.msg_cant_open)
    val item = remember(vm.path) { FileItem(vm.path, state.name, false, 0, 0) }

    val tools = ArrayList<Tool>(); var status = ""
    val searchTool = Tool(FilesIcons.Search, stringResource(R.string.tool_search), state.findOpen) { vm.toggleFind() }
    when (body) {
        is DocBody.Pdf -> {
            status = stringResource(R.string.status_page, current + 1, body.session.pageCount)
            tools += searchTool; tools += Tool(FilesIcons.Grid, stringResource(R.string.tool_pages)) { sheet = DocSheet.Pages }; tools += Tool(FilesIcons.NightMode, stringResource(R.string.tool_night), state.night) { vm.toggleNight() }
        }
        is DocBody.Reflow -> {
            val chars = remember(body) { body.blocks.sumOf { it.plain.length } }
            status = when (body.kind) {
                ReflowKind.Docx -> { val pages = (chars / 2800).coerceAtLeast(1) + 1; val before = body.blocks.take(current).sumOf { it.plain.length }; stringResource(R.string.status_page, (before / 2800 + 1).coerceAtMost(pages), pages) }
                ReflowKind.Text -> stringResource(R.string.status_text)
                ReflowKind.Markdown -> stringResource(if (state.showSource) R.string.status_markdown_source else R.string.status_markdown)
            }
            tools += searchTool
            if (body.blocks.any { it is RBlock.Heading }) tools += Tool(FilesIcons.Lines, stringResource(R.string.tool_outline)) { sheet = DocSheet.Outline }
            if (body.kind == ReflowKind.Markdown) tools += Tool(FilesIcons.Code, stringResource(R.string.tool_source), state.showSource) { vm.toggleSource() }
            tools += Tool(FilesIcons.TextFields, stringResource(R.string.tool_display)) { sheet = DocSheet.Display }
        }
        is DocBody.Grid -> {
            val sheetData = body.sheets.getOrNull(state.sheet)
            status = stringResource(R.string.status_rows, NumberFormat.getIntegerInstance().format(sheetData?.rows?.size ?: 0), sheetData?.rows?.maxOfOrNull { it.size } ?: 0)
            tools += searchTool
        }
        is DocBody.Slides -> {
            status = stringResource(R.string.status_slide, current + 1, body.slides.size)
            tools += Tool(FilesIcons.Grid, stringResource(R.string.tool_slides)) { sheet = DocSheet.Slides }; tools += Tool(FilesIcons.Notes, stringResource(R.string.tool_notes), showNotes) { showNotes = !showNotes }
        }
        is DocBody.Web -> {
            status = if (body.isEpub) stringResource(R.string.status_chapter, state.chapter + 1, body.chapters.size) else stringResource(if (state.showSource) R.string.status_source else R.string.status_html)
            tools += searchTool
            if (body.isEpub) { tools += Tool(FilesIcons.Lines, stringResource(R.string.tool_contents)) { sheet = DocSheet.Contents }; tools += Tool(FilesIcons.Bookmark, stringResource(R.string.tool_bookmark)) { vm.addBookmark(state.chapter, context.getString(R.string.bookmark_label_chapter, state.chapter + 1)); com.cyberav3s.core.designsystem.component.FilesMessages.show(context, bookmarkAdded) }; tools += Tool(FilesIcons.TextFields, stringResource(R.string.tool_display)) { sheet = DocSheet.Display } }
            else tools += Tool(FilesIcons.Code, stringResource(R.string.tool_source), state.showSource) { vm.toggleSource() }
        }
        else -> Unit
    }

    Column(Modifier.fillMaxSize().background(bg)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilesIconButton(FilesIcons.Back, stringResource(R.string.doc_back), onBack, tint = fg)
            Text(state.name, Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.clip(CircleShape).background(sub.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilesIcon(FilesIcons.LockRound, null, Modifier.size(12.dp), tint = sub)
                Text(stringResource(R.string.doc_read_only), style = MaterialTheme.typography.bodySmall, color = sub)
            }
            FilesIconButton(FilesIcons.More, stringResource(R.string.doc_more), { sheet = DocSheet.More }, tint = fg)
        }

        if (state.findOpen && body !is DocBody.Unsupported) FindBar(state, vm, fg, sub, web, body is DocBody.Web, webFind)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (body) {
                DocBody.Loading -> FilesLoadingIndicator(Modifier.align(Alignment.Center))
                is DocBody.Pdf -> {
                    val hit = state.matches.getOrNull(state.currentMatch)?.let { page -> page to (state.currentMatch - state.matches.indexOf(page)) }
                    PdfViewer(body.session, state.night, listState, zoomed, { zoomed = !zoomed }, state.query, hit)
                }
                is DocBody.Reflow ->
                    if (state.showSource && body.source != null) SourceText(body.source, rc, prefs.readerFontSize)
                    else ReflowViewer(body.blocks, rc, prefs.readerFontSize, readerFamily(prefs.readerFont), listState, state.query, state.matches.getOrNull(state.currentMatch))
                is DocBody.Grid -> GridViewer(body, state.sheet, vm::setSheet, state.query, state.matches.getOrNull(state.currentMatch), listState)
                is DocBody.Slides -> SlidesViewer(body.slides, slidePager, showNotes, rc)
                is DocBody.Web ->
                    if (!body.isEpub && state.showSource) SourceText(state.source.orEmpty(), rc, prefs.readerFontSize)
                    else WebViewer(body, state.chapter, prefs, rc, state.query, onWeb = { web = it }, onFind = { a, t -> webFind = a to t })
                is DocBody.NeedsPassword -> Unit
                DocBody.Unsupported -> Box(Modifier.fillMaxSize().padding(bottom = 48.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        FilesHero(FilesIcons.Document, stringResource(R.string.unsupported_title), stringResource(R.string.unsupported_body))
                        FilesPrimaryButton(stringResource(R.string.open_with_other), { if (!context.openWithChooser(item)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, cantOpen) }, Modifier.padding(horizontal = 56.dp))
                    }
                }
                DocBody.Failed -> Box(Modifier.fillMaxSize().padding(bottom = 48.dp), Alignment.Center) { FilesHero(FilesIcons.Error, stringResource(R.string.docs_error_title), stringResource(R.string.docs_error_body)) }
            }
        }

        if (tools.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().background(sub.copy(alpha = 0.08f)).navigationBarsPadding().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    status, Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = body is DocBody.Pdf) { gotoOpen = true }.padding(vertical = 14.dp),
                    style = MaterialTheme.typography.labelMedium, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                tools.forEach { t -> FilesIconButton(t.icon, t.label, t.onClick, tint = if (t.selected) colors.brand else fg) }
            }
        }
    }

    (body as? DocBody.NeedsPassword)?.let { PasswordDialog(it.wrong, it.attemptsLeft, onSubmit = vm::submitPassword, onCancel = onBack) }
    if (gotoOpen && body is DocBody.Pdf) NumberDialog(stringResource(R.string.goto_page_title), stringResource(R.string.goto_page_body, body.session.pageCount), body.session.pageCount, { gotoOpen = false }) { goTo(it - 1); gotoOpen = false }

    when (sheet) {
        DocSheet.More -> FilesBottomSheet({ sheet = null }) {
            SheetRow(stringResource(R.string.menu_share), { sheet = null; context.shareFiles(listOf(vm.path)) }, icon = FilesIcons.Share)
            SheetRow(stringResource(R.string.menu_open_with), { sheet = null; if (!context.openWithChooser(item)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, cantOpen) }, icon = FilesIcons.OpenWith)
            if (body is DocBody.Pdf || body is DocBody.Reflow || body is DocBody.Grid || body is DocBody.Slides) {
                val label = when (body) { is DocBody.Pdf -> R.string.bookmark_label_page; is DocBody.Grid -> R.string.bookmark_label_row; is DocBody.Slides -> R.string.bookmark_label_slide; else -> R.string.bookmark_label_section }
                SheetRow(stringResource(R.string.menu_bookmark_here), { sheet = null; vm.addBookmark(current, context.getString(label, current + 1)); com.cyberav3s.core.designsystem.component.FilesMessages.show(context, bookmarkAdded) }, icon = FilesIcons.Bookmark)
            }
            SheetRow(stringResource(R.string.menu_bookmarks), { sheet = DocSheet.Bookmarks }, icon = FilesIcons.BookmarkFilled)
            if (body is DocBody.Pdf || body is DocBody.Web) SheetRow(stringResource(R.string.menu_print), { sheet = null; print(context, body, web, state.name) }, icon = FilesIcons.Print)
        }
        DocSheet.Bookmarks -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.menu_bookmarks))
            if (state.bookmarks.isEmpty()) Text(stringResource(R.string.bookmarks_empty), Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            state.bookmarks.forEach { b ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { sheet = null; b.locator.toIntOrNull()?.let(::goTo) }, verticalAlignment = Alignment.CenterVertically) {
                    Text(b.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    FilesIconButton(FilesIcons.Close, stringResource(R.string.bookmark_remove), { vm.removeBookmark(b.id) })
                }
            }
        }
        DocSheet.Display -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.display_title))
            Text(stringResource(R.string.display_font_size, prefs.readerFontSize), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
            FilesSlider((prefs.readerFontSize - 12) / 16f, { vm.setReader(size = 12 + (it * 16).toInt()) }, Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.display_theme), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ReaderTheme.Dark to R.string.theme_dark, ReaderTheme.Sepia to R.string.theme_sepia, ReaderTheme.Light to R.string.theme_light).forEach { (t, l) -> ControlChip(FilesIcons.Palette, stringResource(l), { vm.setReader(theme = t) }, selected = prefs.readerTheme == t) }
            }
            Text(stringResource(R.string.display_font), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ReaderFont.Sans to R.string.font_sans, ReaderFont.Serif to R.string.font_serif, ReaderFont.Mono to R.string.font_mono).forEach { (f, l) -> ControlChip(FilesIcons.TextFields, stringResource(l), { vm.setReader(font = f) }, selected = prefs.readerFont == f) }
            }
        }
        DocSheet.Outline -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.tool_outline))
            (body as? DocBody.Reflow)?.blocks?.withIndex()?.filter { it.value is RBlock.Heading }?.forEach { (i, b) ->
                val lvl = (b as RBlock.Heading).level
                SheetRow(b.plain, { sheet = null; goTo(i) }, modifier = Modifier.padding(start = ((lvl - 1) * 16).dp))
            }
        }
        DocSheet.Contents -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.tool_contents))
            (body as? DocBody.Web)?.chapters?.forEachIndexed { i, ch -> SheetRow(ch.title, { sheet = null; vm.setChapter(i) }, selected = state.chapter == i) }
        }
        DocSheet.Pages -> if (body is DocBody.Pdf) ThumbnailSheet(body.session, current, { sheet = null }) { sheet = null; goTo(it) }
        DocSheet.Slides -> FilesBottomSheet({ sheet = null }) {
            SheetTitle(stringResource(R.string.tool_slides))
            (body as? DocBody.Slides)?.slides?.forEachIndexed { i, s -> SheetRow("${i + 1}. ${s.title.ifBlank { "—" }}", { sheet = null; goTo(i) }, selected = current == i) }
        }
        null -> Unit
    }
}

@Composable
private fun FindBar(state: DocsUiState, vm: DocsViewModel, fg: Color, sub: Color, web: WebView?, isWeb: Boolean, webFind: Pair<Int, Int>) {
    var text by remember { mutableStateOf(TextFieldValue(state.query)) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f)) { FilesTextField(text, { text = it; vm.setQuery(it.text) }) }
        val total = if (isWeb) webFind.second else state.matches.size
        val active = if (isWeb) webFind.first + 1 else state.currentMatch + 1
        Text(if (state.query.isEmpty()) "" else if (total == 0) stringResource(R.string.find_none) else stringResource(R.string.find_count, active, total), style = MaterialTheme.typography.labelMedium, color = sub)
        FilesIconButton(FilesIcons.ChevronDown, stringResource(R.string.find_next), { if (isWeb) web?.findNext(true) else vm.stepMatch(1) }, tint = fg)
        FilesIconButton(FilesIcons.Close, stringResource(R.string.find_close), { web?.clearMatches(); vm.toggleFind() }, tint = fg)
    }
}

@Composable
internal fun NumberDialog(title: String, body: String, max: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val n = value.text.toIntOrNull()
    FilesDialog(
        onDismissRequest = onDismiss, title = title, body = body,
        content = { FilesTextField(value, { v -> value = v.copy(text = v.text.filter { it.isDigit() }.take(9)) }, onDone = { n?.let(onConfirm) }, focusRequester = focus) },
        actions = {
            DialogButton(stringResource(R.string.goto_cancel), onDismiss)
            DialogButton(stringResource(R.string.goto_go), { n?.let(onConfirm) }, style = DialogButtonStyle.Primary, enabled = n != null && n in 1..max)
        },
    )
}

@Composable
private fun PasswordDialog(wrong: Boolean, attemptsLeft: Int, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(wrong) { busy = false }
    FilesDialog(
        onDismissRequest = onCancel, dismissible = false, title = stringResource(R.string.password_title), body = stringResource(R.string.docs_password_body),
        content = { FilesTextField(value, { value = it }, password = true, error = when {
            !wrong -> null
            attemptsLeft <= 0 -> stringResource(R.string.password_no_attempts)
            else -> pluralStringResource(R.plurals.password_wrong_left, attemptsLeft, attemptsLeft)
        }, onDone = { if (value.text.isNotEmpty() && attemptsLeft > 0) { busy = true; onSubmit(value.text) } }) },
        actions = {
            DialogButton(stringResource(R.string.password_cancel), onCancel)
            DialogButton(stringResource(R.string.password_open), { busy = true; onSubmit(value.text) }, style = DialogButtonStyle.Primary, enabled = value.text.isNotEmpty() && !busy && attemptsLeft > 0)
        },
    )
}

private fun print(context: Context, body: DocBody, web: WebView?, name: String) {
    val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    when (body) {
        is DocBody.Pdf -> pm.print(name, FilePrintAdapter(body.session.file, name), PrintAttributes.Builder().build())
        is DocBody.Web -> web?.let { pm.print(name, it.createPrintDocumentAdapter(name), PrintAttributes.Builder().build()) }
        else -> Unit
    }
}

private class FilePrintAdapter(private val file: File, private val name: String) : PrintDocumentAdapter() {
    override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: android.os.CancellationSignal?, cb: LayoutResultCallback, extras: android.os.Bundle?) {
        cb.onLayoutFinished(PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN).build(), true)
    }
    override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: android.os.CancellationSignal?, cb: WriteResultCallback) {
        try { file.inputStream().use { i -> java.io.FileOutputStream(dest.fileDescriptor).use { o -> i.copyTo(o) } }; cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) } catch (e: Exception) { cb.onWriteFailed(e.message) }
    }
}
