package com.cyberav3s.feature.apk.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingIndicator
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.feature.apk.api.AppDetailsRoute
import com.cyberav3s.feature.apk.api.InstalledAppsRoute
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

fun NavGraphBuilder.installedAppsScreen(onBack: () -> Unit, onOpenApp: (String) -> Unit) {
    composable<InstalledAppsRoute> {
        val vm: InstalledAppsViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
        InstalledAppsScreen(state, onBack, vm::toggleSystem, onOpenApp, iconFor = vm::icon)
    }
}

fun NavGraphBuilder.appDetailsScreen(onBack: () -> Unit) {
    composable<AppDetailsRoute> {
        val vm: AppDetailsViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
        LaunchedEffect(state) { if (state == AppDetailsUiState.Gone) onBack() }
        val saved = stringResource(R.string.apps_saved)
        val saveFailed = stringResource(R.string.apps_save_failed)
        LaunchedEffect(Unit) {
            vm.events.collect { e ->
                val msg = when (e) { is AppDetailsEvent.Saved -> saved.format(e.path.substringAfter("/Download/", e.path)); AppDetailsEvent.SaveFailed -> saveFailed }
                com.cyberav3s.core.designsystem.component.FilesMessages.show(context, msg)
            }
        }
        AppDetailsScreen(
            state = state, onBack = onBack,
            onOpen = { context.launchApp(vm.packageName) },
            onAppInfo = { context.openAppInfo(vm.packageName) },
            onUninstall = { context.requestUninstall(vm.packageName) },
            onSaveApk = vm::saveApk,
        )
    }
}

@Composable
internal fun InstalledAppsScreen(
    state: InstalledAppsUiState,
    onBack: () -> Unit,
    onToggleSystem: () -> Unit,
    onOpenApp: (String) -> Unit,
    iconFor: suspend (String) -> Bitmap?,
) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(stringResource(R.string.apps_title), onBack, stringResource(R.string.apk_back))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (state.loading) "" else pluralStringResource(R.plurals.apps_count, state.visible.size, state.visible.size),
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary,
            )
            ControlChip(FilesIcons.Settings, stringResource(R.string.apps_show_system), onToggleSystem, selected = state.showSystem)
        }
        when {
            state.loading -> Box(Modifier.fillMaxSize().padding(bottom = 64.dp), Alignment.Center) {
                FilesLoadingIndicator(size = 36.dp)
            }
            state.visible.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                FilesHero(FilesIcons.Apps, stringResource(R.string.apps_empty_title), stringResource(R.string.apps_empty_body))
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 24.dp + com.cyberav3s.core.ui.LocalBottomOverlayPadding.current),
                modifier = Modifier.navigationBarsPadding(),
            ) {
                items(state.visible, key = { it.packageName }) { app -> AppRow(app, { onOpenApp(app.packageName) }, iconFor) }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, onClick: () -> Unit, iconFor: suspend (String) -> Bitmap?) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AppIcon(app.packageName, 40, iconFor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(app.label, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(formatFileSize(app.sizeBytes), app.versionName?.let { "v$it" }).joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
    }
}

@Composable
private fun AppIcon(pkg: String, sizeDp: Int, iconFor: suspend (String) -> Bitmap?) {
    val bmp by produceState<Bitmap?>(null, pkg) { value = iconFor(pkg) }
    Box(Modifier.size(sizeDp.dp).clip(RoundedCornerShape(8.dp)).background(FilesTheme.colors.tile), contentAlignment = Alignment.Center) {
        val img = remember(bmp) { bmp?.asImageBitmap() }
        if (img != null) Image(img, null, Modifier.size((sizeDp - 6).dp))
        else FilesIcon(FilesIcons.Android, null, Modifier.size((sizeDp * 0.6f).dp), tint = FilesTheme.colors.textSecondary)
    }
}

@Composable
internal fun AppDetailsScreen(
    state: AppDetailsUiState,
    onBack: () -> Unit,
    onOpen: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onSaveApk: () -> Unit,
) {
    val colors = FilesTheme.colors
    val ready = state as? AppDetailsUiState.Ready
    var menu by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(ready?.app?.label.orEmpty(), onBack, stringResource(R.string.apk_back)) {
            if (ready != null) Box {
                FilesIconButton(FilesIcons.More, stringResource(R.string.apps_more), { menu = true })
                com.cyberav3s.core.designsystem.component.FilesMenu(menu, { menu = false }) {
                    com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.apps_app_info), { menu = false; onAppInfo() }, icon = FilesIcons.Info)
                    com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.apps_save_apk), { menu = false; onSaveApk() }, icon = FilesIcons.Download, enabled = !ready.saving)
                }
            }
        }
        if (ready != null) Details(ready, onOpen, onAppInfo, onUninstall)
        else if (state is AppDetailsUiState.Loading) Box(Modifier.fillMaxSize().padding(bottom = 64.dp), Alignment.Center) {
            FilesLoadingIndicator(size = 36.dp)
        }
    }
}

@Composable
private fun ColumnScope.Details(state: AppDetailsUiState.Ready, onOpen: () -> Unit, onAppInfo: () -> Unit, onUninstall: () -> Unit) {
    val colors = FilesTheme.colors
    val app = state.app
    val date = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    fun fmt(ms: Long) = date.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)).background(colors.surfaceHigh), contentAlignment = Alignment.Center) {
            val icon = remember(state.icon) { state.icon?.asImageBitmap() }
            if (icon != null) Image(icon, null, Modifier.size(72.dp)) else FilesIcon(FilesIcons.ApkRound, null, Modifier.size(48.dp), tint = colors.textPrimary)
        }
        Spacer(Modifier.height(16.dp))
        Text(app.label, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(app.packageName, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            listOfNotNull(app.versionName?.let { "v$it" }, formatFileSize(app.sizeBytes)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
            InfoLine(stringResource(R.string.apps_installed_on), fmt(app.installedMillis))
            if (app.updatedMillis > app.installedMillis) InfoLine(stringResource(R.string.apps_updated_on), fmt(app.updatedMillis))
            if (app.isSystem) InfoLine(stringResource(R.string.apps_type), stringResource(R.string.apps_system_app))
        }
        if (state.groups.isNotEmpty()) {
            Text(stringResource(R.string.apk_requests), Modifier.fillMaxWidth().padding(start = 4.dp, top = 24.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = colors.textTertiary)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
                state.groups.forEach { g ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilesIcon(FilesIcons.CheckCircle, null, Modifier.size(20.dp), tint = colors.success)
                        Spacer(Modifier.width(16.dp))
                        Text(stringResource(permissionGroupLabel(g)), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FilesPrimaryButton(stringResource(R.string.apk_open), onOpen)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilesSecondaryButton(stringResource(R.string.apps_app_info), onAppInfo, Modifier.weight(1f))
            if (!app.isSystem) FilesSecondaryButton(stringResource(R.string.apps_uninstall), onUninstall, Modifier.weight(1f))
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    val colors = FilesTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, textAlign = TextAlign.End)
    }
}

private fun Context.launchApp(pkg: String) {
    val intent = packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (intent == null || runCatching { startActivity(intent) }.isFailure) com.cyberav3s.core.designsystem.component.FilesMessages.show(this, R.string.apps_cannot_open)
}

private fun Context.openAppInfo(pkg: String) {
    runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Suppress("DEPRECATION")
private fun Context.requestUninstall(pkg: String) {
    runCatching { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { openAppInfo(pkg) }
}
