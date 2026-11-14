package com.cyberav3s.feature.network.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.data.operation.ClipKind
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesFab
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.RemoteException
import com.cyberav3s.core.network.normalizePath
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.feature.network.api.RemoteBrowserRoute

fun NavGraphBuilder.remoteBrowserScreen(
    onBack: () -> Unit,
    onOpenFolder: (serverId: Long, path: String) -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onEditServer: (Long) -> Unit,
    onOpenLocalFolder: (String) -> Unit,
) {
    composable<RemoteBrowserRoute> { entry ->
        val serverId = entry.arguments?.getLong("serverId") ?: 0L
        val vm: RemoteBrowserViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val res = context.resources
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.upload(uris.map { it.toString() }) }
        LaunchedEffect(vm) {
            vm.events.collect { e ->
                when (e) {
                    is RemoteEvent.OpenFolder -> onOpenFolder(state.server?.id ?: serverId, e.path)
                    is RemoteEvent.OpenFile -> onOpenFile(e.item)
                    RemoteEvent.PickUpload -> picker.launch(arrayOf("*/*"))
                    is RemoteEvent.EditServer -> onEditServer(e.serverId)
                    RemoteEvent.Close -> onBack()
                    is RemoteEvent.Downloaded -> {
                        val msg = if (e.result.failed == 0) res.getQuantityString(R.plurals.net_downloaded, e.result.done, e.result.done)
                        else res.getQuantityString(R.plurals.net_some_failed, e.result.failed, e.result.failed)
                        com.cyberav3s.core.designsystem.component.FilesMessages.show(context, msg, long = true)
                        if (e.result.done > 0) onOpenLocalFolder(e.folder)
                    }
                    is RemoteEvent.Uploaded -> com.cyberav3s.core.designsystem.component.FilesMessages.show(
                        context,
                        if (e.result.failed == 0) res.getQuantityString(R.plurals.net_uploaded, e.result.done, e.result.done)
                        else res.getQuantityString(R.plurals.net_some_failed, e.result.failed, e.result.failed),
                    )
                    is RemoteEvent.Failed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, errorMessage(context, e.error), long = true)
                }
            }
        }
        BackHandler(enabled = state.selection.isNotEmpty()) { vm.clearSelection() }
        RemoteBrowserScreen(state, vm, onBack)
    }
}

