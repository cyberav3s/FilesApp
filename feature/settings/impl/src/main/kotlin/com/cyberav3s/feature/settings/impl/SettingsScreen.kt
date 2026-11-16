package com.cyberav3s.feature.settings.impl

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.cloud.CloudAccount
import com.cyberav3s.core.cloud.DriveQuota
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SettingsRow
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.ThemeMode
import com.cyberav3s.core.model.Toggle
import com.cyberav3s.core.model.ViewMode
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.openAllFilesAccessSettings
import com.cyberav3s.feature.settings.api.AppearanceSettingsRoute
import com.cyberav3s.feature.settings.api.CloudAccountsRoute
import com.cyberav3s.feature.settings.api.DefaultSortSettingsRoute
import com.cyberav3s.feature.settings.api.StoragePermissionRoute
import com.cyberav3s.feature.settings.api.TrashSettingsRoute
import com.cyberav3s.feature.settings.api.LicencesRoute
import com.cyberav3s.feature.settings.api.NotificationSettingsRoute
import com.cyberav3s.feature.settings.api.SettingsRoute
import com.cyberav3s.feature.settings.api.StorageAboutSettingsRoute

fun NavGraphBuilder.settingsScreen(onBack: () -> Unit, onOpenDrive: () -> Unit, onNavigate: (Any) -> Unit) {
    composable<SettingsRoute> { SettingsDestination(onBack, onNavigate) }
    composable<AppearanceSettingsRoute> { AppearanceDestination(onBack) }
    composable<NotificationSettingsRoute> { NotificationsDestination(onBack) }
    composable<StorageAboutSettingsRoute> { StorageAboutDestination(onBack, onLicences = { onNavigate(LicencesRoute) }) }
    composable<LicencesRoute> { LicencesScreen(onBack) }
    composable<CloudAccountsRoute> { CloudAccountsDestination(onBack, onOpenDrive) }
    composable<DefaultSortSettingsRoute> { DefaultSortDestination(onBack) }
    composable<TrashSettingsRoute> { TrashDestination(onBack) }
    composable<StoragePermissionRoute> { StoragePermissionDestination(onBack) }
}

private val retentionOptions = listOf(7, 14, 30, 60)

@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(FilesTheme.colors.bgApp)) {
        FilesTopBar(title, onBack, stringResource(R.string.settings_back))
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), content = content)
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) =
    SettingsRow(title, { onChange(!checked) }, subtitle = subtitle, trailing = { FilesSwitch(checked, onChange) })

@Composable
internal fun SettingsDestination(onBack: () -> Unit, onNavigate: (Any) -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermission() }
    SettingsMain(state, account, onBack, onNavigate, vm::setShowHidden, vm::setSortField)
}

@Composable
internal fun SettingsMain(
    state: SettingsUiState,
    account: CloudAccount?,
    onBack: () -> Unit,
    onNavigate: (Any) -> Unit,
    onShowHidden: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSort: (SortField) -> Unit = {},
) {
    val data = state.userData
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    SettingsPage(stringResource(R.string.settings_title), onBack) {
        SettingsRow(stringResource(R.string.settings_cloud), { onNavigate(CloudAccountsRoute) },
            subtitle = account?.email ?: stringResource(R.string.settings_google_drive_off))
        SettingsRow(stringResource(R.string.settings_appearance), { onNavigate(AppearanceSettingsRoute) }, subtitle = stringResource(themeLabel(data.themeMode)))
        SwitchRow(stringResource(R.string.settings_show_hidden), stringResource(R.string.settings_show_hidden_hint), data.showHidden, onShowHidden)
        SettingsRow(stringResource(R.string.settings_default_sort), { onNavigate(DefaultSortSettingsRoute) }, subtitle = stringResource(sortLabel(data.defaultSort.field)))
        SettingsRow(stringResource(R.string.settings_trash_retention), { onNavigate(TrashSettingsRoute) }, subtitle = stringResource(R.string.settings_days, data.trashRetentionDays))
        SettingsRow(stringResource(R.string.settings_notifications), { onNavigate(NotificationSettingsRoute) },
            subtitle = stringResource(if (data.notificationsEnabled) R.string.settings_on else R.string.settings_off))
        SettingsRow(stringResource(R.string.settings_storage_permission), { onNavigate(StoragePermissionRoute) },
            subtitle = stringResource(if (state.hasStorageAccess) R.string.settings_all_files_allowed else R.string.settings_permission_denied))
        SettingsRow(stringResource(R.string.settings_donate), {
            val opened = DONATE_URL.isNotBlank() && runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(DONATE_URL)))
            }.isSuccess
            if (!opened) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.settings_donate_soon)
        }, subtitle = stringResource(R.string.settings_donate_sub))
        SettingsRow(stringResource(R.string.settings_about), null, subtitle = stringResource(R.string.settings_version, version), trailing = null)
    }
}

