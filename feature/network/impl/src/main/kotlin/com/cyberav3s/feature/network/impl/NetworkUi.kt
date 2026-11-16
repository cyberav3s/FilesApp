package com.cyberav3s.feature.network.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.network.RemoteException

@Composable
internal fun remoteErrorText(e: RemoteException): String = when (e) {
    is RemoteException.AuthFailed -> stringResource(R.string.net_err_auth)
    is RemoteException.Unreachable -> stringResource(R.string.net_err_unreachable)
    is RemoteException.Timeout -> stringResource(R.string.net_err_timeout)
    is RemoteException.TlsUntrusted -> stringResource(R.string.net_err_tls)
    is RemoteException.NotFound -> stringResource(R.string.net_err_not_found)
    is RemoteException.PermissionDenied -> stringResource(R.string.net_err_permission)
    is RemoteException.AlreadyExists -> stringResource(R.string.net_err_exists)
    is RemoteException.UnknownHostKey, is RemoteException.HostKeyChanged -> stringResource(R.string.net_err_hostkey)
    is RemoteException.Failed -> stringResource(R.string.net_err_generic, e.message.orEmpty())
}

@Composable
internal fun HostKeyDialog(fingerprint: String, previous: String?, host: String, onTrust: () -> Unit, onCancel: () -> Unit) {
    FilesDialog(
        onDismissRequest = onCancel,
        title = stringResource(if (previous == null) R.string.net_hostkey_new_title else R.string.net_hostkey_changed_title),
        body = if (previous == null) stringResource(R.string.net_hostkey_new_body, host) else stringResource(R.string.net_hostkey_changed_body, host),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (previous != null) {
                    Text(stringResource(R.string.net_hostkey_was), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)
                    Text(previous, style = MaterialTheme.typography.bodySmall, color = FilesTheme.colors.textSecondary)
                    Text(stringResource(R.string.net_hostkey_now), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)
                }
                Text(fingerprint, style = MaterialTheme.typography.bodySmall, color = FilesTheme.colors.textPrimary)
            }
        },
        actions = {
            DialogButton(stringResource(R.string.net_cancel), onCancel)
            DialogButton(
                stringResource(if (previous == null) R.string.net_trust else R.string.net_trust_anyway), onTrust,
                style = if (previous == null) DialogButtonStyle.Primary else DialogButtonStyle.Danger,
            )
        },
    )
}

@Composable
internal fun LabeledField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    error: String? = null,
    hint: String? = null,
) {
    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) { if (value != tfv.text) tfv = TextFieldValue(value, TextRange(value.length)) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textSecondary)
        FilesTextField(tfv, { tfv = it; onChange(it.text) }, password = password, error = error)
        if (hint != null && error == null) Text(hint, style = MaterialTheme.typography.bodySmall, color = FilesTheme.colors.textTertiary)
    }
}

@Composable
internal fun NameDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit, placeholder: String? = null) {
    var tfv by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.substringBeforeLast('.').ifEmpty { initial }.length))) }
    val valid = tfv.text.isNotBlank() && '/' !in tfv.text && tfv.text != "." && tfv.text != ".."
    FilesDialog(
        onDismissRequest = onDismiss,
        title = title,
        content = { FilesTextField(tfv, { tfv = it }, onDone = { if (valid) onConfirm(tfv.text.trim()) }, placeholder = placeholder) },
        actions = {
            DialogButton(stringResource(R.string.net_cancel), onDismiss)
            DialogButton(confirm, { if (valid) onConfirm(tfv.text.trim()) }, style = DialogButtonStyle.Primary)
        },
    )
}
