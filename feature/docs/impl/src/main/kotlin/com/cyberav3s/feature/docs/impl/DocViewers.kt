package com.cyberav3s.feature.docs.impl

import android.graphics.Bitmap
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxHeight
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.docs.Slide
import com.cyberav3s.core.model.ReaderTheme
import com.cyberav3s.core.model.UserData
import java.io.File
import java.text.NumberFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val invert = ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))

internal data class PdfSelection(val page: Int, val anchor: Int, val focus: Int) {
    val range: IntRange get() = minOf(anchor, focus)..maxOf(anchor, focus)
}

@Composable
internal fun PdfViewer(
    session: PdfSession,
    night: Boolean,
    list: LazyListState,
    zoomed: Boolean,
    onToggleZoom: () -> Unit,
    query: String = "",
    currentHit: Pair<Int, Int>? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var selection by androidx.compose.runtime.remember(session) { androidx.compose.runtime.mutableStateOf<PdfSelection?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF1A1A1A))) {
        val density = LocalDensity.current
        val pageW = (constraints.maxWidth * if (zoomed) 2f else 1f).toInt()
        val renderW = pageW.coerceAtMost(2400)
        val h = rememberScrollState()
        Box(Modifier.fillMaxSize().then(if (zoomed) Modifier.horizontalScroll(h) else Modifier)) {
            LazyColumn(state = list, modifier = Modifier.width(with(density) { pageW.toDp() }).fillMaxHeight(), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(session.pageCount, key = { it }) { i ->
                    PdfPage(
                        session, i, renderW, night, onToggleZoom, query,
                        currentNth = currentHit?.takeIf { it.first == i }?.second,
                        selection = selection?.takeIf { it.page == i },
                        onSelection = { selection = it },
                    )
                }
            }
        }
        selection?.let { sel ->
            com.cyberav3s.core.designsystem.component.FilesActionBar(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
                items = listOf(
                    com.cyberav3s.core.designsystem.component.ActionBarItem(FilesIcons.Copy, androidx.compose.ui.res.stringResource(R.string.pdf_copy), {
                        scope.launch {
                            val text = session.pageText(context, sel.page).text
                            val r = sel.range
                            if (r.first in text.indices) clipboard.setText(AnnotatedString(text.substring(r.first, minOf(r.last + 1, text.length)).trim()))
                            selection = null
                        }
                    }),
                    com.cyberav3s.core.designsystem.component.ActionBarItem(FilesIcons.Check, androidx.compose.ui.res.stringResource(R.string.pdf_select_page), {
                        scope.launch {
                            val len = session.pageText(context, sel.page).text.length
                            if (len > 0) selection = PdfSelection(sel.page, 0, len - 1)
                        }
                    }),
                    com.cyberav3s.core.designsystem.component.ActionBarItem(FilesIcons.Close, androidx.compose.ui.res.stringResource(R.string.pdf_done), { selection = null }),
                ),
            )
        }
    }
}

