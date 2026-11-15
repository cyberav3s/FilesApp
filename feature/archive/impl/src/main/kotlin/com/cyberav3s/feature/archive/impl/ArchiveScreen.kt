package com.cyberav3s.feature.archive.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingIndicator
import com.cyberav3s.core.designsystem.component.FilesLoadingState
import com.cyberav3s.feature.archive.api.ArchiveFormatsRoute
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.archive.ArchiveEntry
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.Breadcrumb
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.openFileExternally
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.archive.api.ArchiveRoute
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun NavGraphBuilder.archiveScreen(
    onBack: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onPickFolder: () -> Unit,
    onFreeUpSpace: () -> Unit,
    onShowFormats: () -> Unit = {},
) {
    composable<ArchiveRoute> { ArchiveDestination(onBack, onOpenFile, onPickFolder, onFreeUpSpace, onShowFormats) }
    composable<ArchiveFormatsRoute> { SupportedFormatsScreen(onBack) }
}


@Composable
internal fun ArchiveDestination(
    onBack: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onPickFolder: () -> Unit,
    onFreeUpSpace: () -> Unit,
    onShowFormats: () -> Unit = {},
    vm: ArchiveViewModel = hiltViewModel(),
) {
    val partPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::supplyPart) }
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val colors = FilesTheme.colors
    val selecting = state.selection.isNotEmpty()
    BackHandler(enabled = selecting || state.dir.isNotEmpty()) { if (selecting) vm.clearSelection() else vm.up() }

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            when (e) {
                is ArchiveEvent.OpenFile -> onOpenFile(e.item)
                is ArchiveEvent.Share -> context.shareFiles(e.paths)
                ArchiveEvent.PickFolder -> onPickFolder()
                ArchiveEvent.FreeUpSpace -> onFreeUpSpace()
                ArchiveEvent.Extracted -> onBack()
                ArchiveEvent.Busy -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.msg_busy)
                ArchiveEvent.OpenFailed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.msg_open_failed)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            if (selecting) {
                Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilesIconButton(FilesIcons.Close, stringResource(R.string.arc_clear_selection), vm::clearSelection)
                    Text(pluralStringResource(R.plurals.arc_selected, state.selection.size, state.selection.size), Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                }
            } else FilesTopBar(state.name, { if (!vm.up()) onBack() }, stringResource(R.string.arc_back)) {
                if (state.listing?.details?.image != null) FilesIconButton(FilesIcons.Info, stringResource(R.string.iso_details), { vm.showImageDetails(true) })
                FilesIconButton(FilesIcons.More, stringResource(R.string.arc_more), { menu = true })
            }

            when (val s = state.status) {
                ArchiveStatus.Loading -> FilesLoadingState()
                ArchiveStatus.Corrupt -> Box(Modifier.fillMaxSize().padding(bottom = 64.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        FilesHero(FilesIcons.Warning, stringResource(R.string.corrupt_title), stringResource(R.string.corrupt_body))
                        FilesPrimaryButton(stringResource(R.string.corrupt_retry), { vm.open(null) }, Modifier.padding(horizontal = 56.dp))
                        val salvage = com.cyberav3s.core.model.ArchiveFormat.forName(state.name).let { it == com.cyberav3s.core.model.ArchiveFormat.Rar || it == com.cyberav3s.core.model.ArchiveFormat.Zip }
                        if (salvage) FilesSecondaryButton(stringResource(R.string.arc_extract_available), vm::extractAvailable, Modifier.padding(horizontal = 56.dp))
                    }
                }
                is ArchiveStatus.MissingParts -> MissingPartsPage(state.name, s, onChoose = { partPicker.launch(arrayOf("*/*")) }, onExtractAvailable = vm::extractAvailable)
                is ArchiveStatus.NeedsPassword -> Unit
                is ArchiveStatus.Ready -> if (s.listing.details.single != null) {
                    SingleFilePage(state, s.listing, vm)
                } else {
                    if (!selecting) {
                        val crumbs = buildList { add(state.name.substringBefore('.')); state.dir.split('/').filter { it.isNotEmpty() }.forEach { add(it) } }
                        Breadcrumb(crumbs, { i -> vm.openDir(crumbs.drop(1).take(i).joinToString("/")) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                    }
                    if (state.children.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = 64.dp), Alignment.Center) { FilesHero(FilesIcons.FolderRound, stringResource(R.string.arc_empty_title), stringResource(R.string.arc_empty_body)) }
                    else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = if (selecting) 120.dp else 16.dp)) {
                        items(state.children, key = { it.path }) { e ->
                            val item = FileItem(e.path, e.name, e.isDirectory, e.size, e.modifiedMillis, childCount = if (e.isDirectory) s.listing.itemCountIn(e.path) else null)
                            FileRow(item, onClick = { if (selecting) vm.toggle(e.path) else if (e.isDirectory) vm.openDir(e.path) else vm.openEntry(e) }, selected = e.path in state.selection, onLongClick = { vm.toggle(e.path) })
                        }
                    }
                    if (!selecting) Box(Modifier.fillMaxWidth().background(colors.bgApp).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
                        FilesPrimaryButton(stringResource(R.string.arc_extract_all), vm::openExtract)
                    }
                }
            }
        }

        if (selecting) FilesActionBar(
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
            items = buildList {
                add(ActionBarItem(FilesIcons.Extract, stringResource(R.string.arc_extract), vm::openExtract))
                add(ActionBarItem(FilesIcons.Share, stringResource(R.string.arc_share), vm::shareSelected, enabled = state.children.filter { it.path in state.selection }.none { it.isDirectory }))
                add(ActionBarItem(FilesIcons.Info, stringResource(R.string.arc_info), { state.children.firstOrNull { it.path in state.selection }?.let(vm::showInfo) }, enabled = state.selection.size == 1))
            },
        )
        if (state.opening) Box(Modifier.fillMaxSize().background(colors.scrim), Alignment.Center) {
            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FilesLoadingIndicator(size = 24.dp)
                Text(stringResource(R.string.arc_opening), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            }
        }
    }

    (state.status as? ArchiveStatus.NeedsPassword)?.let { PasswordDialog(it.wrong, vm::open, onBack) }

    if (state.extractOpen) FilesBottomSheet(vm::closeExtract) {
        SheetTitle(stringResource(R.string.extract_title))
        val need = vm.requiredBytes()
        Text(
            if (state.selection.isEmpty()) stringResource(R.string.extract_what_all, formatFileSize(need)) else pluralStringResource(R.plurals.extract_what_selected, state.selection.size, state.selection.size, formatFileSize(need)),
            Modifier.padding(top = 4.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary,
        )
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = vm::pickFolder).background(colors.chip).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilesIcon(FilesIcons.FolderRound, null, Modifier.size(24.dp), tint = colors.textPrimary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.extract_destination), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                Text(state.destination, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
        }
        val free = remember(state.destination) { vm.freeAtDestination() }
        val fits = need <= free
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilesIcon(if (fits) FilesIcons.Done else FilesIcons.Warning, null, Modifier.size(22.dp), tint = if (fits) colors.brand else colors.danger)
            Text(
                stringResource(if (fits) R.string.extract_space_ok else R.string.extract_space_low, formatFileSize(free)),
                Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = if (fits) colors.textSecondary else colors.danger,
            )
        }
        FilesPrimaryButton(stringResource(R.string.extract_confirm), vm::confirmExtract, Modifier.padding(top = 24.dp, bottom = 8.dp))
    }
    state.lowSpace?.let { (need, free) ->
        FilesDialog(
            onDismissRequest = { vm.closeExtract() }, title = stringResource(R.string.space_title), body = stringResource(R.string.space_body, formatFileSize(need), formatFileSize(free)),
            actions = {
                DialogButton(stringResource(R.string.space_change), vm::pickFolder)
                DialogButton(stringResource(R.string.space_free_up), vm::freeUpSpace, style = DialogButtonStyle.Primary)
            },
        )
    }
    state.info?.let { e -> InfoSheet(e) { vm.showInfo(null) } }
    if (state.imageDetails) state.listing?.details?.image?.let { ImageDetailsSheet(it) { vm.showImageDetails(false) } }
    if (menu) FilesBottomSheet({ menu = false }) {
        SheetTitle(state.name)
        SheetRow(stringResource(R.string.arc_extract_all), { menu = false; vm.openExtract() }, icon = FilesIcons.Extract)
        SheetRow(stringResource(R.string.formats_title), { menu = false; onShowFormats() }, icon = FilesIcons.Info)
    }
}

