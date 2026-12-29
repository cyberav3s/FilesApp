package com.cyberav3s.feature.browser.impl

import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import com.cyberav3s.core.designsystem.component.FilesSlider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileTypes
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.ViewMode
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.feature.browser.api.PickerKind
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun BrowserOverlays(state: BrowserUiState.Content, onAction: (BrowserAction) -> Unit) {
    val dismiss = { onAction(BrowserAction.DismissOverlay) }
    when (val ov = state.overlay) {
        null -> Unit
        BrowserOverlay.SortView -> SortViewSheet(state, onAction, dismiss)
        is BrowserOverlay.Options -> OptionsSheet(ov, onAction, dismiss)
        is BrowserOverlay.Rename -> {
            val dot = ov.item.name.lastIndexOf('.')
            val ext = if (ov.item.isDirectory || dot <= 0) "" else ov.item.name.substring(dot)
            NameDialog(
                title = stringResource(R.string.rename_title), body = stringResource(R.string.rename_body),
                initial = ov.item.name.removeSuffix(ext), suffix = ext.ifEmpty { null },
                confirmText = stringResource(R.string.rename_confirm),
                error = if (ov.conflict) stringResource(R.string.rename_conflict) else null,
                onTextChange = { onAction(BrowserAction.CheckName(it + ext)) },
                onConfirm = { onAction(BrowserAction.ConfirmRename(it + ext)) }, onDismiss = dismiss,
            )
        }
        is BrowserOverlay.NewFolder -> NameDialog(
            title = stringResource(R.string.new_folder_title), body = stringResource(R.string.new_folder_body), initial = "", suffix = null,
            placeholder = stringResource(R.string.new_folder_hint),
            confirmText = stringResource(R.string.new_folder_confirm),
            error = if (ov.conflict) stringResource(R.string.new_folder_conflict) else null,
            onTextChange = { onAction(BrowserAction.CheckName(it)) },
            onConfirm = { onAction(BrowserAction.ConfirmNewFolder(it)) }, onDismiss = dismiss,
        )
        is BrowserOverlay.Compress -> CompressSheet(ov, onAction, dismiss)
        is BrowserOverlay.Delete -> FilesDialog(
            onDismissRequest = dismiss,
            title = pluralStringResource(R.plurals.delete_title, ov.paths.size, ov.paths.size),
            body = pluralStringResource(R.plurals.delete_body, ov.paths.size, ov.retentionDays),
            actions = {
                DialogButton(stringResource(R.string.action_cancel), dismiss)
                DialogButton(stringResource(R.string.action_delete), { onAction(BrowserAction.ConfirmDelete(ov.paths)) }, style = DialogButtonStyle.Danger)
            },
        )
        is BrowserOverlay.Deleting -> com.cyberav3s.core.designsystem.component.FilesDeleteProgressDialog(
            title = stringResource(R.string.deleting_title),
            done = ov.progress.done,
            total = ov.progress.total,
            currentName = ov.progress.name,
        )
        is BrowserOverlay.Details -> DetailsSheet(ov, dismiss)
        is BrowserOverlay.ConfirmSafe -> {
            val first = java.io.File(ov.paths.first())
            val folder = first.parentFile?.name.orEmpty()
            FilesDialog(
                onDismissRequest = dismiss,
                title = pluralStringResource(R.plurals.safe_confirm_title, ov.paths.size, ov.paths.size),
                body = if (ov.paths.size == 1) stringResource(R.string.safe_confirm_body_one, first.name, folder)
                else pluralStringResource(R.plurals.safe_confirm_body_many, ov.paths.size, ov.paths.size, folder),
                actions = {
                    DialogButton(stringResource(R.string.action_cancel), dismiss)
                    DialogButton(stringResource(R.string.safe_confirm_move), { onAction(BrowserAction.ConfirmAddToSafe(ov.paths)) }, style = DialogButtonStyle.Primary)
                },
            )
        }
    }
}

@Composable
private fun SortViewSheet(state: BrowserUiState.Content, onAction: (BrowserAction) -> Unit, onDismiss: () -> Unit) {
    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.browser_sort_view))
        listOf(SortField.Name, SortField.Date, SortField.Size, SortField.Type).forEach { field ->
            SheetRow(stringResource(sortLabel(field)), { onAction(BrowserAction.SetSort(field)) }, selected = state.sort.field == field)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ControlChip(FilesIcons.List, stringResource(R.string.browser_view_list), { onAction(BrowserAction.SetViewMode(ViewMode.List)) }, selected = state.viewMode == ViewMode.List)
            ControlChip(FilesIcons.Grid, stringResource(R.string.browser_view_grid), { onAction(BrowserAction.SetViewMode(ViewMode.Grid)) }, selected = state.viewMode == ViewMode.Grid)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.browser_folders_first), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = FilesTheme.colors.textPrimary)
            FilesSwitch(state.foldersFirst, { onAction(BrowserAction.ToggleFoldersFirst) })
        }
        if (state.isDirectory && state.folderOverride) {
            SheetRow(stringResource(R.string.browser_use_default_sort), { onAction(BrowserAction.ResetFolderPrefs) }, icon = FilesIcons.Restore)
        }
    }
}

