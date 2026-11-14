package com.cyberav3s.feature.network.impl

import com.cyberav3s.core.designsystem.component.FilesTextButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SettingsRow
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.network.Protocol
import com.cyberav3s.feature.network.api.ServerEditRoute

fun NavGraphBuilder.serverEditScreen(onBack: () -> Unit, onSaved: (serverId: Long, isNew: Boolean) -> Unit, onDeleted: () -> Unit) {
    composable<ServerEditRoute> {
        val vm: ServerEditViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::loadKey) }
        LaunchedEffect(vm) {
            vm.events.collect { e ->
                when (e) {
                    is ServerEditEvent.Saved -> onSaved(e.serverId, e.isNew)
                    ServerEditEvent.Deleted -> onDeleted()
                    ServerEditEvent.KeyUnreadable -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.net_key_unreadable)
                }
            }
        }
        ServerEditScreen(
            state = state, onBack = onBack, onEdit = vm::edit, onPickKey = { keyPicker.launch(arrayOf("*/*")) }, onRemoveKey = vm::removeKey,
            onTest = vm::testAndSave, onSave = vm::save, onTrust = vm::trustHostKey, onDismissHostKey = vm::dismissHostKey,
            onRequestDelete = vm::requestDelete, onDelete = { vm.delete() },
        )
    }
}

@Composable
internal fun ServerEditScreen(
    state: ServerEditUiState,
    onBack: () -> Unit,
    onEdit: ((ServerForm) -> ServerForm) -> Unit,
    onPickKey: () -> Unit,
    onRemoveKey: () -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onTrust: () -> Unit,
    onDismissHostKey: () -> Unit,
    onRequestDelete: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FilesTheme.colors
    val f = state.form
    Column(Modifier.fillMaxSize().background(colors.bgApp).imePadding()) {
        FilesTopBar(stringResource(if (state.editing) R.string.net_edit_title else R.string.net_add_title), onBack, stringResource(R.string.net_back)) {
            if (state.editing) FilesIconButton(FilesIcons.Delete, stringResource(R.string.net_delete_server), { onRequestDelete(true) })
        }
        if (state.loading) return@Column
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isDav = f.protocol == Protocol.WebDav || f.protocol == Protocol.WebDavs
                ProtocolChip("FTP", f.isFtp) { onEdit { it.copy(protocol = if (it.isFtp) it.protocol else Protocol.Ftp) } }
                ProtocolChip("SFTP", f.protocol == Protocol.Sftp) { onEdit { it.copy(protocol = Protocol.Sftp) } }
                ProtocolChip("WebDAV", isDav) { onEdit { it.copy(protocol = if (isDav) it.protocol else Protocol.WebDavs) } }
            }
            if (f.isFtp) SwitchLine(stringResource(R.string.net_use_ftps), f.protocol == Protocol.Ftps) { on -> onEdit { it.copy(protocol = if (on) Protocol.Ftps else Protocol.Ftp) } }
            if (f.protocol == Protocol.WebDav || f.protocol == Protocol.WebDavs) {
                SwitchLine(stringResource(R.string.net_use_https), f.protocol == Protocol.WebDavs) { on -> onEdit { it.copy(protocol = if (on) Protocol.WebDavs else Protocol.WebDav) } }
            }
            if (state.insecure) FilesBanner(FilesIcons.Warning, stringResource(R.string.net_insecure_warning))

            val err = stringResource(R.string.net_field_required)
            LabeledField(stringResource(R.string.net_display_name), f.name, { v -> onEdit { it.copy(name = v) } }, hint = stringResource(R.string.net_display_name_hint))
            LabeledField(stringResource(R.string.net_host), f.host, { v -> onEdit { it.copy(host = v) } },
                error = if (ServerEditUiState.Field.Host in state.errors) stringResource(R.string.net_host_invalid) else null,
                hint = stringResource(R.string.net_host_hint))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LabeledField(stringResource(R.string.net_port), f.port, { v -> onEdit { it.copy(port = v.filter(Char::isDigit).take(5)) } }, Modifier.weight(0.35f),
                    error = if (ServerEditUiState.Field.Port in state.errors) err else null)
                LabeledField(stringResource(R.string.net_path), f.path, { v -> onEdit { it.copy(path = v) } }, Modifier.weight(0.65f))
            }
            if (!(f.isFtp && f.anonymous)) {
                LabeledField(
                    stringResource(R.string.net_username), f.username, { v -> onEdit { it.copy(username = v) } },
                    error = if (ServerEditUiState.Field.Username in state.errors) err else null,
                )
                LabeledField(
                    stringResource(R.string.net_password), f.password, { v -> onEdit { it.copy(password = v) } }, password = true,
                    hint = if (state.hasSavedSecret) stringResource(R.string.net_password_keep_hint) else null,
                )
            }
            if (f.isFtp) SwitchLine(stringResource(R.string.net_anonymous), f.anonymous) { on -> onEdit { it.copy(anonymous = on) } }
            if (f.protocol == Protocol.Sftp) {
                SettingsRow(
                    title = stringResource(R.string.net_private_key),
                    subtitle = f.privateKeyName ?: stringResource(R.string.net_private_key_none),
                    onClick = onPickKey,
                    trailing = {
                        if (f.privateKey != null) FilesIconButton(FilesIcons.Close, stringResource(R.string.net_remove_key), onRemoveKey)
                        else com.cyberav3s.core.designsystem.icon.FilesIcon(FilesIcons.Add, null, androidx.compose.ui.Modifier, tint = colors.textTertiary)
                    },
                )
                if (f.privateKey != null) LabeledField(stringResource(R.string.net_passphrase), f.passphrase, { v -> onEdit { it.copy(passphrase = v) } }, password = true)
                f.hostKeyFingerprint?.let {
                    Text(stringResource(R.string.net_pinned_key, it), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                }
            }
            when (val t = state.test) {
                TestResult.Running -> FilesBanner(FilesIcons.Refresh, stringResource(R.string.net_testing))
                is TestResult.Ok -> FilesBanner(FilesIcons.Done, stringResource(R.string.net_test_ok, t.itemCount))
                is TestResult.Failed -> FilesBanner(FilesIcons.Error, remoteErrorText(t.error))
                null -> Unit
            }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FilesPrimaryButton(
                stringResource(if (state.test == TestResult.Running) R.string.net_testing else R.string.net_test_and_save), onTest,
                enabled = state.test != TestResult.Running,
            )
            if (state.test is TestResult.Failed) FilesTextButton(stringResource(R.string.net_save_anyway), onSave, Modifier.padding(top = 4.dp))
        }
    }
    state.hostKeyPrompt?.let { HostKeyDialog(it.fingerprint, it.previous, f.host, onTrust, onDismissHostKey) }
    if (state.confirmDelete) {
        FilesDialog(
            onDismissRequest = { onRequestDelete(false) },
            title = stringResource(R.string.net_delete_title),
            body = stringResource(R.string.net_delete_body),
            actions = {
                DialogButton(stringResource(R.string.net_cancel), { onRequestDelete(false) })
                DialogButton(stringResource(R.string.net_delete_server), onDelete, style = DialogButtonStyle.Danger)
            },
        )
    }
}

@Composable
private fun ProtocolChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) colors.surfaceHigh else colors.chip)
            .border(1.dp, if (selected) colors.brand else colors.border, RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        style = MaterialTheme.typography.labelMedium, color = if (selected) colors.textPrimary else colors.textSecondary,
    )
}

@Composable
private fun SwitchLine(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = FilesTheme.colors.textPrimary)
        FilesSwitch(checked, onChange)
    }
}