@Composable
private fun InfoSheet(e: ArchiveEntry, onDismiss: () -> Unit) {
    val colors = FilesTheme.colors
    @Composable fun Line(value: String, label: String) = Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
    }
    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.info_title))
        Line(e.name, stringResource(R.string.info_name))
        Line(formatFileSize(e.size), stringResource(R.string.info_size))
        if (e.compressedSize > 0) Line(formatFileSize(e.compressedSize), stringResource(R.string.info_packed))
        if (e.modifiedMillis > 0) Line(DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT).format(Instant.ofEpochMilli(e.modifiedMillis).atZone(ZoneId.systemDefault())), stringResource(R.string.info_modified))
        Line("/" + e.path, stringResource(R.string.arc_info_path))
    }
}

@Composable
private fun PasswordDialog(wrong: Boolean, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(wrong) { busy = false }
    FilesDialog(
        onDismissRequest = onCancel, dismissible = false, title = stringResource(R.string.password_title), body = stringResource(R.string.password_body),
        content = { FilesTextField(value, { value = it }, password = true, error = if (wrong) stringResource(R.string.password_wrong) else null, onDone = { if (value.text.isNotEmpty()) { busy = true; onSubmit(value.text) } }) },
        actions = {
            DialogButton(stringResource(R.string.password_cancel), onCancel)
            DialogButton(stringResource(R.string.password_unlock), { busy = true; onSubmit(value.text) }, style = DialogButtonStyle.Primary, enabled = value.text.isNotEmpty() && !busy)
        },
    )
}


