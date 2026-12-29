package com.cyberav3s.app

import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.model.StorageVolumeKind
import com.cyberav3s.core.model.ProblemChoice
import com.cyberav3s.core.model.OperationProblem
import com.cyberav3s.core.model.ConflictInfo
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.icon.FilesIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cyberav3s.core.data.operation.FileOperationManager
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesSnackbar
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.ConflictDecision
import com.cyberav3s.core.model.OperationKind
import com.cyberav3s.core.model.OperationPhase
import com.cyberav3s.core.model.OperationState
import com.cyberav3s.core.ui.formatFileSize
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay

@HiltViewModel
class OperationViewModel @Inject constructor(private val manager: FileOperationManager) : ViewModel() {
    val state = manager.state
    fun cancel() = manager.cancel()
    fun sendToBackground() = manager.sendToBackground()
    fun acknowledge() = manager.acknowledge()
    fun resolveConflict(d: ConflictDecision, all: Boolean) = manager.resolveConflict(d, all)
    fun resolveProblem(c: ProblemChoice) = manager.resolveProblem(c)
}

private data class Snack(val message: String, val folder: String?)

@Composable
fun OperationHost(
    onOpenFolder: (String) -> Unit,
    onChooseFolder: (OperationKind, List<String>) -> Unit,
    onFreeUpSpace: () -> Unit,
    modifier: Modifier = Modifier,
    vm: OperationViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var snack by remember { mutableStateOf<Snack?>(null) }
    var quietCancel by remember { mutableStateOf(false) }
    var unsafe by remember { mutableStateOf<List<String>?>(null) }
    var showUnsafeList by remember { mutableStateOf(false) }

    state?.let { s ->
        if (s.phase == OperationPhase.Running) {
            val problem = s.problem
            val conflict = s.conflict
            when {
                problem != null -> ProblemDialog(s, problem, onChoice = vm::resolveProblem, onElsewhere = { then ->
                    quietCancel = true
                    vm.resolveProblem(ProblemChoice.Cancel)
                    then()
                }, onChooseFolder = { onChooseFolder(s.kind, s.sources) }, onFreeUpSpace = onFreeUpSpace)
                conflict != null -> ConflictDialog(conflict, vm)
                !s.inBackground -> ProgressDialog(s, vm)
            }
        } else {
            val message = outcomeMessage(context, s)
            LaunchedEffect(s.phase) {
                snack = if (quietCancel && s.phase == OperationPhase.Cancelled) null
                else Snack(message, s.resultPath.takeIf { s.phase == OperationPhase.Done && (s.kind == OperationKind.Extract || s.kind == OperationKind.Compress) })
                quietCancel = false
                if (s.phase == OperationPhase.Done && s.skippedUnsafe.isNotEmpty()) unsafe = s.skippedUnsafe
                vm.acknowledge()
            }
        }
    }
    unsafe?.let { list ->
        if (showUnsafeList) FilesBottomSheet({ showUnsafeList = false; unsafe = null }) {
            SheetTitle(stringResource(R.string.op_unsafe_list_title))
            list.take(200).forEach { Text(it, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = FilesTheme.colors.textSecondary, maxLines = 2) }
        } else FilesDialog(
            onDismissRequest = { unsafe = null },
            title = pluralStringResource(R.plurals.op_unsafe_title, list.size, list.size),
            body = stringResource(R.string.op_unsafe_body),
            actions = {
                DialogButton(stringResource(R.string.op_close), { unsafe = null })
                DialogButton(stringResource(R.string.op_view_list), { showUnsafeList = true }, style = DialogButtonStyle.Primary)
            },
        )
    }
    snack?.let { sn ->
        LaunchedEffect(sn) { delay(5000); snack = null }
        FilesSnackbar(sn.message, if (sn.folder != null) stringResource(R.string.op_open) else null, { sn.folder?.let(onOpenFolder); snack = null }, modifier.padding(horizontal = 20.dp), onDismiss = { snack = null })
    }
}

