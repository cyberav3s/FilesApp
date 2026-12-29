package com.cyberav3s.feature.home.impl

import com.cyberav3s.core.designsystem.icon.FilesIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.CategoryTile
import com.cyberav3s.core.designsystem.component.ChipTile
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.SkeletonBlock
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileCategory
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.FileRowStyle
import com.cyberav3s.core.ui.formatStorage
import com.cyberav3s.core.ui.icon
import com.cyberav3s.core.ui.labelRes

class HomeNavigator(
    val onCategory: (FileCategory) -> Unit,
    val onAndroidFolder: () -> Unit,
    val onPhoneStorage: () -> Unit,
    val onOtherStorage: () -> Unit,
    val onStarred: () -> Unit,
    val onSafeFolder: () -> Unit,
    val onViewAllRecents: () -> Unit,
    val onFile: (FileItem) -> Unit,
    val onSearch: () -> Unit,
    val onSettings: () -> Unit,
    val onNowPlaying: () -> Unit,
    val onScan: () -> Unit = {},
    val onFreeUpSpace: () -> Unit = {},
    val onApps: () -> Unit = {},
    val onTrash: () -> Unit = {},
    val onMenu: () -> Unit = {},
)

@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    navigator: HomeNavigator,
    modifier: Modifier = Modifier,
    account: com.cyberav3s.core.cloud.CloudAccount? = null,
) {
    Box(modifier.fillMaxSize().background(FilesTheme.colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            HomeAppBar(navigator, account)
            when (uiState) {
                HomeUiState.Loading -> HomeSkeleton()
                HomeUiState.Error -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(stringResource(R.string.home_error), color = FilesTheme.colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                is HomeUiState.Success -> HomeContent(uiState, navigator)
            }
        }
        if (uiState is HomeUiState.Success && uiState.showCoachMark) {
            CoachMark(onDismiss = { onAction(HomeAction.CoachMarkDismissed) })
        } else if (uiState is HomeUiState.Success && uiState.phone?.isLow() == true) {
            LowStorageBanner(navigator.onFreeUpSpace, Modifier.align(Alignment.BottomCenter))
        }
    }
}

internal fun com.cyberav3s.core.model.StorageVolumeInfo.isLow(): Boolean =
    totalBytes > 0 && (freeBytes < totalBytes / 20 || freeBytes < 2L * 1024 * 1024 * 1024)

@Composable
private fun LowStorageBanner(onClick: () -> Unit, modifier: Modifier = Modifier) {
    var dismissed by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (dismissed) return
    val colors = FilesTheme.colors
    Row(
        modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(start = 16.dp, end = 16.dp, bottom = 96.dp + com.cyberav3s.core.ui.LocalBottomOverlayPadding.current)
            .fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceHigh)
            .clickable(role = Role.Button, onClick = onClick).padding(start = 16.dp, end = 4.dp).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(FilesIcons.Warning, null, Modifier.size(20.dp), tint = colors.danger)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.home_storage_low), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        FilesIconButton(FilesIcons.Close, stringResource(R.string.home_storage_low_dismiss), { dismissed = true })
    }
}

@Composable
private fun HomeAppBar(navigator: HomeNavigator, account: com.cyberav3s.core.cloud.CloudAccount?) {
    Row(
        modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIconButton(FilesIcons.Menu, stringResource(R.string.home_menu), navigator.onMenu)
        Spacer(Modifier.weight(1f))
        FilesIconButton(FilesIcons.Search, stringResource(R.string.home_search), navigator.onSearch)
        FilesIconButton(FilesIcons.Scan, stringResource(R.string.home_scan), navigator.onScan)
        FilesIconButton(FilesIcons.SettingsOutline, stringResource(R.string.home_settings), navigator.onSettings)
    }
}

@Composable
private fun HomeContent(state: HomeUiState.Success, navigator: HomeNavigator) {
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 80.dp
    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item { Section(stringResource(R.string.home_categories)) { CategoryGrid(state.categorySizes, state.installedAppsBytes, navigator) } }
        item {
            Section(stringResource(R.string.home_all_storage)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ChipTile(
                        FilesIcons.PhoneStorage,
                        stringResource(R.string.home_phone_storage),
                        navigator.onPhoneStorage,
                        Modifier.weight(1f),
                        subtitle = state.phone?.let { stringResource(R.string.home_storage_free, formatStorage(it.freeBytes)) },
                    )
                    ChipTile(
                        FilesIcons.OtherStorage,
                        stringResource(R.string.home_other_storage),
                        navigator.onOtherStorage,
                        Modifier.weight(1f),
                        subtitle = stringResource(R.string.home_other_storage_subtitle),
                    )
                }
            }
        }
        item {
            Section(stringResource(R.string.home_collection)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ChipTile(FilesIcons.Starred, stringResource(R.string.home_starred), navigator.onStarred, Modifier.weight(1f))
                    ChipTile(FilesIcons.LockFilled, stringResource(R.string.home_safe_folder), navigator.onSafeFolder, Modifier.weight(1f))
                }
            }
        }

        if (state.recents.isNotEmpty()) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.home_recents),
                            style = MaterialTheme.typography.titleSmall,
                            color = FilesTheme.colors.textPrimary
                        )

                        Text(
                            stringResource(R.string.home_view_all),
                            style = MaterialTheme.typography.labelMedium,
                            color = FilesTheme.colors.brand,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClick = navigator.onViewAllRecents
                                )
                                .padding(
                                    vertical = 8.dp,
                                    horizontal = 4.dp
                                )
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        state.recents.forEach { file ->
                            androidx.compose.runtime.key(file.path) {
                                FileRow(
                                    item = file,
                                    onClick = {
                                        navigator.onFile(file)
                                    },
                                    style = FileRowStyle.Compact
                                )
                            }
                        }
                    }
                }
            }
        }

    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = FilesTheme.colors.textPrimary)
        content()
    }
}

