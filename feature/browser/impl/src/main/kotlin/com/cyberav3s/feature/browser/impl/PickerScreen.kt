package com.cyberav3s.feature.browser.impl

import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cyberav3s.core.designsystem.component.Breadcrumb
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.feature.browser.api.PickerKind

@Composable
internal fun PickerDestination(
    onBack: () -> Unit,
    onChosen: (String) -> Unit,
    onOpenDrive: () -> Unit = {},
    onOpenServer: (Long) -> Unit = {},
    viewModel: PickerViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.events.collect {
            when (it) {
                PickerEvent.Finished -> onBack()
                is PickerEvent.Chosen -> onChosen(it.path)
                PickerEvent.Busy -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.msg_busy)
                PickerEvent.OpenDrive -> onOpenDrive()
                is PickerEvent.OpenServer -> onOpenServer(it.id)
            }
        }
    }
    BackHandler { if (!viewModel.navigateUp()) onBack() }
    PickerScreen(state, viewModel::open, { if (!viewModel.navigateUp()) onBack() }, onBack, viewModel::confirm, viewModel::openNewFolder, viewModel)
}

@Composable
private fun PickerScreen(
    state: PickerUiState,
    onOpen: (String) -> Unit,
    onUp: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    onNewFolder: () -> Unit,
    viewModel: PickerViewModel,
) {
    val colors = FilesTheme.colors
    val copy = state.kind == PickerKind.Copy
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(
            title = when (state.kind) {
                PickerKind.Copy -> pluralStringResource(R.plurals.picker_title_copy, state.sourceCount, state.sourceCount)
                PickerKind.Move -> pluralStringResource(R.plurals.picker_title_move, state.sourceCount, state.sourceCount)
                PickerKind.ChooseFolder -> stringResource(R.string.picker_title_choose)
            },
            onBack = onUp, backDescription = stringResource(R.string.browser_back),
        ) { FilesIconButton(FilesIcons.FolderNew, stringResource(R.string.browser_new_folder), onNewFolder) }

        val root = stringResource(R.string.browser_storage_root)
        val locationsLabel = stringResource(R.string.picker_locations)
        Breadcrumb(
            state.crumbs.map { c -> when (c.label) { null -> root; PickerViewModel.LOCATIONS_LABEL -> locationsLabel; else -> c.label } },
            { onOpen(state.crumbs[it].path) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )

        Box(Modifier.weight(1f)) {
            if (state.locations != null) {
                LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    items(state.locations, key = { it.toString() }) { loc -> LocationRow(loc, root) { viewModel.openLocation(loc) } }
                }
            } else if (state.folders.isEmpty() && !state.loading) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    FilesHero(FilesIcons.FolderRound, stringResource(R.string.picker_no_folders), stringResource(R.string.picker_no_folders_body))
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                    items(state.folders, key = { it.path }) { folder -> FileRow(folder, onClick = { onOpen(folder.path) }) }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().background(colors.surface).border(1.dp, colors.border).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            com.cyberav3s.core.designsystem.component.FilesSecondaryButton(stringResource(R.string.action_cancel), onCancel, Modifier.weight(1f))
            FilesPrimaryButton(
                text = stringResource(when (state.kind) { PickerKind.Copy -> R.string.picker_copy_here; PickerKind.Move -> R.string.picker_move_here; PickerKind.ChooseFolder -> R.string.picker_choose_here }),
                onClick = onConfirm, enabled = state.canConfirm && state.locations == null, modifier = Modifier.weight(1f),
            )
        }
    }

    if (state.newFolderDialog) {
        NameDialog(
            title = stringResource(R.string.new_folder_title), body = stringResource(R.string.new_folder_body), initial = "", suffix = null,
            confirmText = stringResource(R.string.new_folder_confirm),
            error = if (state.newFolderConflict) stringResource(R.string.new_folder_conflict) else null,
            onTextChange = viewModel::checkName, onConfirm = viewModel::createFolder, onDismiss = viewModel::dismissNewFolder,
        )
    }
}

@Composable
private fun LocationRow(location: PickLocation, primaryLabel: String, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    val (icon, title, subtitle) = when (location) {
        is PickLocation.Local -> Triple(
            if (location.isPrimary) FilesIcons.StoragePhone else if (location.label.contains("usb", ignoreCase = true)) FilesIcons.Usb else FilesIcons.SdCard,
            if (location.isPrimary) primaryLabel else location.label,
            stringResource(R.string.picker_location_free, com.cyberav3s.core.ui.formatFileSize(location.freeBytes)),
        )
        is PickLocation.Drive -> Triple(FilesIcons.Cloud, stringResource(R.string.picker_location_drive), location.label)
        is PickLocation.Server -> Triple(FilesIcons.Network, location.label, location.host)
    }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        com.cyberav3s.core.designsystem.component.FileTile(icon, size = 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            androidx.compose.material3.Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1)
            androidx.compose.material3.Text(subtitle, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1)
        }
        com.cyberav3s.core.designsystem.icon.FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
    }
}
