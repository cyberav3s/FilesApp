package com.cyberav3s.feature.cloud.impl

import coil3.network.httpHeaders
import com.cyberav3s.core.designsystem.component.FilesLoadingState
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import coil3.compose.AsyncImage
import com.cyberav3s.core.cloud.CloudAccount
import com.cyberav3s.core.cloud.DriveException
import com.cyberav3s.core.cloud.DriveItem
import com.cyberav3s.core.cloud.DriveRoots
import com.cyberav3s.core.data.operation.ClipKind
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.bottomAction
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.feature.cloud.api.DriveRoute

fun NavGraphBuilder.driveScreen(
    onBack: () -> Unit,
    onOpenFolder: (id: String, title: String) -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onOpenLocalFolder: (String) -> Unit,
) {
    composable<DriveRoute> {
        val vm: DriveViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val res = context.resources
        val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r -> vm.onConsentResult(r.resultCode, r.data) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> vm.upload(uris.map { it.toString() }) }
        LaunchedEffect(vm) {
            vm.events.collect { e ->
                fun toast(text: String, long: Boolean = false) = com.cyberav3s.core.designsystem.component.FilesMessages.show(context, text, long = long)
                when (e) {
                    
                    is DriveEvent.OpenFolder -> onOpenFolder(e.id, e.title)
                    is DriveEvent.OpenFile -> onOpenFile(e.item)
                    DriveEvent.PickUpload -> picker.launch(arrayOf("*/*"))
                    is DriveEvent.Consent -> consent.launch(IntentSenderRequest.Builder(e.intent.intentSender).build())
                    is DriveEvent.Message -> toast(if (e.args.isEmpty()) res.getString(e.res) else res.getString(e.res, *e.args.toTypedArray()), long = true)
                    is DriveEvent.Downloaded -> {
                        toast(if (e.result.failed == 0) res.getQuantityString(R.plurals.drive_downloaded, e.result.done, e.result.done)
                        else res.getQuantityString(R.plurals.drive_some_failed, e.result.failed, e.result.failed) +
                            (e.result.firstError?.let { " " + res.getString(errorRes(it)) } ?: ""), long = true)
                        if (e.result.done > 0) onOpenLocalFolder(e.folder)
                    }
                    is DriveEvent.Uploaded -> toast(
                        if (e.result.failed == 0) res.getQuantityString(R.plurals.drive_uploaded, e.result.done, e.result.done)
                        else res.getQuantityString(R.plurals.drive_some_failed, e.result.failed, e.result.failed),
                    )
                    is DriveEvent.Failed -> toast(res.getString(errorRes(e.error)), long = true)
                    DriveEvent.Disconnected -> toast(res.getString(R.string.drive_disconnected))
                }
            }
        }
        BackHandler(enabled = state.selection.isNotEmpty()) { vm.clearSelection() }
        DriveScreen(state, vm, onBack, onConnect = { context.findActivity()?.let(vm::connect) })
    }
}

