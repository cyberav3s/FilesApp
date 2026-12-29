package com.cyberav3s.feature.trash.impl

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesDeleteProgressDialog
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.feature.trash.api.TrashRoute

fun NavGraphBuilder.trashScreen(onBack: () -> Unit) {
    composable<TrashRoute> { TrashDestination(onBack) }
}

@Composable
private fun TrashDestination(onBack: () -> Unit, vm: TrashViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            if (e is TrashEvent.Restored) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.resources.getQuantityString(R.plurals.trash_restored, e.count, e.count))
        }
    }
    BackHandler(enabled = state.selection.isNotEmpty()) { vm.onAction(TrashAction.ClearSelection) }
    TrashScreen(state, vm::onAction, onBack)
}

@Composable
internal fun TrashScreen(state: TrashUiState, onAction: (TrashAction) -> Unit, onBack: () -> Unit) {
    val colors = FilesTheme.colors
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(stringResource(R.string.trash_title), onBack, stringResource(R.string.trash_back)) {
                if (state.entries.isNotEmpty()) FilesIconButton(FilesIcons.Check, stringResource(R.string.trash_select_all), { onAction(TrashAction.ToggleSelectAll) })
            }
            FilesBanner(FilesIcons.Info, stringResource(R.string.trash_banner, state.retentionDays), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            if (!state.loading && state.entries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(bottom = 96.dp), Alignment.Center) {
                    FilesHero(FilesIcons.Delete, stringResource(R.string.trash_empty_title), stringResource(R.string.trash_empty_body))
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp)) {
                    items(state.entries, key = { it.id }) { e ->
                        val item = FileItem(e.id.toString(), e.name, e.isDirectory, e.sizeBytes, e.deletedAtMillis)
                        FileRow(item, onClick = { onAction(TrashAction.Toggle(e.id)) }, selected = e.id in state.selection, onLongClick = { onAction(TrashAction.Toggle(e.id)) })
                    }
                }
            }
        }
        if (state.entries.isNotEmpty()) {
            FilesActionBar(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp),
                items = listOf(
                    ActionBarItem(FilesIcons.Restore, stringResource(R.string.trash_restore), { onAction(TrashAction.Restore) }),
                    ActionBarItem(
                        FilesIcons.DeleteForever,
                        stringResource(if (state.selection.isEmpty()) R.string.trash_delete_all else R.string.trash_delete_selected),
                        { onAction(TrashAction.RequestDelete) },
                    ),
                ),
            )
        }
        state.deleteProgress?.let { p ->
            FilesDeleteProgressDialog(stringResource(R.string.trash_deleting), p.done, p.total, p.name)
        }
        if (state.confirmDelete) {
            FilesDialog(
                onDismissRequest = { onAction(TrashAction.Dismiss) },
                title = if (state.selection.isEmpty()) stringResource(R.string.trash_confirm_title_all)
                else pluralStringResource(R.plurals.trash_confirm_title, state.selection.size, state.selection.size),
                body = stringResource(R.string.trash_confirm_body),
                actions = {
                    DialogButton(stringResource(R.string.trash_cancel), { onAction(TrashAction.Dismiss) })
                    DialogButton(stringResource(R.string.trash_delete_selected), { onAction(TrashAction.ConfirmDelete) }, style = DialogButtonStyle.Danger)
                },
            )
        }
    }
}