/** Where "Support Files" leads. Leave empty until the donation page exists; the row then says it's coming soon. */
internal const val DONATE_URL = ""

@Composable
private fun DefaultSortDestination(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    DefaultSortScreen(state, onBack, vm::setSortField, vm::setSortAscending)
}

@Composable
internal fun DefaultSortScreen(state: SettingsUiState, onBack: () -> Unit, onField: (SortField) -> Unit, onAscending: (Boolean) -> Unit) {
    val colors = FilesTheme.colors
    val sort = state.userData.defaultSort
    SettingsPage(stringResource(R.string.settings_default_sort), onBack) {
        SectionLabel(stringResource(R.string.settings_sort_by))
        SortField.entries.forEach { f -> CheckRow(stringResource(sortLabel(f)), sort.field == f) { onField(f) } }
        SectionLabel(stringResource(R.string.settings_sort_order))
        CheckRow(stringResource(R.string.settings_sort_ascending), sort.ascending) { onAscending(true) }
        CheckRow(stringResource(R.string.settings_sort_descending), !sort.ascending) { onAscending(false) }
        Text(stringResource(R.string.settings_sort_hint), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
    }
}

@Composable
private fun TrashDestination(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    TrashSettingsScreen(state, onBack, vm::setRetention, vm::emptyTrash)
}

@Composable
internal fun TrashSettingsScreen(state: SettingsUiState, onBack: () -> Unit, onRetention: (Int) -> Unit, onEmptyTrash: () -> Unit) {
    val colors = FilesTheme.colors
    var confirm by remember { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_trash_retention), onBack) {
        SectionLabel(stringResource(R.string.settings_trash_keep_for))
        retentionOptions.forEach { d -> CheckRow(stringResource(R.string.settings_days, d), state.userData.trashRetentionDays == d) { onRetention(d) } }
        Text(stringResource(R.string.settings_trash_hint), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        SettingsRow(stringResource(R.string.settings_empty_trash), { if ((state.trashBytes ?: 0) > 0) confirm = true },
            subtitle = state.trashBytes?.let { if (it == 0L) stringResource(R.string.settings_trash_empty) else formatFileSize(it) } ?: "…")
    }
    if (confirm) FilesDialog(
        onDismissRequest = { confirm = false },
        title = stringResource(R.string.settings_empty_trash_q),
        body = stringResource(R.string.settings_empty_trash_body),
        actions = {
            DialogButton(stringResource(R.string.settings_cancel), { confirm = false })
            DialogButton(stringResource(R.string.settings_empty), { onEmptyTrash(); confirm = false }, style = DialogButtonStyle.Danger)
        },
    )
}

@Composable
private fun StoragePermissionDestination(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermission() }
    StoragePermissionScreen(state.hasStorageAccess, onBack) { context.openAllFilesAccessSettings() }
}