@Composable
private fun ColumnScope.SingleFilePage(state: ArchiveUiState, listing: com.cyberav3s.core.archive.ArchiveListing, vm: ArchiveViewModel) {
    val colors = FilesTheme.colors
    val single = listing.details.single ?: return
    LaunchedEffect(single.innerName) { vm.previewSingle() }
    val lines = state.preview
    Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
            lines != null && lines.isNotEmpty() -> {
                val gutter = lines.size.toString().length
                val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                LazyColumn(
                    Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                ) {
                    itemsIndexed(lines) { i, line ->
                        Row {
                            Text((i + 1).toString().padStart(gutter), Modifier.padding(end = 12.dp), style = mono, color = colors.textTertiary)
                            Text(line, softWrap = false, style = mono, color = colors.textPrimary)
                        }
                    }
                }
            }
            state.previewFailed || lines != null -> Box(Modifier.fillMaxSize().padding(bottom = 48.dp), Alignment.Center) {
                FilesHero(FilesIcons.Extract, single.innerName, stringResource(R.string.single_preview_unavailable))
            }
            else -> FilesLoadingState()
        }
    }
    Box(Modifier.fillMaxWidth().background(colors.bgApp).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
        FilesPrimaryButton(stringResource(R.string.single_extract, single.innerName), vm::openExtract)
    }
}

@Composable
private fun ColumnScope.MissingPartsPage(name: String, s: ArchiveStatus.MissingParts, onChoose: () -> Unit, onExtractAvailable: () -> Unit) {
    val colors = FilesTheme.colors
    val rar = com.cyberav3s.core.model.ArchiveFormat.forName(name) == com.cyberav3s.core.model.ArchiveFormat.Rar
    val missing = s.parts.firstOrNull { !it.present }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        FilesHero(
            FilesIcons.Warning,
            stringResource(if (rar) R.string.parts_rar_title else R.string.parts_zip_title),
            if (rar) stringResource(R.string.parts_rar_body, missing?.name.orEmpty()) else pluralStringResource(R.plurals.parts_zip_body, s.parts.size, s.parts.size),
        )
        Spacer(Modifier.height(24.dp))
        s.parts.forEach { p ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                FilesIcon(if (p.present) FilesIcons.Done else FilesIcons.Error, null, Modifier.size(20.dp), tint = if (p.present) colors.brand else colors.danger)
                Spacer(Modifier.width(12.dp))
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(if (p.present) R.string.parts_found else R.string.parts_not_found), style = MaterialTheme.typography.bodySmall, color = if (p.present) colors.textTertiary else colors.danger)
            }
        }
    }
    Column(Modifier.navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FilesPrimaryButton(stringResource(if (rar) R.string.parts_choose_rar else R.string.parts_choose), onChoose)
        if (rar && s.listing != null) FilesSecondaryButton(stringResource(R.string.arc_extract_available), onExtractAvailable)
    }
}