@Composable
internal fun DriveScreen(state: DriveUiState, vm: DriveActions, onBack: () -> Unit, onConnect: () -> Unit) {
    val colors = FilesTheme.colors
    val selecting = state.selection.isNotEmpty()
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(
                title = when {
                    selecting -> stringResource(R.string.drive_selected, state.selection.size)
                    state.isAccountPage -> stringResource(R.string.drive_title)
                    else -> state.title ?: stringResource(R.string.drive_title)
                },
                onBack = if (selecting) vm::clearSelection else onBack,
                backDescription = stringResource(R.string.drive_back),
            ) {
                when {
                    selecting -> FilesIconButton(FilesIcons.Check, stringResource(R.string.drive_select_all), vm::selectAll)
                    state.isAccountPage && state.account != null -> FilesIconButton(FilesIcons.More, stringResource(R.string.drive_more), { vm.show(DriveOverlay.Menu) })
                    state.canWriteHere -> {
                        FilesIconButton(FilesIcons.Upload, stringResource(R.string.drive_upload), vm::requestUpload)
                        FilesIconButton(FilesIcons.More, stringResource(R.string.drive_more), { vm.show(DriveOverlay.Menu) })
                    }
                }
            }
            when (val st = state.status) {
                DriveStatus.Loading -> FilesLoadingState()
                DriveStatus.NeedsConnect -> Hero(FilesIcons.Cloud, stringResource(R.string.drive_connect_title), stringResource(if (state.configured) R.string.drive_connect_body else R.string.drive_not_configured)) {
                    if (state.configured) FilesPrimaryButton(stringResource(if (state.connecting) R.string.drive_connecting else R.string.drive_connect), onConnect, Modifier.padding(horizontal = 56.dp), enabled = !state.connecting)
                }
                DriveStatus.Offline -> Hero(FilesIcons.WifiOff, stringResource(R.string.drive_offline_title), stringResource(R.string.drive_offline_body)) {
                    FilesPrimaryButton(stringResource(R.string.drive_retry), vm::refresh, Modifier.padding(horizontal = 56.dp))
                }
                is DriveStatus.Error -> Hero(FilesIcons.Error, stringResource(R.string.drive_error_title), stringResource(errorRes(st.error))) {
                    FilesPrimaryButton(stringResource(R.string.drive_retry), vm::refresh, Modifier.padding(horizontal = 56.dp))
                }
                DriveStatus.Content -> if (state.isAccountPage) AccountPage(state, vm) else Folder(state, vm, selecting)
            }
        }
        val bottom = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        when {
            selecting -> FilesActionBar(
                modifier = bottom.padding(bottom = 24.dp),
                items = buildList {
                    add(ActionBarItem(FilesIcons.Download, stringResource(R.string.drive_download), { vm.download(state.selected) }))
                    if (state.canWriteHere) {
                        add(ActionBarItem(FilesIcons.Rename, stringResource(R.string.drive_rename), { state.selected.singleOrNull()?.let { vm.show(DriveOverlay.Rename(it)) } }, enabled = state.selection.size == 1))
                        add(ActionBarItem(FilesIcons.Delete, stringResource(R.string.drive_delete), { vm.show(DriveOverlay.ConfirmDelete(state.selected)) }))
                    }
                },
            )
            state.clip != null && state.canWriteHere && state.status == DriveStatus.Content -> PasteBar(state, vm, bottom.padding(start = 20.dp, end = 20.dp, bottom = 32.dp).bottomAction())
        }
        Overlays(state, vm)
    }
}

@Composable
private fun AccountPage(state: DriveUiState, vm: DriveActions) {
    val colors = FilesTheme.colors
    val account = state.account ?: return
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AccountAvatar(account, Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Text(account.displayName ?: account.email, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1)
                    Text(account.email, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1)
                }
            }
            state.quota?.let { q ->
                val limit = q.limitBytes
                if (limit != null && limit > 0) {
                    FilesProgressBar(q.usedBytes.toFloat() / limit)
                    Text(stringResource(R.string.drive_quota, formatFileSize(q.usedBytes), formatFileSize(limit)), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                } else {
                    Text(stringResource(R.string.drive_quota_unlimited, formatFileSize(q.usedBytes)), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                }
            }
        }
        val myDrive = stringResource(R.string.drive_my_drive)
        val shared = stringResource(R.string.drive_shared)
        Card(FilesIcons.FolderRound, myDrive, stringResource(R.string.drive_my_drive_sub)) { vm.openRoot(DriveRoots.MY_DRIVE, myDrive) }
        Card(FilesIcons.Group, shared, stringResource(R.string.drive_shared_sub)) { vm.openRoot(DriveRoots.SHARED_WITH_ME, shared) }
    }
}

@Composable
private fun Card(icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(24.dp), tint = colors.textPrimary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
        FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
    }
}

