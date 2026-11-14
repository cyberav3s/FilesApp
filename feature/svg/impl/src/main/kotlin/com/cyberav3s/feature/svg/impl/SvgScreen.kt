package com.cyberav3s.feature.svg.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import android.app.WallpaperManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.docs.Span
import com.cyberav3s.core.docs.TokenKind
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.svg.api.SvgRoute

fun NavGraphBuilder.svgScreen(onBack: () -> Unit) {
    composable<SvgRoute> {
        val vm: SvgViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        LaunchedEffect(vm) {
            vm.events.collect { e ->
                val msg = when (e) {
                    is SvgEvent.Saved -> context.getString(R.string.svg_saved, e.path.substringAfterLast('/'))
                    SvgEvent.WallpaperSet -> context.getString(R.string.svg_wallpaper_set)
                    SvgEvent.Failed -> context.getString(R.string.svg_failed)
                }
                com.cyberav3s.core.designsystem.component.FilesMessages.show(context, msg)
            }
        }
        SvgScreen(state, vm, onBack, onShare = { context.shareFiles(listOf(state.path)) })
    }
}

@Composable
internal fun SvgScreen(state: SvgUiState, vm: SvgViewModel?, onBack: () -> Unit, onShare: () -> Unit) {
    val colors = FilesTheme.colors
    var zoom by remember { mutableIntStateOf(100) }
    var progress by remember { mutableFloatStateOf(0f) }
    var seek by remember { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(state.name, onBack, stringResource(R.string.svg_back)) {
            if (state.content is SvgContent.Ready) FilesIconButton(FilesIcons.Info, stringResource(R.string.svg_details), { vm?.show(SvgSheet.Details) })
        }
        when (val c = state.content) {
            SvgContent.Loading -> Box(Modifier.weight(1f)) { FilesLoadingState() }
            is SvgContent.Invalid -> if (state.tab == SvgTab.Code) {
                Tabs(state.tab, vm, Modifier.align(Alignment.CenterHorizontally))
                Source(vm, Modifier.weight(1f))
            } else Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FilesHero(FilesIcons.Error, stringResource(R.string.svg_invalid_title), stringResource(R.string.svg_invalid_body))
                    Spacer(Modifier.height(32.dp))
                    if (c.source.isNotEmpty()) FilesPrimaryButton(stringResource(R.string.svg_view_source), { vm?.setTab(SvgTab.Code) }, Modifier.padding(horizontal = 56.dp))
                }
            }
            is SvgContent.Ready -> {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (state.tab == SvgTab.Preview && !state.scriptWarning) {
                        Backdrop(state, Modifier.fillMaxSize())
                        var nativeFailed by remember(c.sanitized) { mutableStateOf(false) }
                        if (!c.info.animated && !nativeFailed) {
                            StaticSvgPreview(c.sanitized, onZoom = { zoom = it }, onFailed = { nativeFailed = true }, modifier = Modifier.fillMaxSize())
                        } else SvgPreview(
                            svg = c.sanitized, animated = c.info.animated, durationSeconds = c.info.animationSeconds,
                            playing = state.playing, speed = state.speed,
                            onZoom = { zoom = it }, onProgress = { progress = it }, seekTo = seek,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (zoom > 105) {
                            Text("$zoom%", Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).clip(CircleShape).background(colors.surface).padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                        } else if (c.info.animated) {
                            Playback(state.playing, state.speed, progress, { vm?.togglePlay() }, { vm?.cycleSpeed() }, { seek = it; progress = it },
                                Modifier.align(Alignment.BottomCenter).padding(start = 32.dp, end = 32.dp, bottom = 16.dp))
                        }
                    } else if (state.tab == SvgTab.Code) {
                        Source(vm, Modifier.fillMaxSize().padding(top = 56.dp))
                    }
                    Tabs(state.tab, vm, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                }
                BottomActions(onBackground = { vm?.show(SvgSheet.Background) }, onExport = { vm?.show(SvgSheet.Export) }, onWallpaper = { vm?.show(SvgSheet.Wallpaper) }, onShare = onShare)
            }
        }
    }
    if (vm != null) Sheets(state, vm)
}

@Composable
private fun Tabs(tab: SvgTab, vm: SvgViewModel?, modifier: Modifier) {
    val colors = FilesTheme.colors
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(colors.surface).padding(3.dp)) {
        listOf(SvgTab.Preview to R.string.svg_preview, SvgTab.Code to R.string.svg_code).forEach { (t, label) ->
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(if (t == tab) colors.surfaceHigh else Color.Transparent)
                    .clickable(role = Role.Tab) { vm?.setTab(t) }.padding(horizontal = 18.dp, vertical = 6.dp),
            ) { Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (t == tab) colors.textPrimary else colors.textTertiary) }
        }
    }
}