@Composable
private fun ImageDetailsSheet(img: com.cyberav3s.core.archive.DiskImageInfo, onDismiss: () -> Unit) {
    val colors = FilesTheme.colors
    @Composable fun Line(label: String, value: String) = Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
    }
    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.iso_details))
        img.volumeLabel?.let { Line(stringResource(R.string.iso_label), it) }
        Line(stringResource(R.string.iso_fs), img.fileSystems.joinToString(" + "))
        Line(stringResource(R.string.iso_bootable), if (img.bootable) stringResource(R.string.iso_yes_detail, img.bootDetail.orEmpty()) else stringResource(R.string.iso_no))
        img.createdMillis?.let { Line(stringResource(R.string.iso_created), DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))) }
        img.publisher?.let { Line(stringResource(R.string.iso_publisher), it) }
        Line(stringResource(R.string.info_size), formatFileSize(img.sizeBytes))
    }
}

@Composable
internal fun SupportedFormatsScreen(onBack: () -> Unit) {
    val colors = FilesTheme.colors
    data class Row5(val format: String, val browse: Boolean, val extract: Boolean, val create: Boolean, val password: String?)
    val rows = listOf(
        Row5("ZIP", true, true, true, "AES‑256"), Row5("7z", true, true, true, "AES‑256"), Row5("RAR", true, true, false, null),
        Row5("TAR", true, true, true, null), Row5("GZ", true, true, true, null), Row5("BZ2", true, true, true, null),
        Row5("XZ", true, true, true, null), Row5("ZST", true, true, false, null), Row5("LZ4", true, true, false, null),
        Row5("LZMA / LZ", true, true, false, null), Row5("Z", true, true, false, null), Row5("ISO / IMG", true, true, false, null),
        Row5("DMG / UDF", true, true, false, null), Row5("CAB / WIM", true, true, false, null), Row5("ARJ / LZH", true, true, false, null),
        Row5("DEB / RPM", true, true, false, null), Row5("CPIO / XAR", true, true, false, null), Row5("JAR / WAR", true, true, false, null),
    )
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(stringResource(R.string.formats_title), onBack, stringResource(R.string.arc_back))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            @Composable fun Cell(text: String, weight: Float, header: Boolean = false, accent: Boolean = false) =
                Text(text, Modifier.padding(vertical = 12.dp).then(Modifier), style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    color = when { header -> colors.textTertiary; accent -> colors.brand; text == "—" -> colors.textTertiary; else -> colors.textPrimary })
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1.1f)) { Cell(stringResource(R.string.formats_format), 1f, header = true) }
                listOf(R.string.formats_browse, R.string.formats_extract, R.string.formats_create).forEach { Box(Modifier.weight(1f)) { Cell(stringResource(it), 1f, header = true) } }
                Box(Modifier.weight(1.3f)) { Cell(stringResource(R.string.formats_password), 1f, header = true) }
            }
            rows.forEach { r ->
                Row(Modifier.fillMaxWidth().background(colors.bgApp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1.1f)) { Cell(r.format, 1f) }
                    listOf(r.browse, r.extract, r.create).forEach { ok -> Box(Modifier.weight(1f)) { Cell(if (ok) "✓" else "—", 1f, accent = ok) } }
                    Box(Modifier.weight(1.3f)) { Cell(r.password ?: "—", 1f) }
                }
            }
            Text(stringResource(R.string.formats_note), Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
    }
}