@Composable
fun AccountAvatar(account: CloudAccount, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    Box(modifier.clip(CircleShape).background(colors.brand), contentAlignment = Alignment.Center) {
        Text((account.displayName ?: account.email).take(1).uppercase(), style = MaterialTheme.typography.titleSmall, color = colors.onBrand)
        if (account.photoUrl != null) AsyncImage(account.photoUrl, account.email, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Modifier.matchParentSize(): Modifier = this.then(Modifier.fillMaxSize())

@Composable
private fun Folder(state: DriveUiState, vm: DriveActions, selecting: Boolean) {
    if (state.items.isEmpty()) {
        Hero(FilesIcons.FolderOpen, stringResource(R.string.drive_empty_title), stringResource(if (state.canWriteHere) R.string.drive_empty_body else R.string.drive_shared_empty)) {}
        return
    }
    val ctx = coil3.compose.LocalPlatformContext.current
    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 120.dp)) {
        items(state.items, key = { it.id }) { i ->
            val thumb = i.thumbnailUrl?.takeIf { !i.isFolder }?.let { url ->
                remember(url, state.thumbToken) {
                    coil3.request.ImageRequest.Builder(ctx).data(url)
                        .apply {
                            state.thumbToken?.let { t ->
                                httpHeaders(coil3.network.NetworkHeaders.Builder().set("Authorization", "Bearer $t").build())
                            }
                        }
                        .memoryCacheKey("drive-thumb:${i.id}:${i.modifiedMillis}")
                        .diskCacheKey("drive-thumb:${i.id}:${i.modifiedMillis}")
                        .build()
                }
            }
            FileRow(
                item = FileItem("drive:${i.id}", i.localName, i.isFolder, i.sizeBytes, i.modifiedMillis),
                onClick = { vm.click(i) },
                selected = i.id in state.selection,
                onLongClick = { vm.toggle(i) },
                onMoreClick = if (selecting) null else ({ vm.show(DriveOverlay.Options(i)) }),
                sizeText = i.googleTypeLabel,
                thumbnail = thumb,
            )
        }
    }
}

@Composable
private fun PasteBar(state: DriveUiState, vm: DriveActions, modifier: Modifier) {
    val colors = FilesTheme.colors
    val clip = state.clip ?: return
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(start = 17.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(if (clip.kind == ClipKind.Move) R.plurals.drive_ready_move else R.plurals.drive_ready_copy, clip.paths.size, clip.paths.size),
            Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1,
        )
        Box(
            Modifier.heightIn(min = 38.dp).clip(CircleShape).background(colors.brand).clickable(role = Role.Button, onClick = vm::paste).padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.drive_paste_here), style = MaterialTheme.typography.bodyLarge, color = colors.onBrand) }
        FilesIconButton(FilesIcons.Close, stringResource(R.string.drive_clear_clip), vm::clearClip, iconSize = 20.dp, tint = colors.textSecondary)
    }
}

@Composable
private fun Hero(icon: Int, title: String, body: String, actions: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(bottom = 64.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        FilesHero(icon, title, body)
        Spacer(Modifier.height(32.dp))
        actions()
    }
}

