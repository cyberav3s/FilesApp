package com.cyberav3s.feature.clean.impl

import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.ScanProgress
import com.cyberav3s.core.model.JunkGroup
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesHero
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.CleanCategory
import com.cyberav3s.core.model.CleanKind
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.formatStorage
import com.cyberav3s.feature.clean.api.CleanReviewRoute
import com.cyberav3s.feature.clean.api.CleanRoute

fun NavGraphBuilder.cleanScreen(onBack: () -> Unit, onReview: (CleanKind) -> Unit) {
    composable<CleanRoute> {
        val vm: CleanViewModel = hiltViewModel()
        val state by vm.uiState.collectAsStateWithLifecycle()
        CleanScreen(state, onReview, onBack)
    }
}

fun NavGraphBuilder.cleanReviewScreen(onBack: () -> Unit, onReviewDuplicates: () -> Unit) {
    composable<CleanReviewRoute> {
        val vm: CleanReviewViewModel = hiltViewModel()
        val state by vm.uiState.collectAsStateWithLifecycle()
        androidx.compose.runtime.LaunchedEffect(state.freed, state.allClean) { if (state.freed != null && state.allClean) onBack() }
        ReviewScreen(state, onBack, vm::toggle, vm::toggleAll, vm::requestDelete, vm::dismiss, vm::confirmDelete, vm::toggleGroup, onReviewDuplicates)
    }
}

private fun CleanKind.title() = when (this) {
    CleanKind.Junk -> R.string.clean_junk
    CleanKind.Duplicates -> R.string.clean_duplicates
    CleanKind.Large -> R.string.clean_large
    CleanKind.Installers -> R.string.clean_installers
}

private fun CleanKind.icon() = when (this) {
    CleanKind.Junk -> FilesIcons.Cleaning
    CleanKind.Duplicates -> FilesIcons.Copy
    CleanKind.Large -> FilesIcons.Download
    CleanKind.Installers -> FilesIcons.ApkRound
}

@Composable
internal fun CleanScreen(state: CleanUiState, onReview: (CleanKind) -> Unit, onBack: () -> Unit = {}) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(stringResource(R.string.clean_title), onBack, stringResource(R.string.clean_back))
        when (state) {
            is CleanUiState.Scanning -> ScanningRing(state.progress)
            is CleanUiState.Result -> if (state.scan.totalBytes == 0L && state.scan.categories.all { it.items.isEmpty() }) {
                Column(Modifier.fillMaxSize().padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    FilesHero(FilesIcons.Done, stringResource(R.string.clean_all_clean_title), stringResource(R.string.clean_all_clean_body, checkedAgo(state.scan.finishedAtMillis)), iconTint = colors.success)
                }
            } else CleanResults(state, onReview)
        }
    }
}

@Composable
private fun ScanningRing(p: ScanProgress?) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize().padding(bottom = 120.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        val fraction = p?.fraction ?: 0f
        Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                drawArc(colors.surfaceHigh, 0f, 360f, useCenter = false, style = stroke)
                drawArc(colors.brand, -90f, 360f * fraction, useCenter = false, style = stroke)
            }
            Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
        }
        Spacer(Modifier.height(32.dp))
        Text(stringResource(R.string.clean_scanning), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.clean_scanning_body, java.text.NumberFormat.getIntegerInstance().format(p?.itemsSeen ?: 0)),
            Modifier.padding(horizontal = 48.dp), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun checkedAgo(millis: Long): String {
    val minutes = ((System.currentTimeMillis() - millis) / 60_000).toInt()
    return if (minutes < 1) stringResource(R.string.clean_checked_now) else pluralStringResource(R.plurals.clean_checked_minutes, minutes, minutes)
}

@Composable
private fun CleanResults(state: CleanUiState.Result, onReview: (CleanKind) -> Unit) {
    val colors = FilesTheme.colors
    run {
        run {
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp + com.cyberav3s.core.ui.LocalBottomOverlayPadding.current),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.clean_can_free, formatStorage(state.scan.totalBytes)), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(stringResource(R.string.clean_summary_body), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                }
                items(state.scan.categories, key = { it.kind }) { c -> CleanCard(c, onReview) }
            }
        }
    }
}