@Composable
private fun Backdrop(state: SvgUiState, modifier: Modifier) {
    when (state.background) {
        SvgBackground.Transparent -> Canvas(modifier.background(Color(0xFF2A2A2A))) {
            val cell = 12.dp.toPx(); val c2 = Color(0xFF3A3A3A)
            var y = 0f; var row = 0
            while (y < size.height) {
                var x = if (row % 2 == 0) 0f else cell
                while (x < size.width) { drawRect(c2, Offset(x, y), Size(cell, cell)); x += cell * 2 }
                y += cell; row++
            }
        }
        SvgBackground.Dark -> Box(modifier.background(Color(0xFF0A0A0A)))
        SvgBackground.Light -> Box(modifier.background(Color.White))
        SvgBackground.Custom -> Box(modifier.background(Color(state.customColor)))
    }
}

@Composable
private fun Playback(playing: Boolean, speed: Float, progress: Float, onToggle: () -> Unit, onSpeed: () -> Unit, onSeek: (Float) -> Unit, modifier: Modifier) {
    val colors = FilesTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp).clip(CircleShape).background(colors.surface).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilesIconButton(if (playing) FilesIcons.Pause else FilesIcons.Play, stringResource(if (playing) R.string.svg_pause else R.string.svg_play), onToggle, iconSize = 20.dp)
        com.cyberav3s.core.designsystem.component.FilesSlider(progress, onSeek, Modifier.weight(1f))
        Text(
            if (speed == speed.toInt().toFloat()) "${speed.toInt()}x" else "${speed}x",
            Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onSpeed).padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = colors.textSecondary,
        )
    }
}

@Composable
private fun Source(vm: SvgViewModel?, modifier: Modifier) {
    val colors = FilesTheme.colors
    val lines = vm?.codeLines.orEmpty()
    val gutter = lines.size.toString().length
    LazyColumn(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        itemsIndexed(lines) { i, (text, spans) ->
            Row {
                Text((i + 1).toString().padStart(gutter), Modifier.width((gutter * 9 + 12).dp), style = CodeStyle, color = colors.textTertiary)
                Text(annotate(text, spans), style = CodeStyle, color = colors.textPrimary, softWrap = false)
            }
        }
    }
}

private val CodeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp)

private fun annotate(text: String, spans: List<Span>): AnnotatedString = buildAnnotatedString {
    append(text)
    spans.forEach { s ->
        val c = when (s.kind) {
            TokenKind.Tag -> Color(0xFF60A5FA); TokenKind.Attribute -> Color(0xFFF59E0B); TokenKind.String -> Color(0xFF34D399)
            TokenKind.Comment -> Color(0xFF7D7D7D); TokenKind.Number -> Color(0xFFF472B6); TokenKind.Keyword -> Color(0xFFC084FC)
            else -> null
        }
        if (c != null && s.start < s.end && s.end <= text.length) addStyle(SpanStyle(color = c), s.start, s.end)
    }
}

@Composable
private fun BottomActions(onBackground: () -> Unit, onExport: () -> Unit, onWallpaper: () -> Unit, onShare: () -> Unit) {
    val colors = FilesTheme.colors
    Row(Modifier.fillMaxWidth().background(colors.bgApp).navigationBarsPadding().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(
            Triple(FilesIcons.GridBg, R.string.svg_background, onBackground), Triple(FilesIcons.Download, R.string.svg_export_png, onExport),
            Triple(FilesIcons.Wallpaper, R.string.svg_wallpaper, onWallpaper), Triple(FilesIcons.Share, R.string.svg_share, onShare),
        ).forEach { (icon, label, click) ->
            Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = click).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                FilesIcon(icon, null, Modifier.size(22.dp), tint = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary)
            }
        }
    }
}