@Composable
private fun Overlays(state: DriveUiState, vm: DriveActions) {
    val dismiss = { vm.show(null) }
    when (val ov = state.overlay) {
        DriveOverlay.Menu -> FilesBottomSheet(dismiss) {
            SheetTitle(state.account?.email.orEmpty())
            if (state.canWriteHere) {
                SheetRow(stringResource(R.string.drive_new_folder), { vm.show(DriveOverlay.NewFolder) }, icon = FilesIcons.FolderNew)
                SheetRow(stringResource(R.string.drive_upload), vm::requestUpload, icon = FilesIcons.Upload)
            }
            SheetRow(stringResource(R.string.drive_refresh), { vm.show(null); vm.refresh() }, icon = FilesIcons.Refresh)
            if (state.isAccountPage) SheetRow(stringResource(R.string.drive_disconnect), { vm.show(DriveOverlay.ConfirmDisconnect) }, icon = FilesIcons.Close, destructive = true)
        }
        is DriveOverlay.Options -> FilesBottomSheet(dismiss) {
            val i = ov.item
            SheetTitle(i.localName)
            if (!i.isFolder) SheetRow(stringResource(R.string.drive_open), { vm.show(null); vm.click(i) }, icon = FilesIcons.OpenWith)
            SheetRow(stringResource(R.string.drive_download), { vm.download(listOf(i)) }, icon = FilesIcons.Download)
            if (state.canWriteHere) {
                SheetRow(stringResource(R.string.drive_rename), { vm.show(DriveOverlay.Rename(i)) }, icon = FilesIcons.Rename)
                SheetRow(stringResource(R.string.drive_delete), { vm.show(DriveOverlay.ConfirmDelete(listOf(i))) }, icon = FilesIcons.Delete, destructive = true)
            }
            if (i.export != null) Text(stringResource(R.string.drive_export_note, i.export!!.extension.uppercase()), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)
        }
        DriveOverlay.NewFolder -> NameDialog(stringResource(R.string.drive_new_folder), "", stringResource(R.string.drive_create), vm::newFolder, dismiss, stringResource(R.string.drive_folder_hint))
        is DriveOverlay.Rename -> NameDialog(stringResource(R.string.drive_rename), ov.item.name, stringResource(R.string.drive_rename), { vm.rename(ov.item, it) }, dismiss)
        is DriveOverlay.ConfirmDelete -> FilesDialog(
            onDismissRequest = dismiss,
            title = pluralStringResource(R.plurals.drive_delete_title, ov.items.size, ov.items.size),
            body = stringResource(R.string.drive_delete_body),
            actions = {
                DialogButton(stringResource(R.string.drive_cancel), dismiss)
                DialogButton(stringResource(R.string.drive_delete), { vm.delete(ov.items) }, style = DialogButtonStyle.Danger)
            },
        )
        DriveOverlay.ConfirmDisconnect -> FilesDialog(
            onDismissRequest = dismiss,
            title = stringResource(R.string.drive_disconnect_title),
            body = stringResource(R.string.drive_disconnect_body),
            actions = {
                DialogButton(stringResource(R.string.drive_cancel), dismiss)
                DialogButton(stringResource(R.string.drive_disconnect), vm::disconnect, style = DialogButtonStyle.Danger)
            },
        )
        null -> Unit
    }
    state.job?.let { job ->
        FilesDialog(
            onDismissRequest = {},
            dismissible = false,
            title = stringResource(
                when (job.kind) {
                    DriveJob.Kind.Opening -> R.string.drive_job_opening
                    DriveJob.Kind.Downloading -> R.string.drive_job_downloading
                    DriveJob.Kind.Uploading -> R.string.drive_job_uploading
                },
            ),
            content = {
                val p = job.progress
                Text(p?.name ?: stringResource(R.string.drive_connecting), style = MaterialTheme.typography.bodyMedium, color = FilesTheme.colors.textSecondary, maxLines = 1)
                Spacer(Modifier.height(12.dp))
                FilesProgressBar(p?.fraction ?: 0f)
                if (p != null && p.total > 1) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.drive_job_count, p.index + 1, p.total), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)
                }
            },
            actions = { DialogButton(stringResource(R.string.drive_cancel), vm::cancelJob) },
        )
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit, placeholder: String? = null) {
    var tfv by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.substringBeforeLast('.').ifEmpty { initial }.length))) }
    val valid = tfv.text.isNotBlank()
    FilesDialog(
        onDismissRequest = onDismiss,
        title = title,
        content = { FilesTextField(tfv, { tfv = it }, onDone = { if (valid) onConfirm(tfv.text.trim()) }, placeholder = placeholder) },
        actions = {
            DialogButton(stringResource(R.string.drive_cancel), onDismiss)
            DialogButton(confirm, { if (valid) onConfirm(tfv.text.trim()) }, style = DialogButtonStyle.Primary)
        },
    )
}

internal fun errorRes(e: DriveException): Int = when (e) {
    is DriveException.NotConnected -> R.string.drive_err_not_connected
    is DriveException.NotConfigured -> R.string.drive_not_configured
    is DriveException.Misconfigured -> R.string.drive_misconfigured
    is DriveException.Cancelled -> R.string.drive_consent_declined
    is DriveException.DownloadBlocked -> R.string.drive_err_download_blocked
    is DriveException.CantDownload -> R.string.drive_unsupported_google
    is DriveException.AbuseFlagged -> R.string.drive_err_generic
    is DriveException.Offline -> R.string.drive_offline_body
    is DriveException.QuotaExceeded -> R.string.drive_err_quota
    is DriveException.PermissionDenied -> R.string.drive_err_permission
    is DriveException.NotFound -> R.string.drive_err_not_found
    is DriveException.RateLimited -> R.string.drive_err_rate
    is DriveException.NeedsConsent -> R.string.drive_consent_declined
    is DriveException.Failed -> R.string.drive_err_generic
}

interface DriveActions {
    fun refresh(); fun openRoot(id: String, title: String); fun click(item: DriveItem); fun toggle(item: DriveItem)
    fun clearSelection(); fun selectAll(); fun show(overlay: DriveOverlay?); fun download(items: List<DriveItem>)
    fun requestUpload(); fun paste(); fun clearClip(); fun newFolder(name: String); fun rename(item: DriveItem, name: String)
    fun delete(items: List<DriveItem>); fun disconnect(); fun cancelJob()
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