private fun outcomeMessage(c: Context, s: OperationState): String = when (s.phase) {
    OperationPhase.Done -> when (s.kind) {
        OperationKind.Copy -> c.getString(R.string.op_done_copy)
        OperationKind.Move -> c.getString(R.string.op_done_move)
        OperationKind.Compress -> c.getString(R.string.op_done_compress)
        OperationKind.Extract -> c.resources.getQuantityString(R.plurals.op_done_extract, s.resultCount, s.resultCount) +
            (if (s.skippedDamaged > 0) " · " + c.resources.getQuantityString(R.plurals.op_skipped_damaged, s.skippedDamaged, s.skippedDamaged) else "")
    }
    OperationPhase.Cancelled -> c.getString(R.string.op_cancelled)
    else -> {
        val m = s.message.orEmpty()
        when {
            m.contains("password", true) -> c.getString(R.string.op_failed_password)
            m.contains("space", true) -> c.getString(R.string.op_failed_space)
            m.contains("damaged", true) || m.contains("unsupported", true) -> c.getString(R.string.op_failed_corrupt)
            m.isNotEmpty() -> c.getString(R.string.op_failed, m)
            else -> c.getString(R.string.op_failed_generic)
        }
    }
}

@Composable
private fun ProgressDialog(s: OperationState, vm: OperationViewModel) {
    val colors = FilesTheme.colors
    if (s.kind == OperationKind.Compress) {
        FilesDialog(
            onDismissRequest = {}, dismissible = false, title = stringResource(R.string.op_compressing), body = s.currentName.ifEmpty { null },
            content = {
                FilesProgressBar(s.fraction)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val sizes = stringResource(R.string.op_bytes_of, formatFileSize(s.bytesDone), formatFileSize(s.bytesTotal))
                    Text(listOfNotNull(sizes, s.detail).joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                    Text("${(s.fraction * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
                }
            },
            actions = { DialogButton(stringResource(R.string.op_cancel), vm::cancel) },
        )
        return
    }
    val title = when (s.kind) {
        OperationKind.Copy -> pluralStringResource(R.plurals.op_title_copy, s.totalItems, s.totalItems)
        OperationKind.Move -> pluralStringResource(R.plurals.op_title_move, s.totalItems, s.totalItems)
        OperationKind.Compress -> pluralStringResource(R.plurals.op_title_compress, s.totalItems, s.totalItems)
        OperationKind.Extract -> pluralStringResource(R.plurals.op_title_extract, s.totalItems, s.totalItems)
    }
    FilesDialog(
        onDismissRequest = {}, dismissible = false, title = title, body = s.currentName.ifEmpty { null },
        content = {
            FilesProgressBar(s.fraction)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.op_item_of, s.currentItem, s.totalItems), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Text(stringResource(R.string.op_percent_speed, (s.fraction * 100).toInt(), formatFileSize(s.bytesPerSecond)), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            }
            val etaSeconds = if (s.bytesPerSecond > 0 && s.bytesTotal > 0) (s.bytesTotal - s.bytesDone) / s.bytesPerSecond else 0
            if (etaSeconds >= 30) Text(
                if (etaSeconds < 90) stringResource(R.string.op_eta_minute) else stringResource(R.string.op_eta_minutes, ((etaSeconds + 30) / 60).toInt()),
                style = MaterialTheme.typography.bodySmall, color = colors.textTertiary,
            )
        },
        actions = {
            DialogButton(stringResource(R.string.op_run_background), vm::sendToBackground)
            DialogButton(stringResource(R.string.op_cancel), vm::cancel, style = DialogButtonStyle.Danger)
        },
    )
}