@Composable
private fun Sheets(state: SvgUiState, vm: SvgViewModel) {
    val colors = FilesTheme.colors
    val dismiss = { vm.show(null) }
    val ready = state.content as? SvgContent.Ready
    when (state.sheet) {
        SvgSheet.Background -> FilesBottomSheet(dismiss) {
            SheetTitle(stringResource(R.string.svg_background))
            SheetRow(stringResource(R.string.svg_bg_transparent), { vm.setBackground(SvgBackground.Transparent); dismiss() }, icon = FilesIcons.GridBg, selected = state.background == SvgBackground.Transparent)
            SheetRow(stringResource(R.string.svg_bg_dark), { vm.setBackground(SvgBackground.Dark); dismiss() }, selected = state.background == SvgBackground.Dark)
            SheetRow(stringResource(R.string.svg_bg_light), { vm.setBackground(SvgBackground.Light); dismiss() }, selected = state.background == SvgBackground.Light)
            Text(stringResource(R.string.svg_bg_custom), Modifier.padding(top = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(0xFF2563EB, 0xFFDB2777, 0xFF16A34A, 0xFFF59E0B, 0xFF7C3AED, 0xFF6B7280).forEach { c ->
                    val selected = state.background == SvgBackground.Custom && state.customColor == c
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(c)).border(if (selected) 3.dp else 0.dp, colors.textPrimary, CircleShape)
                        .clickable(role = Role.RadioButton) { vm.setBackground(SvgBackground.Custom, c); dismiss() })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        SvgSheet.Export -> ExportSheet(ready, dismiss) { f, px, transparent -> vm.export(f, px, transparent) }
        SvgSheet.Details -> if (ready != null) FilesBottomSheet(dismiss) {
            SheetTitle(stringResource(R.string.svg_details))
            val i = ready.info
            val dims = buildString {
                if (i.width != null && i.height != null) append("${fmt(i.width!!)} × ${fmt(i.height!!)}")
                i.viewBox?.let { vb -> if (isNotEmpty()) append(" "); append("(viewBox ${vb.joinToString(" ") { fmt(it) }})") }
                if (isEmpty()) append("—")
            }
            Detail(formatFileSize(ready.sizeBytes), stringResource(R.string.svg_d_size))
            Detail(dims, stringResource(R.string.svg_d_dimensions))
            Detail(stringResource(R.string.svg_d_elements_value, i.shapeCount, i.gradientCount), stringResource(R.string.svg_d_elements))
            Detail(stringResource(if (i.hasScripts) R.string.svg_yes_blocked else R.string.svg_no), stringResource(R.string.svg_d_scripts))
            if (i.animated) Detail(stringResource(R.string.svg_yes), stringResource(R.string.svg_d_animated))
            Detail(state.path.substringBeforeLast('/'), stringResource(R.string.svg_d_location))
        }
        SvgSheet.Wallpaper -> FilesBottomSheet(dismiss) {
            SheetTitle(stringResource(R.string.svg_wallpaper))
            SheetRow(stringResource(R.string.svg_wp_home), { vm.setWallpaper(WallpaperManager.FLAG_SYSTEM) }, icon = FilesIcons.Home)
            SheetRow(stringResource(R.string.svg_wp_lock), { vm.setWallpaper(WallpaperManager.FLAG_LOCK) }, icon = FilesIcons.LockRound)
            SheetRow(stringResource(R.string.svg_wp_both), { vm.setWallpaper(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) }, icon = FilesIcons.Wallpaper)
        }
        null -> Unit
    }
    if (state.scriptWarning) {
        FilesDialog(
            onDismissRequest = {},
            title = stringResource(R.string.svg_scripts_title),
            body = stringResource(R.string.svg_scripts_body),
            actions = {
                DialogButton(stringResource(R.string.svg_open_source), { vm.acceptScripts(); vm.setTab(SvgTab.Code) })
                DialogButton(stringResource(R.string.svg_continue), vm::acceptScripts, style = DialogButtonStyle.Primary)
            },
        )
    }
}

@Composable
private fun ExportSheet(ready: SvgContent.Ready?, onDismiss: () -> Unit, onExport: (ExportFormat, Int, Boolean) -> Unit) {
    val colors = FilesTheme.colors
    var format by remember { mutableStateOf(ExportFormat.Png) }
    var size by remember { mutableIntStateOf(1024) }
    var custom by remember { mutableStateOf<TextFieldValue?>(null) }
    var transparent by remember { mutableStateOf(true) }
    val px = custom?.text?.toIntOrNull()?.coerceIn(16, 8192) ?: size
    val aspect = ready?.info?.aspect ?: 1f
    val (w, h) = if (aspect >= 1f) px to (px / aspect).toInt() else (px * aspect).toInt() to px
    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.svg_export_title))
        Label(stringResource(R.string.svg_format))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportFormat.entries.forEach { f -> Chip(f.ext.uppercase(), format == f) { format = f } }
        }
        Label(stringResource(R.string.svg_size))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(512, 1024, 2048).forEach { s -> Chip("$s px", custom == null && size == s) { size = s; custom = null } }
            Chip(stringResource(R.string.svg_custom), custom != null) { custom = TextFieldValue(px.toString()) }
        }
        custom?.let { v -> FilesTextField(v, { nv -> custom = nv.copy(text = nv.text.filter(Char::isDigit).take(4)) }, Modifier.padding(top = 8.dp), suffix = "px") }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.svg_keep_transparent), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                color = if (format.alpha) colors.textPrimary else colors.textTertiary)
            FilesSwitch(transparent && format.alpha, if (format.alpha) ({ transparent = it }) else null)
        }
        FilesPrimaryButton(stringResource(R.string.svg_export_button, w, h), { onExport(format, px, transparent) })
        Spacer(Modifier.height(8.dp))
    }
}

@Composable private fun Label(text: String) =
    Text(text, Modifier.padding(top = 12.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textSecondary)

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).background(colors.surfaceHigh).border(1.dp, if (selected) colors.brand else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium, color = colors.textPrimary,
    )
}

@Composable
private fun Detail(value: String, label: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(value, style = MaterialTheme.typography.bodyLarge, color = FilesTheme.colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = FilesTheme.colors.textTertiary)
    }
}

private fun fmt(f: Float) = if (f == f.toInt().toFloat()) f.toInt().toString() else "%.1f".format(f)
