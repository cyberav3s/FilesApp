package com.cyberav3s.feature.apk.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingState
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.apk.api.ApkRoute

fun NavGraphBuilder.apkScreen(onBack: () -> Unit) {
    composable<ApkRoute> {
        val vm: ApkViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
        ApkScreen(
            name = vm.fileName, state = state, onBack = onBack, onInstall = vm::install, onDismissSources = vm::dismissUnknownSources,
            onOpenSettings = {
                vm.openedSettings()
                val perApp = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(perApp) }
                    .recoverCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .recoverCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onShare = { context.shareFiles(listOf(vm.filePath)) },
            onOpenApp = { vm.launchIntent()?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } },
        )
    }
}

@Composable
internal fun ApkScreen(
    name: String,
    state: ApkUiState,
    onBack: () -> Unit,
    onInstall: () -> Unit,
    onDismissSources: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenApp: () -> Unit,
    onShare: () -> Unit = {},
) {
    val colors = FilesTheme.colors
    var menu by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(name, onBack, stringResource(R.string.apk_back)) {
            androidx.compose.foundation.layout.Box {
                com.cyberav3s.core.designsystem.component.FilesIconButton(FilesIcons.More, stringResource(R.string.apps_more), { menu = true })
                com.cyberav3s.core.designsystem.component.FilesMenu(menu, { menu = false }) {
                    com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.apk_share), { menu = false; onShare() }, icon = FilesIcons.Share)
                }
            }
        }
        when (state) {
            ApkUiState.Loading -> Box(Modifier.weight(1f)) { FilesLoadingState() }
            ApkUiState.Unreadable -> Outcome(FilesIcons.Error, stringResource(R.string.apk_unreadable_title), stringResource(R.string.apk_unreadable_body), stringResource(R.string.apk_close) to onBack, null)
            is ApkUiState.Failed -> Outcome(
                FilesIcons.Error, stringResource(R.string.apk_failed_title), stringResource(failureText(state.reason)),
                stringResource(R.string.apk_try_again) to onInstall, stringResource(R.string.apk_close) to onBack,
            )
            is ApkUiState.Installed -> Outcome(
                FilesIcons.Done, stringResource(R.string.apk_installed_title), stringResource(R.string.apk_installed_body, state.info.label),
                stringResource(R.string.apk_open) to onOpenApp, stringResource(R.string.apk_done) to onBack,
            )
            is ApkUiState.Details -> Details(state, onInstall)
        }
    }
    if (state is ApkUiState.Details && state.askUnknownSources) {
        FilesDialog(
            onDismissRequest = onDismissSources,
            title = stringResource(R.string.apk_sources_title),
            body = stringResource(R.string.apk_sources_body),
            actions = {
                DialogButton(stringResource(R.string.apk_cancel), onDismissSources)
                DialogButton(stringResource(R.string.apk_open_settings), onOpenSettings, style = DialogButtonStyle.Primary)
            },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Details(state: ApkUiState.Details, onInstall: () -> Unit) {
    val colors = FilesTheme.colors
    val info = state.info
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(22.dp)).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
            val icon = remember(info.icon) { info.icon?.asImageBitmap() }
            if (icon != null) Image(icon, null, Modifier.size(64.dp)) else FilesIcon(FilesIcons.ApkRound, null, Modifier.size(44.dp), tint = colors.textPrimary)
        }
        Spacer(Modifier.height(16.dp))
        Text(info.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            listOfNotNull(info.packageName, info.versionName?.let { "v$it" }, formatFileSize(info.sizeBytes)).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        FilesBanner(FilesIcons.Warning, stringResource(R.string.apk_unknown_source), iconTint = androidx.compose.ui.graphics.Color(0xFFF59E0B), bordered = false)
        if (state.permissionStillOff) {
            Spacer(Modifier.height(10.dp))
            FilesBanner(FilesIcons.Info, stringResource(R.string.apk_permission_still_off), bordered = false)
        }
        if (info.groups.isNotEmpty()) {
            Text(stringResource(R.string.apk_requests), Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
            info.groups.forEach { g ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilesIcon(FilesIcons.CheckCircle, null, Modifier.size(20.dp), tint = colors.success)
                    Spacer(Modifier.width(14.dp))
                    Text(stringResource(permissionGroupLabel(g)), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    Column(Modifier.navigationBarsPadding().padding(20.dp)) {
        if (state.installing) {
            FilesProgressBar(state.progress)
            Text(stringResource(R.string.apk_installing), Modifier.fillMaxWidth().padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
        } else FilesPrimaryButton(stringResource(R.string.apk_install), onInstall)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Outcome(icon: Int, title: String, body: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>?) {
    Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        FilesHero(icon, title, body)
        Spacer(Modifier.weight(1f))
        FilesPrimaryButton(primary.first, primary.second)
        if (secondary != null) { Spacer(Modifier.height(12.dp)); FilesSecondaryButton(secondary.first, secondary.second) }
        Spacer(Modifier.height(40.dp))
    }
}

private fun failureText(f: InstallFailure) = when (f) {
    InstallFailure.Conflict -> R.string.apk_fail_conflict
    InstallFailure.Incompatible -> R.string.apk_fail_incompatible
    InstallFailure.Storage -> R.string.apk_fail_storage
    InstallFailure.Invalid -> R.string.apk_fail_invalid
    InstallFailure.Blocked -> R.string.apk_fail_blocked
    InstallFailure.Other -> R.string.apk_fail_other
}

internal fun permissionGroupLabel(g: PermissionGroup) = when (g) {
    PermissionGroup.Location -> R.string.apk_perm_location
    PermissionGroup.Camera -> R.string.apk_perm_camera
    PermissionGroup.Microphone -> R.string.apk_perm_microphone
    PermissionGroup.Contacts -> R.string.apk_perm_contacts
    PermissionGroup.Phone -> R.string.apk_perm_phone
    PermissionGroup.Sms -> R.string.apk_perm_sms
    PermissionGroup.Calendar -> R.string.apk_perm_calendar
    PermissionGroup.Storage -> R.string.apk_perm_storage
    PermissionGroup.Body -> R.string.apk_perm_body
    PermissionGroup.Network -> R.string.apk_perm_network
    PermissionGroup.Notifications -> R.string.apk_perm_notifications
    PermissionGroup.Bluetooth -> R.string.apk_perm_bluetooth
    PermissionGroup.Other -> R.string.apk_perm_other
}
