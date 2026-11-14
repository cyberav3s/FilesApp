package com.cyberav3s.feature.code.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingIndicator
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.component.SettingsRow
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.docs.JsonKind
import com.cyberav3s.core.model.CodeTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.ui.openWithChooser
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.code.api.CodeRoute
import java.io.File
import java.text.NumberFormat

fun NavGraphBuilder.codeScreen(onBack: () -> Unit) {
    composable<CodeRoute> { CodeDestination(onBack) }
}

@Composable
internal fun CodeDestination(onBack: () -> Unit, vm: CodeViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    val copied = stringResource(R.string.msg_copied)
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is CodeEvent.ScrollTo -> list.animateScrollToItem(e.line.coerceAtLeast(0))
                is CodeEvent.Copy -> { (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", e.text)); com.cyberav3s.core.designsystem.component.FilesMessages.show(context, copied) }
            }
        }
    }
    val palette = paletteFor(state.prefs.codeTheme)
    val c = state.content
    val colors = FilesTheme.colors

    Column(Modifier.fillMaxSize().background(palette.bg)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilesIconButton(FilesIcons.Back, stringResource(R.string.code_back), onBack, tint = Color.White)
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            c.language?.let { Text(it.id.take(4).uppercase(), Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.bodySmall, color = Color.White) }
            Row(Modifier.padding(start = 8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilesIcon(FilesIcons.LockRound, null, Modifier.size(12.dp), tint = Color.White)
                Text(stringResource(R.string.code_read_only), style = MaterialTheme.typography.bodySmall, color = Color.White)
            }
            FilesIconButton(FilesIcons.More, stringResource(R.string.code_more), { vm.openMenu(true) }, tint = Color.White)
        }

        when {
            c.loading -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { FilesLoadingIndicator() }
            c.failed -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Text(stringResource(R.string.msg_load_failed), color = Color.White) }
            c.binary -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    FilesHero(FilesIcons.Code, stringResource(R.string.binary_title), stringResource(R.string.binary_body))
                    FilesPrimaryButton(stringResource(R.string.binary_open_with), { context.openWithChooser(FileItem(vm.path, c.name, false, 0, 0)) }, Modifier.padding(horizontal = 56.dp))
                    FilesTextButton(stringResource(R.string.binary_view_as_text), { vm.openEncoding(true) }, Modifier.padding(top = 8.dp))
                }
            }
            else -> {
                if (c.language?.id == "json" && (c.jsonRoot != null || c.jsonError != null)) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ControlChip(FilesIcons.Code, stringResource(R.string.mode_raw), { vm.setMode(CodeMode.Raw) }, selected = state.mode == CodeMode.Raw)
                        if (c.jsonRoot != null) ControlChip(FilesIcons.Tree, stringResource(R.string.mode_tree), { vm.setMode(CodeMode.Tree) }, selected = state.mode == CodeMode.Tree)
                    }
                }
                c.jsonError?.let { e -> FilesBanner(FilesIcons.Warning, stringResource(R.string.json_invalid, e.line, e.column, e.message.orEmpty()), Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                if (c.large) FilesBanner(FilesIcons.Info, stringResource(R.string.large_banner, NumberFormat.getIntegerInstance().format(c.lines.size)), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                if (state.findOpen) FindBar(state, vm)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (state.mode == CodeMode.Tree && c.jsonRoot != null) JsonTreeView(state, vm, palette) else CodeLines(state, vm, palette, list)
                }
            }
        }

        if (!c.loading && !c.binary && !c.failed) {
            Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.06f)).navigationBarsPadding().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val ln = state.cursorLine; val col = state.cursorCol
                Text(
                    if (c.hasMore) stringResource(R.string.code_status_partial, ln, col, c.charset, NumberFormat.getIntegerInstance().format(c.lines.size)) else stringResource(R.string.code_status, ln, col, c.charset),
                    Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.encoding_title)) { vm.openEncoding(true) },
                    style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                FilesIconButton(FilesIcons.Search, stringResource(R.string.code_find), vm::toggleFind, tint = if (state.findOpen) colors.brand else Color.White)
                FilesIconButton(FilesIcons.Wrap, stringResource(R.string.code_wrap), { vm.setDisplay(wrap = !state.prefs.codeWrap) }, tint = if (state.prefs.codeWrap) colors.brand else Color.White)
                FilesIconButton(FilesIcons.Copy, stringResource(R.string.code_copy), vm::copyLine, tint = Color.White)
                FilesIconButton(FilesIcons.Tune, stringResource(R.string.code_display), { vm.openDisplay(true) }, tint = Color.White)
            }
        }
    }

    if (state.encodingOpen) FilesBottomSheet({ vm.openEncoding(false) }) {
        SheetTitle(stringResource(R.string.encoding_title))
        Text(stringResource(R.string.encoding_detected, c.detectedCharset), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        CodeViewModel.ENCODINGS.keys.forEach { label ->
            SettingsRow(
                label, { vm.setEncoding(label) }, subtitle = stringResource(encodingHint(label)),
                trailing = if (label == c.charset && !c.binary) ({ FilesIcon(FilesIcons.Check, null, Modifier.size(20.dp), tint = colors.brand) }) else null,
            )
        }
    }

    if (state.menuOpen) FilesBottomSheet({ vm.openMenu(false) }) {
        SheetRow(stringResource(R.string.menu_copy_all), vm::copyAll, icon = FilesIcons.Copy)
        SheetRow(stringResource(R.string.menu_go_to_line), { vm.openGoto(true) }, icon = FilesIcons.Lines)
        SheetRow(stringResource(R.string.encoding_title), { vm.openEncoding(true) }, icon = FilesIcons.TextFields)
        SheetRow(stringResource(R.string.menu_share), { vm.openMenu(false); context.shareFiles(listOf(vm.path)) }, icon = FilesIcons.Share)
        SheetRow(stringResource(R.string.menu_open_with), { vm.openMenu(false); if (!context.openWithChooser(FileItem(vm.path, c.name, false, 0, 0))) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.msg_cant_open) }, icon = FilesIcons.OpenWith)
    }
    if (state.gotoOpen) GotoDialog(c.lines.size, vm)
    if (state.displayOpen) DisplaySheet(state, vm)
}