@Composable
internal fun RemoteBrowserScreen(state: RemoteUiState, vm: RemoteActions, onBack: () -> Unit) {
    val colors = FilesTheme.colors
    val selecting = state.selection.isNotEmpty()
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(
                title = if (selecting) stringResource(R.string.net_selected, state.selection.size) else state.title,
                onBack = if (selecting) vm::clearSelection else onBack,
                backDescription = stringResource(R.string.net_back),
            ) {
                if (selecting) FilesIconButton(FilesIcons.Check, stringResource(R.string.net_select_all), vm::selectAll)
                else {
                    FilesIconButton(FilesIcons.Upload, stringResource(R.string.net_upload), vm::requestUpload)
                    FilesIconButton(FilesIcons.More, stringResource(R.string.net_more), { vm.show(RemoteOverlay.Menu) })
                }
            }
            state.server?.let { server ->
                val rel = normalizePath(state.path).removePrefix(server.rootPath.trimEnd('/')).split('/').filter { it.isNotEmpty() }
                Text(
                    (listOf(server.displayName) + rel).joinToString("  ›  "),
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium, color = colors.textTertiary, maxLines = 1,
                )
            }
            when (val st = state.status) {
                RemoteStatus.Loading -> FilesLoadingState()
                RemoteStatus.Offline -> CenterHero(FilesIcons.WifiOff, stringResource(R.string.net_offline_title), stringResource(R.string.net_offline_body)) {
                    FilesPrimaryButton(stringResource(R.string.net_retry), vm::refresh, Modifier.padding(horizontal = 56.dp))
                }
                is RemoteStatus.Error -> CenterHero(FilesIcons.Error, stringResource(R.string.net_error_title), remoteErrorText(st.error)) {
                    FilesPrimaryButton(stringResource(R.string.net_retry), vm::refresh, Modifier.padding(horizontal = 56.dp))
                    if (st.error is RemoteException.AuthFailed || st.error is RemoteException.Unreachable || st.error is RemoteException.TlsUntrusted) {
                        FilesTextButton(stringResource(R.string.net_edit_server), vm::editServer, Modifier.padding(horizontal = 56.dp))
                    }
                }
                RemoteStatus.Content -> if (state.entries.isEmpty()) {
                    CenterHero(FilesIcons.FolderOpen, stringResource(R.string.net_empty_title), stringResource(R.string.net_empty_body)) {}
                } else {
                    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp)) {
                        items(state.entries, key = { it.path }) { e ->
                            FileRow(
                                item = FileItem(e.path, e.name, e.isDirectory, e.sizeBytes, e.modifiedMillis),
                                onClick = { vm.click(e) },
                                selected = e.path in state.selection,
                                onLongClick = { vm.toggle(e) },
                                onMoreClick = if (selecting) null else ({ vm.show(RemoteOverlay.Options(e)) }),
                            )
                        }
                    }
                }
            }
        }
        val bottom = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        when {
            selecting -> FilesActionBar(
                modifier = bottom.padding(bottom = 24.dp),
                items = listOf(
                    ActionBarItem(FilesIcons.Download, stringResource(R.string.net_download), { vm.download(state.selected) }),
                    ActionBarItem(FilesIcons.Rename, stringResource(R.string.net_rename), { state.selected.singleOrNull()?.let { vm.show(RemoteOverlay.Rename(it)) } }, enabled = state.selection.size == 1),
                    ActionBarItem(FilesIcons.Delete, stringResource(R.string.net_delete), { vm.show(RemoteOverlay.ConfirmDelete(state.selected)) }),
                ),
            )
            state.clip != null && state.status == RemoteStatus.Content -> RemotePasteBar(state, vm, bottom.padding(start = 20.dp, end = 20.dp, bottom = 32.dp))
            state.status == RemoteStatus.Content -> FilesFab(
                FilesIcons.FolderNew, stringResource(R.string.net_new_folder), { vm.show(RemoteOverlay.NewFolder) },
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 24.dp),
            )
        }
        Overlays(state, vm)
    }
}

@Composable
private fun RemotePasteBar(state: RemoteUiState, vm: RemoteActions, modifier: Modifier) {
    val colors = FilesTheme.colors
    val clip = state.clip ?: return
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(start = 17.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(if (clip.kind == ClipKind.Move) R.plurals.net_ready_move else R.plurals.net_ready_copy, clip.paths.size, clip.paths.size),
            Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1,
        )
        Box(
            Modifier.heightIn(min = 38.dp).clip(CircleShape).background(colors.brand).clickable(role = Role.Button, onClick = vm::paste)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.net_paste_here), style = MaterialTheme.typography.bodyLarge, color = colors.onBrand) }
        FilesIconButton(FilesIcons.Close, stringResource(R.string.net_clear_clip), vm::clearClip, iconSize = 20.dp, tint = colors.textSecondary)
    }
}

@Composable
private fun CenterHero(icon: Int, title: String, body: String, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(bottom = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        FilesHero(icon, title, body)
        Spacer(Modifier.height(32.dp))
        actions()
    }
}