@Composable
private fun OptionsSheet(ov: BrowserOverlay.Options, onAction: (BrowserAction) -> Unit, onDismiss: () -> Unit) {
    val item = ov.item
    FilesBottomSheet(onDismiss) {
        SheetTitle(item.name)
        if (!item.isDirectory) {
            SheetRow(stringResource(R.string.options_open_with), { onAction(BrowserAction.OpenWith(item)) }, icon = FilesIcons.OpenWith)
            SheetRow(stringResource(R.string.action_share), { onAction(BrowserAction.Share(listOf(item.path))) }, icon = FilesIcons.Share)
            SheetRow(stringResource(R.string.options_send_nearby), { onAction(BrowserAction.SendNearby(listOf(item.path))) }, icon = FilesIcons.Nearby)
        }
        SheetRow(
            stringResource(if (ov.starred) R.string.options_remove_star else R.string.options_add_star),
            { onAction(BrowserAction.ToggleStar(item)) }, icon = if (ov.starred) FilesIcons.Star else FilesIcons.StarOutline,
        )
        SheetRow(stringResource(R.string.options_copy_to), { onAction(BrowserAction.Pick(PickerKind.Copy, listOf(item.path))) }, icon = FilesIcons.FileRound)
        SheetRow(stringResource(R.string.options_move_to), { onAction(BrowserAction.Pick(PickerKind.Move, listOf(item.path))) }, icon = FilesIcons.Move)
        SheetRow(stringResource(R.string.options_rename), { onAction(BrowserAction.RequestRename(item)) }, icon = FilesIcons.Rename)
        SheetRow(stringResource(R.string.options_add_safe), { onAction(BrowserAction.AddToSafe(listOf(item.path))) }, icon = FilesIcons.LockRound)
        SheetRow(stringResource(R.string.options_details), { onAction(BrowserAction.ShowDetails(item)) }, icon = FilesIcons.Info)
        SheetRow(stringResource(R.string.action_delete), { onAction(BrowserAction.RequestDelete(listOf(item.path))) }, icon = FilesIcons.Delete, destructive = true)
    }
}

@Composable
private fun DetailsSheet(ov: BrowserOverlay.Details, onDismiss: () -> Unit) {
    val item = ov.item
    val colors = FilesTheme.colors
    val nf = NumberFormat.getIntegerInstance()
    val sizeText = ov.sizeBytes?.let { "${formatFileSize(it)} (${nf.format(it)} bytes)" } ?: "…"
    val modified = DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(item.modifiedMillis).atZone(ZoneId.systemDefault()))
    val primary = Environment.getExternalStorageDirectory().absolutePath
    val parent = item.path.substringBeforeLast('/', "")
    val location = if (parent.startsWith(primary)) "/${stringResource(R.string.browser_storage_root)}${parent.removePrefix(primary)}" else parent
    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.details_title))
        DetailRow(item.name, stringResource(R.string.details_name))
        DetailRow(typeLabel(item), stringResource(R.string.details_type))
        DetailRow(sizeText, stringResource(R.string.details_size))
        DetailRow(modified, stringResource(R.string.details_modified))
        DetailRow(location, stringResource(R.string.details_location))
    }
}

@Composable
private fun DetailRow(value: String, label: String) {
    Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.bodyLarge, color = FilesTheme.colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = FilesTheme.colors.textTertiary)
    }
}

@Composable
private fun typeLabel(item: FileItem): String {
    if (item.isDirectory) return stringResource(R.string.type_folder)
    val ext = FileTypes.extensionOf(item.name)
    return when {
        ext == "apk" -> stringResource(R.string.type_apk)
        ext.isNotEmpty() -> stringResource(R.string.type_generic, ext.uppercase())
        else -> stringResource(R.string.type_unknown)
    }
}

@Composable
internal fun NameDialog(
    title: String,
    body: String?,
    initial: String,
    suffix: String?,
    confirmText: String,
    error: String?,
    onTextChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    placeholder: String? = null,
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val valid = value.text.isNotBlank() && error == null
    FilesDialog(
        onDismissRequest = onDismiss, title = title, body = body,
        content = {
            FilesTextField(
                value = value, onValueChange = { value = it; onTextChange(it.text) }, suffix = suffix, error = error,
                onDone = { if (valid) onConfirm(value.text.trim()) }, focusRequester = focus, placeholder = placeholder,
            )
        },
        actions = {
            DialogButton(stringResource(R.string.action_cancel), onDismiss)
            DialogButton(confirmText, { onConfirm(value.text.trim()) }, style = DialogButtonStyle.Primary, enabled = valid)
        },
    )
}

@Composable
private fun CompressSheet(ov: BrowserOverlay.Compress, onAction: (BrowserAction) -> Unit, onDismiss: () -> Unit) {
    CompressOptionsSheet(ov.paths, ov.defaultName, onDismiss) { name, format, level, password, split, options ->
        onAction(BrowserAction.ConfirmCompress(ov.paths, name, format, level, password, split, options))
    }
}