@Composable
private fun FindBar(state: CodeUiState, vm: CodeViewModel) {
    val colors = FilesTheme.colors
    var text by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(state.query)) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.weight(1f)) {
            FilesTextField(text, { text = it; vm.setQuery(it.text) }, error = null)
        }
        Text(
            if (state.query.isEmpty()) "" else if (state.matches.isEmpty()) stringResource(R.string.code_find_none) else stringResource(R.string.code_find_count, state.currentMatch + 1, state.matches.size),
            style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(horizontal = 4.dp),
        )
        FilesIconButton(FilesIcons.ChevronDown, stringResource(R.string.code_find_next), { vm.stepMatch(1) }, tint = Color.White)
        FilesIconButton(FilesIcons.Close, stringResource(R.string.code_find_close), vm::toggleFind, tint = Color.White)
    }
}

@Composable
private fun CodeLines(state: CodeUiState, vm: CodeViewModel, p: CodePalette, list: LazyListState) {
    val prefs = state.prefs; val c = state.content
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = prefs.codeFontSize.sp, lineHeight = (prefs.codeFontSize * 1.5f).sp, color = p.text)
    val charW = remember(prefs.codeFontSize) { measurer.measure("M", style).size.width.toFloat().coerceAtLeast(1f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val h = rememberScrollState()
    val maxLen = remember(c.lines.size) { c.lines.maxOfOrNull { it.length.coerceAtMost(2000) } ?: 0 }
    val contentWidth = with(density) { ((maxLen + 4) * charW).toDp() }
    val gutterW = with(density) { (c.lines.size.toString().length.coerceAtLeast(2) * charW).toDp() + 20.dp }
    val matchesByLine = remember(state.matches) { state.matches.withIndex().groupBy { it.value.line } }
    val errLine = c.jsonError?.line?.minus(1)
    val setCursor by rememberUpdatedState(vm::setCursor)

    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(c.lines) { i, line ->
            val hits = matchesByLine[i]?.map { (idx, m) -> (m.start until m.end) to (idx == state.currentMatch) }.orEmpty()
            val text = remember(line, c.spans.getOrNull(i), p, hits) { styledLine(line, c.spans.getOrNull(i).orEmpty(), p, hits) }
            val lead = line.takeWhile { it == ' ' }.length
            Row(Modifier.fillMaxWidth().background(if (i == errLine) p.error else if (i + 1 == state.cursorLine) p.currentLine else Color.Transparent)) {
                if (prefs.codeLineNumbers) Text("${i + 1}", Modifier.width(gutterW).padding(end = 12.dp), style = style.copy(color = p.gutter), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                else Box(Modifier.width(12.dp))
                val codeMod = (if (prefs.codeWrap) Modifier.weight(1f) else Modifier.weight(1f).horizontalScroll(h))
                Box(codeMod) {
                    Text(
                        text, style = style, softWrap = prefs.codeWrap,
                        modifier = (if (prefs.codeWrap) Modifier.fillMaxWidth() else Modifier.width(contentWidth))
                            .pointerInput(i, charW) { detectTapGestures { o -> setCursor(i + 1, (o.x / charW).toInt() + 1) } }
                            .then(if (prefs.codeIndentGuides && lead >= 2) Modifier.drawBehind { var k = 4; while (k <= lead) { val x = k * charW - charW * 0.3f; drawLine(p.guide, Offset(x, 0f), Offset(x, size.height), 1f); k += 4 } } else Modifier),
                    )
                }
            }
        }
        if (c.hasMore) item {
            FilesPrimaryButton(stringResource(R.string.large_load_more, "5,000"), vm::loadMore, Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun JsonTreeView(state: CodeUiState, vm: CodeViewModel, p: CodePalette) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ControlChip(FilesIcons.ChevronDown, stringResource(R.string.tree_expand_all), vm::expandAll)
            ControlChip(FilesIcons.ChevronRight, stringResource(R.string.tree_collapse_all), vm::collapseAll)
            if (state.selectedPath != null) {
                ControlChip(FilesIcons.Copy, stringResource(R.string.tree_copy_path), vm::copyTreePath)
                ControlChip(FilesIcons.Copy, stringResource(R.string.tree_copy_value), vm::copyTreeValue)
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(state.treeRows, key = { _, r -> r.path }) { _, row ->
                val selected = row.path == state.selectedPath
                Row(
                    Modifier.fillMaxWidth().height(36.dp).background(if (selected) p.currentLine else Color.Transparent)
                        .clickable(role = Role.Button) { if (row.expandable) vm.toggleNode(row.path); vm.selectNode(row.path) }
                        .padding(start = (12 + row.depth * 16).dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (row.expandable) FilesIcon(if (row.expanded) FilesIcons.ChevronDown else FilesIcons.ChevronRight, null, Modifier.size(16.dp), tint = p.gutter) else Box(Modifier.size(16.dp))
                    Text(row.key.orEmpty(), style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = p.property))
                    Text(":", style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = p.gutter))
                    Text(
                        row.summary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = when (row.kind) { JsonKind.String -> p.string; JsonKind.Number -> p.number; JsonKind.Bool -> p.keyword; JsonKind.Null -> p.comment; JsonKind.Container -> p.gutter }),
                    )
                }
            }
        }
    }
}

@Composable
private fun GotoDialog(total: Int, vm: CodeViewModel) {
    var value by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val n = value.text.toIntOrNull()
    FilesDialog(
        onDismissRequest = { vm.openGoto(false) }, title = stringResource(R.string.goto_title), body = stringResource(R.string.goto_body, total),
        content = { FilesTextField(value, { v -> value = v.copy(text = v.text.filter { it.isDigit() }.take(9)) }, onDone = { n?.let(vm::goTo) }, focusRequester = focus) },
        actions = {
            DialogButton(stringResource(R.string.goto_cancel), { vm.openGoto(false) })
            DialogButton(stringResource(R.string.goto_go), { n?.let(vm::goTo) }, style = DialogButtonStyle.Primary, enabled = n != null && n in 1..total)
        },
    )
}

@Composable
private fun DisplaySheet(state: CodeUiState, vm: CodeViewModel) {
    val prefs = state.prefs; val colors = FilesTheme.colors
    FilesBottomSheet({ vm.openDisplay(false) }) {
        SheetTitle(stringResource(R.string.display_title))
        Text(stringResource(R.string.display_font_size, prefs.codeFontSize), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
        FilesSlider((prefs.codeFontSize - 10) / 10f, { vm.setDisplay(size = 10 + (it * 10).toInt()) }, Modifier.padding(vertical = 8.dp))
        Text(stringResource(R.string.display_theme), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(CodeTheme.FilesDark to R.string.theme_files_dark, CodeTheme.HighContrast to R.string.theme_high_contrast, CodeTheme.Mono to R.string.theme_mono)
                .forEach { (t, l) -> ControlChip(FilesIcons.Palette, stringResource(l), { vm.setDisplay(theme = t) }, selected = prefs.codeTheme == t) }
        }
        listOf(
            Triple(R.string.code_wrap, prefs.codeWrap) { v: Boolean -> vm.setDisplay(wrap = v) },
            Triple(R.string.display_line_numbers, prefs.codeLineNumbers) { v: Boolean -> vm.setDisplay(lineNumbers = v) },
            Triple(R.string.display_indent_guides, prefs.codeIndentGuides) { v: Boolean -> vm.setDisplay(guides = v) },
        ).forEach { (label, on, set) ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                FilesSwitch(on, set)
            }
        }
    }
}

private fun encodingHint(label: String) = when (label) {
    "UTF-8" -> R.string.encoding_utf8
    "Windows-1252" -> R.string.encoding_western
    "ISO-8859-1" -> R.string.encoding_latin1
    "Shift JIS" -> R.string.encoding_japanese
    "GBK" -> R.string.encoding_chinese
    "UTF-16" -> R.string.encoding_utf16
    "EUC-KR" -> R.string.encoding_korean
    else -> R.string.encoding_cyrillic
}