@Composable
private fun PdfPage(
    session: PdfSession,
    index: Int,
    widthPx: Int,
    night: Boolean,
    onDoubleTap: () -> Unit,
    query: String,
    currentNth: Int?,
    selection: PdfSelection?,
    onSelection: (PdfSelection?) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val brand = FilesTheme.colors.brand
    val bmp by produceState<Bitmap?>(null, index, widthPx) { value = runCatching { session.render(index, widthPx) }.getOrNull() }
    var layer by androidx.compose.runtime.remember(index) { androidx.compose.runtime.mutableStateOf<PageText?>(null) }
    val needLayer = query.isNotBlank() || selection != null
    LaunchedEffect(needLayer, index) { if (needLayer && layer == null) layer = withContext(Dispatchers.IO) { session.pageText(context, index) } }
    val hits = androidx.compose.runtime.remember(layer, query) { layer?.find(query).orEmpty() }
    val knownRatio by produceState<Float?>(null, index) { value = runCatching { session.pageRatio(index) }.getOrNull() }
    val ratio = knownRatio ?: bmp?.let { it.width.toFloat() / it.height } ?: 0.707f
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val currentSelection = androidx.compose.runtime.rememberUpdatedState(selection)
    val currentOnSelection = androidx.compose.runtime.rememberUpdatedState(onSelection)
    var pageSize by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(ratio).background(if (night) Color.Black else Color.White)
            .onSizeChanged { pageSize = it }
            .pointerInput(index) { detectTapGestures(onDoubleTap = { onDoubleTap() }, onTap = { currentOnSelection.value(null) }) }
            .pointerInput(index) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { o ->
                        val fx = o.x / size.width; val fy = o.y / size.height
                        scope.launch {
                            val p = layer ?: withContext(Dispatchers.IO) { session.pageText(context, index) }.also { layer = it }
                            val i = p.indexAt(fx, fy)
                            if (i >= 0) { val w = p.wordAt(i); currentOnSelection.value(PdfSelection(index, w.first, w.last)) }
                        }
                    },
                    onDrag = drag@{ change, _ ->
                        change.consume()
                        val p = layer ?: return@drag
                        val cur = currentSelection.value ?: return@drag
                        val i = p.indexAt(change.position.x / size.width, change.position.y / size.height)
                        if (i < 0) return@drag
                        val word = p.wordAt(cur.anchor)
                        currentOnSelection.value(
                            if (i >= word.first) PdfSelection(index, word.first, maxOf(i, word.last))
                            else PdfSelection(index, word.last, i),
                        )
                    },
                )
            },
    ) {
        bmp?.let { b ->
            val image = androidx.compose.runtime.remember(b) { b.asImageBitmap() }
            Image(image, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds, colorFilter = if (night) ColorFilter.colorMatrix(invert) else null)
        }
        val l = layer
        if (l != null && (hits.isNotEmpty() || selection != null)) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                fun mark(range: IntRange, color: Color) {
                    for (i in range) {
                        if (i !in l.text.indices || !l.hasBox(i)) continue
                        drawRect(
                            color,
                            topLeft = androidx.compose.ui.geometry.Offset(l.left(i) * size.width, l.top(i) * size.height),
                            size = androidx.compose.ui.geometry.Size((l.right(i) - l.left(i)) * size.width, (l.bottom(i) - l.top(i)) * size.height),
                        )
                    }
                }
                hits.forEachIndexed { n, r -> mark(r, if (n == currentNth) Color(0x99FF9800) else Color(0x55FFEB3B)) }
                selection?.let { mark(it.range, brand.copy(alpha = 0.3f)) }
            }
        }
        val sel = selection
        if (l != null && sel != null && pageSize.width > 0) {
            val boxed = sel.range.filter { it in l.text.indices && l.hasBox(it) }
            if (boxed.isNotEmpty()) {
                val first = boxed.first(); val last = boxed.last()
                SelectionHandle(
                    anchorPx = androidx.compose.ui.geometry.Offset(l.left(first) * pageSize.width, l.bottom(first) * pageSize.height),
                    start = true, color = brand, pageSize = pageSize,
                    onMove = { x, y ->
                        val i = l.indexAt(x, y)
                        val end = currentSelection.value?.range?.last ?: last
                        if (i in 0..end) currentOnSelection.value(PdfSelection(index, i, end))
                    },
                )
                SelectionHandle(
                    anchorPx = androidx.compose.ui.geometry.Offset(l.right(last) * pageSize.width, l.bottom(last) * pageSize.height),
                    start = false, color = brand, pageSize = pageSize,
                    onMove = { x, y ->
                        val i = l.indexAt(x, y)
                        val begin = currentSelection.value?.range?.first ?: first
                        if (i >= begin) currentOnSelection.value(PdfSelection(index, begin, i))
                    },
                )
            }
        }
    }
}

private val HandleTouch = 44.dp
private val HandleDot = 18.dp