@Composable
private fun Overlays(state: RemoteUiState, vm: RemoteActions) {
    val dismiss = { vm.show(null) }
    when (val ov = state.overlay) {
        RemoteOverlay.Menu -> FilesBottomSheet(dismiss) {
            SheetTitle(state.server?.displayName.orEmpty())
            SheetRow(stringResource(R.string.net_new_folder), { vm.show(RemoteOverlay.NewFolder) }, icon = FilesIcons.FolderNew)
            SheetRow(stringResource(R.string.net_upload), { vm.show(null); vm.requestUpload() }, icon = FilesIcons.Upload)
            SheetRow(stringResource(R.string.net_refresh), { vm.show(null); vm.refresh() }, icon = FilesIcons.Refresh)
            SheetRow(stringResource(R.string.net_edit_server), vm::editServer, icon = FilesIcons.Settings)
            SheetRow(stringResource(R.string.net_disconnect), vm::disconnect, icon = FilesIcons.Close, destructive = true)
        }
        is RemoteOverlay.Options -> FilesBottomSheet(dismiss) {
            val e = ov.entry
            SheetTitle(e.name)
            if (!e.isDirectory) SheetRow(stringResource(R.string.net_open), { vm.show(null); vm.click(e) }, icon = FilesIcons.OpenWith)
            SheetRow(stringResource(R.string.net_download), { vm.download(listOf(e)) }, icon = FilesIcons.Download)
            SheetRow(stringResource(R.string.net_rename), { vm.show(RemoteOverlay.Rename(e)) }, icon = FilesIcons.Rename)
            SheetRow(stringResource(R.string.net_delete), { vm.show(RemoteOverlay.ConfirmDelete(listOf(e))) }, icon = FilesIcons.Delete, destructive = true)
            if (!e.isDirectory) {
                Text(
                    formatFileSize(e.sizeBytes) + " · " + e.path,
                    Modifier.fillMaxWidth().padding(vertical = 12.dp), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary,
                )
            }
        }
        RemoteOverlay.NewFolder -> NameDialog(stringResource(R.string.net_new_folder), "", stringResource(R.string.net_create), vm::newFolder, dismiss)
        is RemoteOverlay.Rename -> NameDialog(stringResource(R.string.net_rename), ov.entry.name, stringResource(R.string.net_rename), { vm.rename(ov.entry, it) }, dismiss)
        is RemoteOverlay.ConfirmDelete -> FilesDialog(
            onDismissRequest = dismiss,
            title = pluralStringResource(R.plurals.net_delete_title, ov.entries.size, ov.entries.size),
            body = stringResource(R.string.net_delete_items_body),
            actions = {
                DialogButton(stringResource(R.string.net_cancel), dismiss)
                DialogButton(stringResource(R.string.net_delete), { vm.delete(ov.entries) }, style = DialogButtonStyle.Danger)
            },
        )
        is RemoteOverlay.HostKey -> HostKeyDialog(ov.fingerprint, ov.previous, state.server?.host.orEmpty(), vm::trustHostKey, { vm.show(null) })
        null -> Unit
    }
    state.job?.let { job ->
        FilesDialog(
            onDismissRequest = {},
            dismissible = false,
            title = stringResource(
                when (job.kind) {
                    RemoteJob.Kind.Opening -> R.string.net_job_opening
                    RemoteJob.Kind.Downloading -> R.string.net_job_downloading
                    RemoteJob.Kind.Uploading -> R.string.net_job_uploading
                },
            ),
            content = {
                val p = job.progress
                Text(p?.name ?: stringResource(R.string.net_connecting), style = MaterialTheme.typography.bodyMedium, color = FilesTheme.colors.textSecondary, maxLines = 1)
                Spacer(Modifier.height(12.dp))
                FilesProgressBar(p?.fraction ?: 0f)
                if (p != null && p.total > 1) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.net_job_count, p.index + 1, p.total), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)
                }
            },
            actions = { DialogButton(stringResource(R.string.net_cancel), vm::cancelJob) },
        )
    }
}

interface RemoteActions {
    fun refresh(); fun click(entry: RemoteEntry); fun toggle(entry: RemoteEntry); fun clearSelection(); fun selectAll()
    fun show(overlay: RemoteOverlay?); fun download(entries: List<RemoteEntry>); fun requestUpload(); fun paste(); fun clearClip()
    fun newFolder(name: String); fun rename(entry: RemoteEntry, name: String); fun delete(entries: List<RemoteEntry>)
    fun editServer(); fun disconnect(); fun cancelJob(); fun trustHostKey()
}

internal fun errorMessage(context: android.content.Context, e: RemoteException): String = context.getString(
    when (e) {
        is RemoteException.AuthFailed -> R.string.net_err_auth
        is RemoteException.Unreachable -> R.string.net_err_unreachable
        is RemoteException.Timeout -> R.string.net_err_timeout
        is RemoteException.TlsUntrusted -> R.string.net_err_tls
        is RemoteException.NotFound -> R.string.net_err_not_found
        is RemoteException.PermissionDenied -> R.string.net_err_permission
        is RemoteException.AlreadyExists -> R.string.net_err_exists
        is RemoteException.UnknownHostKey, is RemoteException.HostKeyChanged -> R.string.net_err_hostkey
        is RemoteException.Failed -> R.string.net_err_failed_short
    },
)