@Composable
private fun ProblemDialog(
    s: OperationState,
    problem: OperationProblem,
    onChoice: (ProblemChoice) -> Unit,
    onElsewhere: (then: () -> Unit) -> Unit,
    onChooseFolder: () -> Unit,
    onFreeUpSpace: () -> Unit,
) {
    val canRepick = s.kind == OperationKind.Copy || s.kind == OperationKind.Move
    when (problem) {
        is OperationProblem.ArchiveExists -> FilesDialog(
            onDismissRequest = { onChoice(ProblemChoice.Cancel) },
            title = stringResource(R.string.op_archive_exists_title, problem.name),
            body = stringResource(R.string.op_archive_exists_body),
            content = { FilesSecondaryButton(stringResource(R.string.op_keep_both_named, problem.keepBothName), { onChoice(ProblemChoice.Proceed) }) },
            actions = {
                DialogButton(stringResource(R.string.op_cancel), { onChoice(ProblemChoice.Cancel) })
                DialogButton(stringResource(R.string.op_conflict_replace), { onChoice(ProblemChoice.Replace) }, style = DialogButtonStyle.Primary)
            },
        )
        is OperationProblem.ReadOnly -> FilesDialog(
            onDismissRequest = { onChoice(ProblemChoice.Cancel) },
            title = stringResource(R.string.op_readonly_title),
            body = stringResource(R.string.op_readonly_body, problem.folder.substringAfterLast('/').ifEmpty { problem.folder }),
            actions = {
                DialogButton(stringResource(R.string.op_cancel), { onChoice(ProblemChoice.Cancel) })
                if (canRepick) DialogButton(stringResource(R.string.op_choose_folder), { onElsewhere(onChooseFolder) }, style = DialogButtonStyle.Primary)
            },
        )
        is OperationProblem.NoSpace -> {
            val verb = stringResource(when (s.kind) { OperationKind.Copy -> R.string.op_verb_copying; OperationKind.Move -> R.string.op_verb_moving; OperationKind.Compress -> R.string.op_verb_compressing; OperationKind.Extract -> R.string.op_verb_extracting })
            val volume = stringResource(when (problem.volume) { StorageVolumeKind.Phone -> R.string.op_volume_phone; StorageVolumeKind.SdCard -> R.string.op_volume_sd; StorageVolumeKind.Usb -> R.string.op_volume_usb })
            FilesDialog(
                onDismissRequest = { onChoice(ProblemChoice.Cancel) },
                title = stringResource(R.string.op_nospace_title),
                body = stringResource(R.string.op_nospace_body, verb, formatFileSize(problem.needed), formatFileSize(problem.free), volume),
                actions = {
                    DialogButton(stringResource(if (canRepick) R.string.op_change_folder else R.string.op_cancel), { if (canRepick) onElsewhere(onChooseFolder) else onChoice(ProblemChoice.Cancel) })
                    DialogButton(stringResource(R.string.op_free_up_space), { onElsewhere(onFreeUpSpace) }, style = DialogButtonStyle.Primary)
                },
            )
        }
        OperationProblem.SameFolder -> FilesDialog(
            onDismissRequest = { onChoice(ProblemChoice.Cancel) },
            title = stringResource(R.string.op_same_folder_title),
            body = pluralStringResource(R.plurals.op_same_folder_body, s.sources.size, s.sources.size),
            actions = {
                DialogButton(stringResource(R.string.op_cancel), { onChoice(ProblemChoice.Cancel) })
                DialogButton(stringResource(R.string.op_create_copy), { onChoice(ProblemChoice.Proceed) }, style = DialogButtonStyle.Primary)
            },
        )
    }
}

@Composable
private fun ConflictDialog(info: ConflictInfo, vm: OperationViewModel) {
    val colors = FilesTheme.colors
    var all by remember(info) { mutableStateOf(false) }
    val name = info.name.substringAfterLast('/')
    val incSize = info.incomingSize
    val exSize = info.existingSize
    val body = if (incSize != null && exSize != null) {
        val newerIsIncoming = (info.incomingModified ?: 0) >= (info.existingModified ?: 0)
        stringResource(
            if (newerIsIncoming) R.string.op_conflict_details_newer else R.string.op_conflict_details_older,
            shortDate(info.incomingModified), formatFileSize(incSize), shortDate(info.existingModified), formatFileSize(exSize),
        )
    } else stringResource(R.string.op_conflict_body_simple)
    FilesDialog(
        onDismissRequest = {}, dismissible = false, title = stringResource(R.string.op_conflict_named, name.ellipsize(24)), body = body,
        content = {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { all = !all }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (all) colors.brand else androidx.compose.ui.graphics.Color.Transparent)
                        .border(2.dp, if (all) colors.brand else colors.textTertiary, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center,
                ) { if (all) FilesIcon(FilesIcons.Check, null, Modifier.size(14.dp), tint = colors.onBrand) }
                Spacer(Modifier.width(10.dp))
                Text(
                    if (info.remaining > 0) pluralStringResource(R.plurals.op_conflict_apply_remaining, info.remaining, info.remaining) else stringResource(R.string.op_conflict_apply_all),
                    style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary,
                )
            }
            FilesSecondaryButton(stringResource(R.string.op_conflict_keep_both), { vm.resolveConflict(ConflictDecision.KeepBoth, all) }, Modifier.padding(top = 4.dp))
        },
        actions = {
            DialogButton(stringResource(R.string.op_conflict_skip), { vm.resolveConflict(ConflictDecision.Skip, all) })
            DialogButton(stringResource(R.string.op_conflict_replace), { vm.resolveConflict(ConflictDecision.Replace, all) }, style = DialogButtonStyle.Primary)
        },
    )
}

private fun String.ellipsize(max: Int) = if (length <= max) this else take(max - 1) + "…"

private fun shortDate(millis: Long?): String =
    millis?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "MMMdd"), java.util.Locale.getDefault())) } ?: "—"