@Composable
internal fun StoragePermissionScreen(granted: Boolean, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().background(FilesTheme.colors.bgApp)) {
        FilesTopBar(stringResource(R.string.settings_storage_permission), onBack, stringResource(R.string.settings_back))
        Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(horizontal = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            FilesHero(
                if (granted) FilesIcons.Done else FilesIcons.Lock,
                stringResource(if (granted) R.string.settings_perm_on_title else R.string.settings_perm_off_title),
                stringResource(if (granted) R.string.settings_perm_on_body else R.string.settings_perm_off_body),
                iconTint = if (granted) FilesTheme.colors.success else FilesTheme.colors.textPrimary,
            )
            Spacer(Modifier.weight(1f))
            if (granted) FilesSecondaryButton(stringResource(R.string.settings_perm_manage), onOpenSettings)
            else FilesPrimaryButton(stringResource(R.string.settings_perm_open), onOpenSettings)
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) =
    Text(text, Modifier.padding(top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.labelMedium, color = FilesTheme.colors.textTertiary)

@Composable
private fun CheckRow(title: String, checked: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    SettingsRow(title, onClick, trailing = if (checked) ({ FilesIcon(FilesIcons.Check, null, Modifier.size(20.dp), tint = colors.brand) }) else ({ Spacer(Modifier.size(20.dp)) }))
}

@Composable
private fun AppearanceDestination(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    AppearanceScreen(state, onBack, vm::setTheme, vm::setViewMode, vm::setToggle)
}

@Composable
internal fun AppearanceScreen(state: SettingsUiState, onBack: () -> Unit, onTheme: (ThemeMode) -> Unit, onView: (ViewMode) -> Unit, onToggle: (Toggle, Boolean) -> Unit) {
    val data = state.userData
    val colors = FilesTheme.colors
    var viewSheet by remember { mutableStateOf(false) }
    SettingsPage(stringResource(R.string.settings_appearance), onBack) {
        Text(stringResource(R.string.settings_theme), Modifier.padding(top = 12.dp, bottom = 12.dp), style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            listOf(ThemeMode.Dark to FilesIcons.NightMode, ThemeMode.Light to FilesIcons.Brightness, ThemeMode.System to FilesIcons.Phone).forEach { (m, icon) ->
                ThemeTile(icon, stringResource(themeLabel(m)), data.themeMode == m, { onTheme(m) }, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
        SettingsRow(stringResource(R.string.settings_default_view), { viewSheet = true }, subtitle = stringResource(viewLabel(data.viewMode)))
        SwitchRow(stringResource(R.string.settings_show_extensions), null, data.showExtensions) { onToggle(Toggle.ShowExtensions, it) }
        SwitchRow(stringResource(R.string.settings_show_thumbnails), null, data.showThumbnails) { onToggle(Toggle.ShowThumbnails, it) }
        SwitchRow(stringResource(R.string.settings_reduce_motion), stringResource(R.string.settings_reduce_motion_hint), data.reduceMotion) { onToggle(Toggle.ReduceMotion, it) }
    }
    if (viewSheet) FilesBottomSheet({ viewSheet = false }) {
        SheetTitle(stringResource(R.string.settings_default_view))
        ViewMode.entries.forEach { v -> SheetRow(stringResource(viewLabel(v)), { onView(v); viewSheet = false }, selected = data.viewMode == v) }
    }
}

@Composable
private fun ThemeTile(icon: Int, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Column(
        modifier.clip(shape)
            .background(if (selected) colors.brand.copy(alpha = 0.14f) else colors.tile)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) colors.brand else colors.border, shape)
            .selectable(selected = selected, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        FilesIcon(icon, null, Modifier.size(24.dp), tint = if (selected) colors.brand else colors.textPrimary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) colors.textPrimary else colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun NotificationsDestination(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun granted() = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = granted() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        allowed = ok
        if (!ok) context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    NotificationsScreen(state, allowed, onBack, { if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }, vm::setToggle)
}

@Composable
internal fun NotificationsScreen(state: SettingsUiState, systemAllowed: Boolean, onBack: () -> Unit, onAllow: () -> Unit, onToggle: (Toggle, Boolean) -> Unit) {
    val data = state.userData
    SettingsPage(stringResource(R.string.settings_notifications), onBack) {
        if (!systemAllowed) {
            SettingsRow(stringResource(R.string.settings_notif_blocked), onAllow, subtitle = stringResource(R.string.settings_notif_blocked_hint))
        }
        SwitchRow(stringResource(R.string.settings_notif_playback), stringResource(R.string.settings_notif_playback_hint), data.playbackNotification) { onToggle(Toggle.PlaybackNotification, it) }
        SwitchRow(stringResource(R.string.settings_notif_ops), stringResource(R.string.settings_notif_ops_hint), data.notificationsEnabled) { onToggle(Toggle.FileOpNotifications, it) }
        SwitchRow(stringResource(R.string.settings_notif_storage), stringResource(R.string.settings_notif_storage_hint), data.storageWarnings) { onToggle(Toggle.StorageWarnings, it) }
    }
}

@Composable
private fun StorageAboutDestination(onBack: () -> Unit, onLicences: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermission() }
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    StorageAboutScreen(state, version, onBack, { context.openAllFilesAccessSettings() }, vm::setRetention, vm::emptyTrash, vm::clearCache, onLicences)
}

@Composable
internal fun StorageAboutScreen(
    state: SettingsUiState,
    version: String,
    onBack: () -> Unit,
    onPermission: () -> Unit,
    onRetention: (Int) -> Unit,
    onEmptyTrash: () -> Unit,
    onClearCache: () -> Unit,
    onLicences: () -> Unit,
) {
    val data = state.userData
    var retentionSheet by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Int?>(null) }
    SettingsPage(stringResource(R.string.settings_storage_about), onBack) {
        SettingsRow(stringResource(R.string.settings_all_files), onPermission,
            subtitle = stringResource(if (state.hasStorageAccess) R.string.settings_allowed else R.string.settings_permission_denied))
        SettingsRow(stringResource(R.string.settings_trash_retention), { retentionSheet = true }, subtitle = stringResource(R.string.settings_days, data.trashRetentionDays))
        SettingsRow(stringResource(R.string.settings_empty_trash), { if ((state.trashBytes ?: 0) > 0) confirm = R.string.settings_empty_trash },
            subtitle = state.trashBytes?.let { if (it == 0L) stringResource(R.string.settings_trash_empty) else formatFileSize(it) } ?: "…")
        SettingsRow(stringResource(R.string.settings_clear_cache), { confirm = R.string.settings_clear_cache }, subtitle = state.cacheBytes?.let(::formatFileSize) ?: "…")
        SettingsRow(stringResource(R.string.settings_version_title), null, subtitle = stringResource(R.string.settings_version, version), trailing = null)
        SettingsRow(stringResource(R.string.settings_licences), onLicences)
    }
    if (retentionSheet) FilesBottomSheet({ retentionSheet = false }) {
        SheetTitle(stringResource(R.string.settings_trash_retention))
        retentionOptions.forEach { d -> SheetRow(stringResource(R.string.settings_days, d), { onRetention(d); retentionSheet = false }, selected = data.trashRetentionDays == d) }
    }
    confirm?.let { what ->
        val trash = what == R.string.settings_empty_trash
        FilesDialog(
            onDismissRequest = { confirm = null },
            title = stringResource(if (trash) R.string.settings_empty_trash_q else R.string.settings_clear_cache_q),
            body = stringResource(if (trash) R.string.settings_empty_trash_body else R.string.settings_clear_cache_body),
            actions = {
                DialogButton(stringResource(R.string.settings_cancel), { confirm = null })
                DialogButton(stringResource(if (trash) R.string.settings_empty else R.string.settings_clear), {
                    if (trash) onEmptyTrash() else onClearCache(); confirm = null
                }, style = if (trash) DialogButtonStyle.Danger else DialogButtonStyle.Primary)
            },
        )
    }
}

@Composable
private fun CloudAccountsDestination(onBack: () -> Unit, onOpenDrive: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val account by vm.account.collectAsStateWithLifecycle()
    val quota by vm.quota.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.loadQuota() }
    CloudAccountsScreen(account, quota, onBack, onOpenDrive)
}

@Composable
internal fun CloudAccountsScreen(account: CloudAccount?, quota: DriveQuota?, onBack: () -> Unit, onOpenDrive: () -> Unit) {
    val colors = FilesTheme.colors
    var unavailable by remember { mutableStateOf<String?>(null) }
    SettingsPage(stringResource(R.string.settings_cloud), onBack) {
        Spacer(Modifier.height(8.dp))
        val q = quota
        val driveSub = when {
            account == null -> stringResource(R.string.settings_not_connected)
            q?.limitBytes != null -> stringResource(R.string.settings_drive_quota, account.email, formatFileSize(q.usedBytes), formatFileSize(
                q.limitBytes!!
            ))
            else -> account.email
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            CloudCard(stringResource(R.string.settings_google_drive), driveSub, connected = account != null, logo = com.cyberav3s.core.designsystem.R.drawable.logo_google_drive, onClick = onOpenDrive)
            val dropbox = stringResource(R.string.settings_dropbox)
            val onedrive = stringResource(R.string.settings_onedrive)
            CloudCard(dropbox, stringResource(R.string.settings_not_connected), connected = false, logo = com.cyberav3s.core.designsystem.R.drawable.logo_dropbox) { unavailable = dropbox }
            CloudCard(onedrive, stringResource(R.string.settings_not_connected), connected = false, logo = com.cyberav3s.core.designsystem.R.drawable.logo_onedrive) { unavailable = onedrive }
        }
    }
    unavailable?.let { name ->
        FilesDialog(
            onDismissRequest = { unavailable = null },
            title = stringResource(R.string.settings_cloud_soon_title, name),
            body = stringResource(R.string.settings_cloud_soon_body, name),
            actions = { DialogButton(stringResource(R.string.settings_ok), { unavailable = null }, style = DialogButtonStyle.Primary) },
        )
    }
}

@Composable
private fun CloudCard(name: String, status: String, connected: Boolean, logo: Int, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface)
            .clickable(role = Role.Button, onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logo), null, Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(status, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(if (connected) R.string.settings_open else R.string.settings_connect),
            Modifier.clip(CircleShape).background(if (connected) colors.surfaceHigh else colors.brand).padding(horizontal = 14.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelSmall, color = if (connected) colors.textPrimary else colors.onBrand,
        )
    }
}

private data class Licence(val name: String, val licence: String)

private val Licences = listOf(
    Licence("AndroidX / Jetpack Compose / Media3 / CameraX", "Apache License 2.0"),
    Licence("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache License 2.0"),
    Licence("Dagger Hilt", "Apache License 2.0"),
    Licence("Coil", "Apache License 2.0"),
    Licence("Apache Commons Compress", "Apache License 2.0"),
    Licence("XZ for Java", "Public domain (0BSD)"),
    Licence("Zip4j", "Apache License 2.0"),
    Licence("7-Zip-JBinding (Android port)", "LGPL 2.1 with unRAR restriction"),
    Licence("Junrar", "unRAR licence"),
    Licence("Google Play services Nearby", "Android SDK licence"),
    Licence("PdfBox-Android", "Apache License 2.0"),
    Licence("AndroidSVG", "Apache License 2.0"),
    Licence("ZXing", "Apache License 2.0"),
    Licence("OpenCV", "Apache License 2.0"),
    Licence("SSHJ", "Apache License 2.0"),
    Licence("Bouncy Castle", "MIT"),
    Licence("Apache Commons Net", "Apache License 2.0"),
    Licence("OkHttp", "Apache License 2.0"),
    Licence("Google Identity Services / Credential Manager", "Apache License 2.0"),
)

@Composable
internal fun LicencesScreen(onBack: () -> Unit) {
    SettingsPage(stringResource(R.string.settings_licences), onBack) {
        Licences.forEach { SettingsRow(it.name, null, subtitle = it.licence, trailing = null) }
    }
}

private fun themeLabel(m: ThemeMode) = when (m) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

private fun viewLabel(v: ViewMode) = when (v) {
    ViewMode.List -> R.string.settings_view_list
    ViewMode.Grid -> R.string.settings_view_grid
}

private fun sortLabel(f: SortField) = when (f) {
    SortField.Name -> R.string.settings_sort_name
    SortField.Date -> R.string.settings_sort_date
    SortField.Size -> R.string.settings_sort_size
    SortField.Type -> R.string.settings_sort_type
}