@Composable
private fun CleanCard(category: CleanCategory, onReview: (CleanKind) -> Unit) {
    val colors = FilesTheme.colors
    val shape = RoundedCornerShape(12.dp)
    val empty = category.items.isEmpty()
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FileTile(category.kind.icon())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(category.kind.title()), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(
                if (empty) stringResource(R.string.clean_nothing)
                else pluralStringResource(R.plurals.clean_files_size, category.items.size, category.items.size, formatStorage(category.totalBytes)),
                style = MaterialTheme.typography.bodySmall, color = colors.textTertiary,
            )
        }
        if (!empty) {
            Text(
                stringResource(R.string.clean_review), style = MaterialTheme.typography.labelMedium, color = colors.textPrimary,
                modifier = Modifier.clip(CircleShape).background(colors.surfaceHigh).clickable(role = Role.Button) { onReview(category.kind) }.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
internal fun ReviewScreen(
    state: ReviewUiState,
    onBack: () -> Unit,
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onToggleGroup: (JunkGroup) -> Unit = {},
    onReviewDuplicates: () -> Unit = {},
) {
    val colors = FilesTheme.colors
    state.freed?.let { f ->
        Column(Modifier.fillMaxSize().background(colors.bgApp).navigationBarsPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            FilesHero(FilesIcons.Done, stringResource(R.string.clean_freed, formatStorage(f.bytes)), stringResource(R.string.clean_free_now, formatStorage(f.freeNow)), iconTint = colors.success)
            Spacer(Modifier.weight(1f))
            FilesPrimaryButton(stringResource(R.string.clean_done), onBack)
            if (state.kind != CleanKind.Duplicates && state.duplicatesLeft > 0) {
                Spacer(Modifier.height(12.dp))
                FilesSecondaryButton(stringResource(R.string.clean_review_duplicates), onReviewDuplicates)
            }
            Spacer(Modifier.height(24.dp))
        }
        return
    }
    Box(Modifier.fillMaxSize().background(colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar(stringResource(state.kind.title()), onBack, stringResource(R.string.clean_back)) {
                FilesIconButton(FilesIcons.Check, stringResource(R.string.clean_select_all), onToggleAll)
            }
            FilesBanner(
                FilesIcons.Info,
                stringResource(
                    when (state.kind) {
                        CleanKind.Duplicates -> R.string.clean_banner_duplicates
                        CleanKind.Large -> R.string.clean_banner_large
                        CleanKind.Junk -> R.string.clean_banner_junk
                        CleanKind.Installers -> R.string.clean_banner_installers
                    },
                ),
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (state.kind == CleanKind.Junk) LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp)) {
                items(state.junkGroups, key = { it.first }) { (group, items) ->
                    val selected = items.isNotEmpty() && items.all { it.path in state.selection }
                    val partly = !selected && items.any { it.path in state.selection }
                    JunkGroupRow(group, items, selected, partly) { onToggleGroup(group) }
                }
            } else LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 120.dp)) {
                items(state.items, key = { it.path }) { item ->
                    FileRow(item, onClick = { onToggle(item.path) }, selected = item.path in state.selection, onLongClick = { onToggle(item.path) })
                }
            }
        }
        FilesPrimaryButton(
            text = stringResource(R.string.clean_delete_size, formatStorage(state.selectedBytes)), onClick = onDelete, enabled = state.selection.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        )
        state.deleteProgress?.let { p ->
            com.cyberav3s.core.designsystem.component.FilesDeleteProgressDialog(stringResource(R.string.clean_deleting), p.done, p.total, p.name)
        }
        if (state.confirm) {
            FilesDialog(
                onDismissRequest = onDismiss,
                title = pluralStringResource(R.plurals.clean_confirm_title, state.selection.size, state.selection.size),
                body = stringResource(R.string.clean_confirm_body),
                actions = {
                    DialogButton(stringResource(R.string.clean_cancel), onDismiss)
                    DialogButton(stringResource(R.string.clean_delete), onConfirm, style = DialogButtonStyle.Danger)
                },
            )
        }
    }
}


@Composable
private fun JunkGroupRow(group: JunkGroup, items: List<FileItem>, selected: Boolean, partly: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    val enabled = items.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, role = Role.Checkbox, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(if (selected) colors.brand else androidx.compose.ui.graphics.Color.Transparent)
                .border(2.dp, if (selected || partly) colors.brand else colors.textTertiary, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) FilesIcon(FilesIcons.Check, null, Modifier.size(16.dp), tint = colors.onBrand)
            else if (partly) Box(Modifier.size(width = 10.dp, height = 2.dp).background(colors.brand))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(group.label()), style = MaterialTheme.typography.bodyLarge, color = if (enabled) colors.textPrimary else colors.textTertiary)
            val size = formatStorage(items.sumOf { it.sizeBytes })
            Text(
                when {
                    items.isEmpty() -> stringResource(R.string.clean_group_none)
                    group == JunkGroup.EmptyFolders -> pluralStringResource(R.plurals.clean_group_folders, items.size, size, items.size)
                    else -> pluralStringResource(R.plurals.clean_group_items, items.size, size, items.size)
                },
                style = MaterialTheme.typography.bodySmall, color = colors.textTertiary,
            )
        }
    }
}

private fun JunkGroup.label() = when (this) {
    JunkGroup.Thumbnails -> R.string.clean_group_thumbnails
    JunkGroup.Temporary -> R.string.clean_group_temporary
    JunkGroup.EmptyFolders -> R.string.clean_group_empty_folders
    JunkGroup.Logs -> R.string.clean_group_logs
}