@Composable
private fun CategoryGrid(
    categorySizes: Map<FileCategory, Long>,
    installedAppsBytes: Long?,
    navigator: HomeNavigator,
) {
    val androidLabel = stringResource(com.cyberav3s.core.ui.R.string.category_android)
    fun cat(c: FileCategory): () -> Unit = { navigator.onCategory(c) }
    fun sizeOf(c: FileCategory): String? = categorySizes[c]?.let(::formatStorage)
    data class Tile(val icon: Int, val label: String, val tint: androidx.compose.ui.graphics.Color, val size: String?, val click: () -> Unit)
    fun tint(k: com.cyberav3s.core.model.FileKind) = com.cyberav3s.core.ui.kindTint(k)
    val tiles = listOf(
        Tile(FileCategory.Images.icon(), stringResource(FileCategory.Images.labelRes), tint(com.cyberav3s.core.model.FileKind.Image), sizeOf(FileCategory.Images), cat(FileCategory.Images)),
        Tile(FileCategory.Videos.icon(), stringResource(FileCategory.Videos.labelRes), tint(com.cyberav3s.core.model.FileKind.Video), sizeOf(FileCategory.Videos), cat(FileCategory.Videos)),
        Tile(FileCategory.Audio.icon(), stringResource(FileCategory.Audio.labelRes), tint(com.cyberav3s.core.model.FileKind.Audio), sizeOf(FileCategory.Audio), cat(FileCategory.Audio)),
        Tile(FileCategory.Documents.icon(), stringResource(FileCategory.Documents.labelRes), tint(com.cyberav3s.core.model.FileKind.Document), sizeOf(FileCategory.Documents), cat(FileCategory.Documents)),
        Tile(FileCategory.Apps.icon(), stringResource(R.string.home_apps), androidx.compose.ui.graphics.Color(0xFF4F46E5), installedAppsBytes?.let(::formatStorage), navigator.onApps),
        Tile(FileCategory.Archives.icon(), stringResource(FileCategory.Archives.labelRes), tint(com.cyberav3s.core.model.FileKind.Archive), sizeOf(FileCategory.Archives), cat(FileCategory.Archives)),
        Tile(FilesIcons.Android, androidLabel, tint(com.cyberav3s.core.model.FileKind.Apk), sizeOf(FileCategory.Apps), navigator.onAndroidFolder),
        Tile(FileCategory.Code.icon(), stringResource(FileCategory.Code.labelRes), tint(com.cyberav3s.core.model.FileKind.Code), sizeOf(FileCategory.Code), cat(FileCategory.Code)),
        Tile(FileCategory.Contacts.icon(), stringResource(FileCategory.Contacts.labelRes), tint(com.cyberav3s.core.model.FileKind.Contact), sizeOf(FileCategory.Contacts), cat(FileCategory.Contacts)),
    )
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { t -> CategoryTile(t.icon, t.label, t.click, Modifier.weight(1f), tint = t.tint, subtitle = t.size) }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SkeletonBlock(Modifier.width(96.dp).height(18.dp))
            repeat(3) { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(3) { SkeletonBlock(Modifier.weight(1f).height(56.dp)) } } }
        }
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SkeletonBlock(Modifier.width(88.dp).height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { repeat(2) { SkeletonBlock(Modifier.weight(1f).height(48.dp)) } }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SkeletonBlock(Modifier.width(72.dp).height(18.dp))
                SkeletonBlock(Modifier.width(52.dp).height(18.dp))
            }
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkeletonBlock(Modifier.size(56.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SkeletonBlock(Modifier.fillMaxWidth(0.7f).height(14.dp))
                        SkeletonBlock(Modifier.fillMaxWidth(0.4f).height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachMark(onDismiss: () -> Unit) {
    val colors = FilesTheme.colors
    Box(
        Modifier.fillMaxSize().background(colors.scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        Column(
            Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 52.dp, end = 20.dp)
                .width(220.dp).clip(RoundedCornerShape(16.dp)).background(colors.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.coach_title), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(stringResource(R.string.coach_body), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            Text(
                stringResource(R.string.coach_got_it),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onBrand,
                modifier = Modifier.align(Alignment.End).clip(CircleShape).background(colors.brand)
                    .clickable(role = Role.Button, onClick = onDismiss).padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

private val previewItems = listOf(
    FileItem("/a/recompa.apk", "recompa.apk", false, 9_000_000, System.currentTimeMillis() - 20 * 3_600_000L),
    FileItem("/a/Romans.2017.WEB-DLRip-A.zip", "Romans.2017.WEB-DLRip-A.zip", false, 1_350_000_000, 0L),
)

@Preview(showBackground = true, widthDp = 375, heightDp = 812)
@Composable
private fun HomeDarkPreview() = FilesAppTheme(darkTheme = true) {
    HomeScreen(HomeUiState.Success(previewItems, null, null, false), {}, previewNavigator)
}

@Preview(showBackground = true, widthDp = 375, heightDp = 812)
@Composable
private fun HomeLightPreview() = FilesAppTheme(darkTheme = false) {
    HomeScreen(HomeUiState.Success(previewItems, null, null, false), {}, previewNavigator)
}

private val previewNavigator = HomeNavigator({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
