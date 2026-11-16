package com.cyberav3s.feature.storage.impl

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.statusBars
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SkeletonBlock
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.BreakdownCategory
import com.cyberav3s.core.model.FileCategory
import com.cyberav3s.core.model.StorageBreakdown
import com.cyberav3s.core.ui.formatStorage
import com.cyberav3s.feature.storage.api.OtherStorageRoute
import com.cyberav3s.feature.storage.api.StorageRoute

fun NavGraphBuilder.storageScreen(
    onBack: () -> Unit,
    onFreeUpSpace: () -> Unit,
    onBrowseAll: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
) {
    composable<StorageRoute> {
        val vm: StorageViewModel = hiltViewModel()
        val state by vm.uiState.collectAsStateWithLifecycle()
        StorageScreen(state, onBack, onFreeUpSpace, onBrowseAll, onOpenTrash, onOpenCategory)
    }
}

fun NavGraphBuilder.otherStorageScreen(
    onBack: () -> Unit,
    onOpenVolume: (path: String) -> Unit,
    onAddServer: () -> Unit,
    onOpenServer: (serverId: Long) -> Unit,
    onOpenDrive: () -> Unit,
) {
    composable<OtherStorageRoute> {
        val vm: OtherStorageViewModel = hiltViewModel()
        val volumes by vm.volumes.collectAsStateWithLifecycle()
        val servers by vm.servers.collectAsStateWithLifecycle()
        val account by vm.driveAccount.collectAsStateWithLifecycle()
        OtherStorageScreen(volumes, servers, onBack, onOpenVolume, onAddServer, onOpenServer, account?.email, onOpenDrive)
    }
}

private val legend = listOf(
    Triple(BreakdownCategory.Images, R.string.storage_images, Color(0xFF2563EB)),
    Triple(BreakdownCategory.Videos, R.string.storage_videos, Color(0xFF8B5CF6)),
    Triple(BreakdownCategory.Audio, R.string.storage_audio, Color(0xFFEC4899)),
    Triple(BreakdownCategory.Documents, R.string.storage_documents, Color(0xFFF59E0B)),
    Triple(BreakdownCategory.Archives, R.string.storage_archives, Color(0xFF10B981)),
    Triple(BreakdownCategory.AppsOther, R.string.storage_apps_other, Color(0xFF64748B)),
)

private fun BreakdownCategory.toFileCategory(): FileCategory? = when (this) {
    BreakdownCategory.Images -> FileCategory.Images
    BreakdownCategory.Videos -> FileCategory.Videos
    BreakdownCategory.Audio -> FileCategory.Audio
    BreakdownCategory.Documents -> FileCategory.Documents
    BreakdownCategory.Archives -> FileCategory.Archives
    BreakdownCategory.AppsOther -> null
}

private fun BreakdownCategory.icon(): Int = when (this) {
    BreakdownCategory.Images -> FilesIcons.Image
    BreakdownCategory.Videos -> FilesIcons.Video
    BreakdownCategory.Audio -> FilesIcons.Audio
    BreakdownCategory.Documents -> FilesIcons.Document
    BreakdownCategory.Archives -> FilesIcons.Archive
    BreakdownCategory.AppsOther -> FilesIcons.Apps
}