@Composable
private fun SelectionHandle(
    anchorPx: androidx.compose.ui.geometry.Offset,
    start: Boolean,
    color: Color,
    pageSize: androidx.compose.ui.unit.IntSize,
    onMove: (Float, Float) -> Unit,
) {
    val density = LocalDensity.current
    val touch = with(density) { HandleTouch.toPx() }
    val currentAnchor = androidx.compose.runtime.rememberUpdatedState(anchorPx)
    val currentSize = androidx.compose.runtime.rememberUpdatedState(pageSize)
    val currentMove = androidx.compose.runtime.rememberUpdatedState(onMove)
    Box(
        Modifier
            .offset { androidx.compose.ui.unit.IntOffset((anchorPx.x - touch / 2).toInt(), anchorPx.y.toInt()) }
            .size(HandleTouch)
            .pointerInput(start) {
                var pos = androidx.compose.ui.geometry.Offset.Zero
                detectDragGestures(
                    onDragStart = { pos = currentAnchor.value - androidx.compose.ui.geometry.Offset(0f, 6.dp.toPx()) },
                    onDrag = { change, amount ->
                        change.consume()
                        pos += amount
                        val sz = currentSize.value
                        if (sz.width > 0 && sz.height > 0) currentMove.value(pos.x / sz.width, pos.y / sz.height)
                    },
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(HandleDot, HandleDot + 6.dp)) {
            val r = HandleDot.toPx() / 2
            drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(size.width / 2 - 1.dp.toPx(), 0f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), 6.dp.toPx()))
            drawCircle(color, radius = r, center = androidx.compose.ui.geometry.Offset(size.width / 2, 6.dp.toPx() + r - 2.dp.toPx()))
        }
    }
}

@Composable
internal fun ThumbnailSheet(session: PdfSession, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val colors = FilesTheme.colors
    FilesBottomSheet(onDismiss) {
        SheetTitle(androidx.compose.ui.res.stringResource(R.string.pages_title))
        LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 440.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(count = session.pageCount) { i ->
                val bmp by produceState<Bitmap?>(null, i) { value = runCatching { session.render(i, 220) }.getOrNull() }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(6.dp)).background(Color.White).border(if (i == current) 2.dp else 0.dp, if (i == current) colors.brand else Color.Transparent, RoundedCornerShape(6.dp)).clickable { onPick(i) }) {
                        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                    }
                    Text("${i + 1}", style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                }
            }
        }
    }
}

private fun annotated(runs: List<RunSpan>, rc: ReaderColors, query: String): AnnotatedString = buildAnnotatedString {
    runs.forEach { r ->
        withStyle(SpanStyle(
            fontWeight = if (r.bold) FontWeight.Bold else null, fontStyle = if (r.italic) FontStyle.Italic else null,
            fontFamily = if (r.code) FontFamily.Monospace else null, background = if (r.code) rc.codeBg else Color.Unspecified,
            color = if (r.link != null) Color(0xFF3B82F6) else Color.Unspecified, textDecoration = if (r.link != null) TextDecoration.Underline else null,
        )) { append(r.text) }
    }
    if (query.isNotEmpty()) { val t = toString(); var i = 0; while (true) { i = t.indexOf(query, i, ignoreCase = true); if (i < 0) break; addStyle(SpanStyle(background = rc.highlight), i, i + query.length); i += query.length } }
}

