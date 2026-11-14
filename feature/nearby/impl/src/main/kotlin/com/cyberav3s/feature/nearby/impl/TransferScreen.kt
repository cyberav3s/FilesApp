package com.cyberav3s.feature.nearby.impl

import androidx.compose.ui.res.pluralStringResource
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.component.FilesHero
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileTypes
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.icon
import com.cyberav3s.feature.nearby.api.NearbyTransferRoute

fun NavGraphBuilder.nearbyTransferScreen(onBack: () -> Unit, onOpenFolder: (String) -> Unit) {
    composable<NearbyTransferRoute> {
        val vm: TransferViewModel = hiltViewModel()
        val transfer by vm.state.collectAsStateWithLifecycle()
        TransferScreen(
            transfer = transfer,
            onBack = onBack,
            onCancel = vm::cancel,
            onDone = { vm.done(); onBack() },
            onOpenFolder = { path -> vm.done(); onOpenFolder(path) },
            onRetry = { if (vm.retryRemaining()) onBack() },
        )
    }
}

@Composable
internal fun TransferScreen(
    transfer: Transfer?,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onRetry: () -> Unit = {},
) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        val title = when {
            transfer == null -> stringResource(R.string.nearby_title)
            transfer.direction == TransferDirection.Send -> stringResource(R.string.nearby_sending_to, transfer.peerName)
            else -> stringResource(R.string.nearby_receiving_from, transfer.peerName)
        }
        FilesTopBar(title, onBack, stringResource(R.string.nearby_back))
        if (transfer == null) return@Column
        val sent = transfer.files.count { it.status == FileStatus.Done }
        if (transfer.phase == TransferPhase.Failed) {
            Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(horizontal = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(1f))
                FilesHero(
                    FilesIcons.WifiOff, stringResource(R.string.nearby_interrupted_title),
                    pluralStringResource(R.plurals.nearby_interrupted_body, transfer.files.size, transfer.peerName, sent, transfer.files.size),
                )
                Spacer(Modifier.weight(1f))
                if (transfer.direction == TransferDirection.Send && sent < transfer.files.size && transfer.sources.isNotEmpty()) {
                    FilesPrimaryButton(stringResource(R.string.nearby_retry_remaining), onRetry)
                    Spacer(Modifier.height(12.dp))
                    FilesSecondaryButton(stringResource(R.string.nearby_done), onDone)
                } else FilesPrimaryButton(stringResource(R.string.nearby_done), onDone)
                Spacer(Modifier.height(32.dp))
            }
            return@Column
        }
        Text(
            summary(transfer),
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = if (transfer.phase == TransferPhase.Failed) colors.danger else colors.textTertiary,
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            items(transfer.files, key = { it.payloadId }) { TransferRow(it) }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 56.dp, end = 56.dp, bottom = 24.dp)) {
            if (transfer.active) {
                FilesSecondaryButton(stringResource(R.string.nearby_cancel_transfer), onCancel)
            } else {
                val folder = transfer.files.firstNotNullOfOrNull { it.savedPath }?.substringBeforeLast('/')
                if (transfer.direction == TransferDirection.Receive && folder != null) {
                    FilesPrimaryButton(stringResource(R.string.nearby_open_folder), { onOpenFolder(folder) })
                    FilesTextButton(stringResource(R.string.nearby_done), onDone)
                } else {
                    FilesPrimaryButton(stringResource(R.string.nearby_done), onDone)
                }
            }
        }
    }
}

@Composable
private fun summary(t: Transfer): String {
    val done = t.files.count { it.status == FileStatus.Done }
    return when (t.phase) {
        TransferPhase.Done -> stringResource(R.string.nearby_summary_done, done, t.files.size)
        TransferPhase.Failed -> stringResource(R.string.nearby_summary_failed, done, t.files.size)
        TransferPhase.Cancelled -> stringResource(R.string.nearby_summary_cancelled)
        TransferPhase.Rejected -> stringResource(R.string.nearby_rejected, t.peerName)
        TransferPhase.Connecting, TransferPhase.AwaitingAccept -> stringResource(R.string.nearby_connecting)
        TransferPhase.Transferring ->
            if (t.files.isEmpty()) stringResource(R.string.nearby_connecting)
            else stringResource(R.string.nearby_summary_progress, formatFileSize(t.doneBytes), formatFileSize(t.totalBytes))
    }
}

@Composable
private fun TransferRow(f: TransferFile) {
    val colors = FilesTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        FileTile(FileTypes.kindOf(f.name, false).icon())
        Column(Modifier.weight(1f)) {
            Text(f.name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            val status = when (f.status) {
                FileStatus.Waiting -> stringResource(R.string.nearby_file_waiting, formatFileSize(f.sizeBytes))
                FileStatus.InProgress -> stringResource(R.string.nearby_summary_progress, formatFileSize(f.bytesDone), formatFileSize(f.sizeBytes))
                FileStatus.Done -> stringResource(R.string.nearby_file_done, formatFileSize(f.sizeBytes))
                FileStatus.Failed -> stringResource(R.string.nearby_file_failed)
                FileStatus.Cancelled -> stringResource(R.string.nearby_file_cancelled)
            }
            Text(status, style = MaterialTheme.typography.bodySmall, color = if (f.status == FileStatus.Failed) colors.danger else colors.textTertiary)
            if (f.status == FileStatus.InProgress || f.status == FileStatus.Waiting) {
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth()) {
                    FilesProgressBar(if (f.sizeBytes > 0) f.bytesDone.toFloat() / f.sizeBytes else 0f)
                }
            }
        }
    }
}