@Composable
internal fun StorageScreen(
    state: StorageUiState,
    onBack: () -> Unit,
    onFreeUpSpace: () -> Unit,
    onBrowseAll: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenCategory: (FileCategory) -> Unit,
) {
    val colors = FilesTheme.colors
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.storage_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
            }
            when (state) {
                StorageUiState.Loading -> StorageSkeleton()
                StorageUiState.Error -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(stringResource(R.string.storage_error), color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                is StorageUiState.Content -> Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                        .navigationBarsPadding()
                        .padding(top = 8.dp, bottom = com.cyberav3s.core.ui.TabBottomGap + com.cyberav3s.core.ui.LocalBottomOverlayPadding.current),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    val low = state.breakdown.isLow
                    if (low) FilesBanner(FilesIcons.Warning, stringResource(R.string.storage_low_banner, formatStorage(state.breakdown.freeBytes)))
                    Summary(state.breakdown)
                    if (low) FilesProgressBar(state.breakdown.usedBytes / state.breakdown.totalBytes.coerceAtLeast(1).toFloat(), color = colors.danger)
                    else UsageBar(state.breakdown)
                    Column {
                        Text(stringResource(R.string.storage_breakdown), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                        legend.forEach { (cat, label, color) ->
                            val bytes = state.breakdown.usage[cat] ?: 0L
                            val target = cat.toFileCategory()
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .clickable(enabled = target != null, role = Role.Button) { target?.let(onOpenCategory) }
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(10.dp).background(color, CircleShape))
                                FilesIcon(cat.icon(), null, Modifier.size(22.dp), tint = color)
                                Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text(formatStorage(bytes), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionCard(FilesIcons.Cleaning, colors.brand, stringResource(R.string.storage_clean_title), stringResource(R.string.storage_clean_body), onFreeUpSpace)
                        ActionCard(FilesIcons.Delete, colors.danger, stringResource(R.string.storage_trash), stringResource(R.string.storage_trash_body), onOpenTrash)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionCard(icon: Int, tint: Color, title: String, body: String, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(colors.chip)
            .clickable(role = Role.Button, onClick = onClick).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        com.cyberav3s.core.designsystem.component.FileTile(icon, size = 44.dp, tint = tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
        FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
    }
}

@Composable
private fun StorageSkeleton() {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SkeletonBlock(Modifier.width(160.dp).height(28.dp))
            SkeletonBlock(Modifier.width(200.dp).height(14.dp))
        }
        SkeletonBlock(Modifier.fillMaxWidth().height(14.dp), cornerRadius = 7.dp)
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SkeletonBlock(Modifier.width(96.dp).height(18.dp))
            repeat(6) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SkeletonBlock(Modifier.size(22.dp), cornerRadius = 11.dp)
                    SkeletonBlock(Modifier.weight(1f).height(16.dp))
                    SkeletonBlock(Modifier.width(56.dp).height(14.dp))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { SkeletonBlock(Modifier.fillMaxWidth().height(76.dp), cornerRadius = 12.dp) } }
    }
}

@Composable
private fun CheckingRing() {
    val colors = FilesTheme.colors
    val still = com.cyberav3s.core.designsystem.motion.reduceMotion
    val angle = if (still) {
        0f
    } else {
        androidx.compose.animation.core.rememberInfiniteTransition(
            label = "ring"
        ).animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = androidx.compose.animation.core.infiniteRepeatable<Float>(
                animation = androidx.compose.animation.core.tween(
                    durationMillis = 1100,
                    easing = androidx.compose.animation.core.LinearEasing
                ),
                repeatMode = androidx.compose.animation.core.RepeatMode.Restart
            ),
            label = "ring-turn"
        ).value
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.Canvas(Modifier.size(120.dp)) {
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawArc(colors.surfaceHigh, 0f, 360f, useCenter = false, style = stroke)
            drawArc(colors.brand, angle - 90f, 90f, useCenter = false, style = stroke)
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.storage_checking), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
    }
}

@Composable
private fun Summary(b: StorageBreakdown) {
    val colors = FilesTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.storage_used, formatStorage(b.usedBytes)), style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
        Text(stringResource(R.string.storage_of_total, formatStorage(b.totalBytes), formatStorage(b.freeBytes)), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
    }
}

@Composable
private fun UsageBar(b: StorageBreakdown) {
    val total = b.totalBytes.coerceAtLeast(1).toFloat()
    Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(FilesTheme.colors.surfaceHigh), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        legend.forEach { (cat, _, color) ->
            val f = (b.usage[cat] ?: 0L) / total
            if (f > 0.002f) Box(Modifier.weight(f).fillMaxHeight().background(color))
        }
        val free = b.freeBytes / total
        if (free > 0.002f) Box(Modifier.weight(free).fillMaxHeight())
    }
}

@Composable
internal fun OtherStorageScreen(
    volumes: List<com.cyberav3s.core.model.StorageVolumeInfo>?,
    servers: List<com.cyberav3s.core.network.NetworkServer>,
    onBack: () -> Unit,
    onOpenVolume: (String) -> Unit,
    onAddServer: () -> Unit,
    onOpenServer: (Long) -> Unit,
    driveEmail: String? = null,
    onOpenDrive: () -> Unit = {},
) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(stringResource(R.string.other_title), onBack, stringResource(R.string.storage_back))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                volumes == null -> repeat(2) { SkeletonBlock(Modifier.fillMaxWidth().height(64.dp)) }
                volumes.isEmpty() -> StorageCard(FilesIcons.Usb, stringResource(R.string.other_usb), stringResource(R.string.other_usb_none), null, trailing = FilesIcons.Add)
                else -> volumes.forEach { v ->
                    StorageCard(
                        if (v.label.contains("USB", ignoreCase = true)) FilesIcons.Usb else FilesIcons.SdCard, v.label,
                        stringResource(R.string.other_used_of, formatStorage(v.usedBytes), formatStorage(v.totalBytes)),
                        onClick = { onOpenVolume(v.path) },
                    )
                }
            }
            StorageCard(FilesIcons.Cloud, stringResource(R.string.other_drive), driveEmail ?: stringResource(R.string.other_drive_connect), onClick = onOpenDrive, logo = com.cyberav3s.core.designsystem.R.drawable.logo_google_drive)
            servers.forEach { s ->
                StorageCard(FilesIcons.Network, s.displayName, "${s.protocol.label} · ${s.host}", onClick = { onOpenServer(s.id) })
            }
            StorageCard(
                FilesIcons.Folder, stringResource(R.string.other_network), stringResource(R.string.other_add_server),
                onClick = onAddServer, trailing = FilesIcons.Add,
            )
        }
    }
}

@Composable
private fun StorageCard(icon: Int, title: String, subtitle: String, onClick: (() -> Unit)?, trailing: Int = FilesIcons.ChevronRight, logo: Int? = null) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(colors.tile)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (logo != null) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(logo), null, Modifier.size(24.dp))
        else FilesIcon(icon, null, Modifier.size(24.dp), tint = colors.textPrimary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1)
        }
        FilesIcon(trailing, null, Modifier.size(20.dp), tint = colors.textTertiary)
    }
}

internal val StorageBreakdown.isLow: Boolean
    get() = totalBytes > 0 && (freeBytes < totalBytes / 20 || freeBytes < 2L * 1024 * 1024 * 1024)