@Composable
internal fun ReflowViewer(blocks: List<RBlock>, rc: ReaderColors, fontSize: Int, family: FontFamily, list: LazyListState, query: String, currentBlock: Int?) {
    val base = androidx.compose.ui.text.TextStyle(fontFamily = family, fontSize = fontSize.sp, lineHeight = (fontSize * 1.55f).sp, color = rc.text)
    LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(blocks) { i, b ->
            val mod = if (i == currentBlock) Modifier.background(rc.highlight.copy(alpha = 0.18f), RoundedCornerShape(6.dp)) else Modifier
            Box(mod) {
                when (b) {
                    is RBlock.Heading -> Text(annotated(b.runs, rc, query), style = base.copy(fontSize = (fontSize * when (b.level) { 1 -> 1.6f; 2 -> 1.35f; 3 -> 1.15f; else -> 1.05f }).sp, lineHeight = (fontSize * 2f).sp, fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 8.dp))
                    is RBlock.Para -> Text(annotated(b.runs, rc, query), style = base)
                    is RBlock.Bullet -> Row(Modifier.padding(start = (b.indent * 16).dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (b.number != null) "${b.number}." else "•", style = base); Text(annotated(b.runs, rc, query), style = base, modifier = Modifier.weight(1f))
                    }
                    is RBlock.Quote -> Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) { Box(Modifier.width(3.dp).fillMaxHeight().background(rc.rule)); Text(annotated(b.runs, rc, query), style = base.copy(fontStyle = FontStyle.Italic, color = rc.secondary), modifier = Modifier.padding(start = 12.dp)) }
                    is RBlock.Code -> Text(b.text, style = base.copy(fontFamily = FontFamily.Monospace, fontSize = (fontSize * 0.9f).sp), modifier = Modifier.fillMaxWidth().background(rc.codeBg, RoundedCornerShape(8.dp)).horizontalScroll(rememberScrollState()).padding(12.dp))
                    is RBlock.Table -> Column(Modifier.fillMaxWidth().border(1.dp, rc.rule)) {
                        b.rows.forEach { row -> Row(Modifier.fillMaxWidth()) { row.forEach { cell -> Text(cell, Modifier.weight(1f).border(0.5.dp, rc.rule).padding(8.dp), style = base.copy(fontSize = (fontSize * 0.9f).sp)) } } }
                    }
                    RBlock.Rule -> Box(Modifier.fillMaxWidth().height1().background(rc.rule))
                    RBlock.Spacer -> Box(Modifier.size((fontSize / 2).dp))
                }
            }
        }
    }
}
private fun Modifier.height1() = this.then(Modifier.heightIn(min = 1.dp, max = 1.dp))

@Composable
internal fun SourceText(text: String, rc: ReaderColors, fontSize: Int) {
    val lines = androidx.compose.runtime.remember(text) { text.lines() }
    LazyColumn(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()), contentPadding = PaddingValues(16.dp)) {
        items(lines.size) { i -> Text(lines[i], style = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = (fontSize - 2).sp, color = rc.text), softWrap = false) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GridViewer(body: DocBody.Grid, sheetIndex: Int, onSheet: (Int) -> Unit, query: String, currentRow: Int?, list: LazyListState) {
    val sheet = body.sheets.getOrNull(sheetIndex) ?: return
    val colors = FilesTheme.colors
    val h = rememberScrollState()
    val cell = 112.dp
    fun cellText(c: String, bold: Boolean, hit: Boolean) = @Composable {
        Text(c, Modifier.width(cell).background(if (hit) Color(0x55FBBF24) else Color.Transparent).padding(horizontal = 10.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Column(Modifier.fillMaxSize()) {
        if (sheet.truncated) FilesBanner(FilesIcons.Info, androidx.compose.ui.res.stringResource(R.string.truncated_banner, NumberFormat.getIntegerInstance().format(sheet.rows.size), sheet.rows.maxOfOrNull { it.size } ?: 0), Modifier.padding(12.dp))
        LazyColumn(state = list, modifier = Modifier.weight(1f)) {
            stickyHeader {
                sheet.rows.firstOrNull()?.let { head ->
                    Row(Modifier.fillMaxWidth().background(colors.surface)) {
                        Text("#", Modifier.width(44.dp).padding(10.dp), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                        Row(Modifier.horizontalScroll(h)) { head.forEach { cellText(it, true, false)() } }
                    }
                }
            }
            itemsIndexed(sheet.rows) { r, row ->
                if (r == 0) return@itemsIndexed
                val rowHit = query.isNotEmpty() && row.any { it.contains(query, true) }
                Row(Modifier.fillMaxWidth().background(if (r == currentRow) colors.surfaceHigh else Color.Transparent)) {
                    Text("${r + 1}", Modifier.width(44.dp).padding(10.dp), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                    Row(Modifier.horizontalScroll(h)) { row.forEach { c -> cellText(c, false, rowHit && c.contains(query, true))() } }
                }
            }
        }
        if (body.sheets.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).background(colors.surface).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            body.sheets.forEachIndexed { i, s -> com.cyberav3s.core.designsystem.component.ControlChip(FilesIcons.Table, s.name, { onSheet(i) }, selected = i == sheetIndex) }
        }
    }
}

@Composable
internal fun SlidesViewer(slides: List<Slide>, pager: PagerState, showNotes: Boolean, rc: ReaderColors) {
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            val s = slides[i]
            Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) {
                Column(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(rc.codeBg).border(1.dp, rc.rule, RoundedCornerShape(12.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.title, style = MaterialTheme.typography.titleLarge, color = rc.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { s.lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = rc.text) } }
                }
            }
        }
        if (showNotes) Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).background(rc.codeBg).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(androidx.compose.ui.res.stringResource(R.string.notes_title), style = MaterialTheme.typography.labelMedium, color = rc.secondary)
            Text(slides.getOrNull(pager.currentPage)?.notes?.ifBlank { null } ?: androidx.compose.ui.res.stringResource(R.string.notes_none), style = MaterialTheme.typography.bodyMedium, color = rc.text)
        }
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(slides) { i, s ->
                Box(Modifier.size(88.dp, 50.dp).clip(RoundedCornerShape(6.dp)).background(rc.codeBg).border(if (i == pager.currentPage) 2.dp else 1.dp, if (i == pager.currentPage) FilesTheme.colors.brand else rc.rule, RoundedCornerShape(6.dp)).clickable { scope.launch { pager.animateScrollToPage(i) } }.padding(6.dp)) {
                    Text(s.title.ifBlank { "${i + 1}" }, style = MaterialTheme.typography.bodySmall, color = rc.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun themedCopy(src: File, prefs: UserData, rc: ReaderColors): String {
    fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
    val family = when (prefs.readerFont) { com.cyberav3s.core.model.ReaderFont.Sans -> "sans-serif"; com.cyberav3s.core.model.ReaderFont.Serif -> "serif"; com.cyberav3s.core.model.ReaderFont.Mono -> "monospace" }
    val css = "<style>html,body{background:${hex(rc.bg)}!important;color:${hex(rc.text)}!important;}body{font-family:$family!important;font-size:${prefs.readerFontSize}px!important;line-height:1.6!important;padding:16px!important;}a{color:#3B82F6!important;}img,svg,video{max-width:100%!important;height:auto!important;}</style>"
    val text = src.readText()
    val idx = text.indexOf("</head>", ignoreCase = true)
    val out = if (idx >= 0) text.substring(0, idx) + css + text.substring(idx) else css + text
    val target = File(src.parentFile, ".files_themed_" + src.name)
    target.writeText(out)
    return "file://" + target.path
}

@Composable
internal fun WebViewer(body: DocBody.Web, chapter: Int, prefs: UserData, rc: ReaderColors, query: String, onWeb: (WebView) -> Unit, onFind: (Int, Int) -> Unit) {
    val target: File? = if (body.isEpub) body.chapters.getOrNull(chapter)?.file else File(body.url.removePrefix("file://"))
    val url by produceState<String?>(null, target, prefs.readerTheme, prefs.readerFont, prefs.readerFontSize) {
        value = withContext(Dispatchers.IO) { if (target == null) null else if (body.isEpub) runCatching { themedCopy(target, prefs, rc) }.getOrElse { "file://" + target.path } else "file://" + target.path }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = true
                settings.allowContentAccess = false
                settings.blockNetworkLoads = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "file"
                }
                setFindListener { active, total, _ -> onFind(active, total) }
                onWeb(this)
            }
        },
        update = { v ->
            if (body.isEpub) v.setBackgroundColor(rc.bg.toArgb())
            url?.let { if (v.url != it) v.loadUrl(it) }
            if (query.isNotEmpty()) v.findAllAsync(query) else v.clearMatches()
        },
        onRelease = { it.destroy() },
    )
}
