package com.cyberav3s.feature.browser.impl

import androidx.compose.foundation.layout.aspectRatio
import com.cyberav3s.core.designsystem.component.FilesLoadingState
import androidx.activity.compose.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import com.cyberav3s.core.data.operation.FileClip
import com.cyberav3s.core.data.operation.ClipKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.Breadcrumb
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.bottomAction
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.ViewMode
import com.cyberav3s.core.ui.FileGridItem
import com.cyberav3s.core.ui.FileRow
import com.cyberav3s.core.ui.labelRes
import com.cyberav3s.feature.browser.api.PickerKind

@Composable
internal fun BrowserScreen(
    uiState: BrowserUiState,
    onAction: (BrowserAction) -> Unit,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onCrumb: (path: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = uiState as? BrowserUiState.Content
    val selecting = content?.selection?.isNotEmpty() == true
    BackHandler(enabled = selecting) { onAction(BrowserAction.ClearSelection) }

    Box(modifier.fillMaxSize().background(FilesTheme.colors.bgApp)) {
        Column(Modifier.fillMaxSize()) {
            if (content != null && selecting) {
                SelectionTopBar(content.selection.size, content.selection.size == content.items.size, onAction)
            } else {
                FilesTopBar(title = titleText(uiState), onBack = onBack, backDescription = stringResource(R.string.browser_back)) {
                    FilesIconButton(FilesIcons.Search, stringResource(R.string.browser_search), onSearch)
                    if (content != null) OverflowMenu(content, onAction)
                }
            }
            when (uiState) {
                BrowserUiState.Loading -> LoadingList()
                is BrowserUiState.Error -> if (uiState.restrictedPath != null) RestrictedAccess(uiState.restrictedPath) { onAction(BrowserAction.Reload) }
                else CenteredHero(stringResource(R.string.browser_error_title), stringResource(R.string.browser_error_body))
                is BrowserUiState.Content -> BrowserContent(uiState, selecting, onAction, onCrumb)
            }
        }
        if (content != null) {
            if (selecting) {
                SelectionActionBar(content, onAction, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp))
            } else if (content.isDirectory && content.clip != null) {
                PasteBar(
                    content.clip, content.canPaste, onAction,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
                        .bottomAction(),
                )
            }
            BrowserOverlays(content, onAction)
        }
    }
}

@Composable
private fun titleText(state: BrowserUiState): String {
    val title = when (state) {
        is BrowserUiState.Content -> state.title
        is BrowserUiState.Error -> state.title
        BrowserUiState.Loading -> return ""
    }
    return when (title) {
        is BrowserTitle.Folder -> if (title.isStorageRoot || title.name.isEmpty()) stringResource(R.string.browser_storage_root) else title.name
        is BrowserTitle.Category -> stringResource(title.category.labelRes)
        BrowserTitle.Recents -> stringResource(R.string.browser_title_recents)
        BrowserTitle.Starred -> stringResource(R.string.browser_title_starred)
    }
}

@Composable
private fun SelectionTopBar(count: Int, allSelected: Boolean, onAction: (BrowserAction) -> Unit) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp).height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIconButton(FilesIcons.Close, stringResource(R.string.browser_close_selection), { onAction(BrowserAction.ClearSelection) })
        Text(
            pluralStringResource(R.plurals.browser_selected_count, count, count),
            Modifier.weight(1f).padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium, color = FilesTheme.colors.textPrimary,
        )
        FilesIconButton(FilesIcons.Check, stringResource(R.string.browser_select_all), { onAction(BrowserAction.ToggleSelectAll) })
    }
}

@Composable
private fun OverflowMenu(state: BrowserUiState.Content, onAction: (BrowserAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilesIconButton(FilesIcons.More, stringResource(R.string.browser_more), { expanded = true })
        com.cyberav3s.core.designsystem.component.FilesMenu(expanded, { expanded = false }) {
            if (state.isDirectory) {
                com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.browser_new_folder), { expanded = false; onAction(BrowserAction.NewFolder) }, icon = FilesIcons.FolderNew)
            }
            com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.browser_sort_view), { expanded = false; onAction(BrowserAction.OpenSortView) }, icon = FilesIcons.Sort)
            com.cyberav3s.core.designsystem.component.FilesMenuItem(stringResource(R.string.browser_select_all), { expanded = false; onAction(BrowserAction.ToggleSelectAll) }, icon = FilesIcons.Check)
            if (state.isDirectory) {
                com.cyberav3s.core.designsystem.component.FilesMenuItem(
                    stringResource(R.string.browser_show_hidden), { expanded = false; onAction(BrowserAction.ToggleHidden) },
                    icon = FilesIcons.Visibility, checked = state.showHidden,
                )
            }
        }
    }
}

@Composable
private fun BrowserContent(
    state: BrowserUiState.Content,
    selecting: Boolean,
    onAction: (BrowserAction) -> Unit,
    onCrumb: (String) -> Unit,
) {
    val chips = filterChipsFor(state.title)
    var chip by remember(state.title) { mutableStateOf<Set<String>?>(null) }
    val shownAll = remember(state.items, chip) {
        chip?.let { exts -> state.items.filter { com.cyberav3s.core.model.FileTypes.extensionOf(it.name) in exts } } ?: state.items
    }
    val imagesCategory = (state.title as? BrowserTitle.Category)?.category == com.cyberav3s.core.model.FileCategory.Images
    var byFolder by androidx.compose.runtime.saveable.rememberSaveable(state.title) { mutableStateOf(false) }
    var openFolder by androidx.compose.runtime.saveable.rememberSaveable(state.title) { mutableStateOf<String?>(null) }
    val inFolder = byFolder && imagesCategory && openFolder != null
    BackHandler(enabled = inFolder && !selecting) { openFolder = null }
    val folders = remember(shownAll, byFolder) { if (byFolder && imagesCategory) folderGroups(shownAll) else emptyList() }
    val shown = remember(shownAll, openFolder, inFolder) {
        if (inFolder) shownAll.filter { !it.isDirectory && it.path.substringBeforeLast('/', "") == openFolder } else shownAll
    }
    Column(Modifier.fillMaxSize()) {
        if (!selecting && imagesCategory) Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ControlChip(FilesIcons.Image, stringResource(R.string.browser_images_all), { byFolder = false; openFolder = null }, selected = !byFolder)
            ControlChip(FilesIcons.Folder, stringResource(R.string.browser_images_folders), { byFolder = true; openFolder = null }, selected = byFolder)
        }
        if (!selecting && inFolder) {
            Breadcrumb(
                segments = listOf(stringResource(R.string.browser_images_folders), openFolder.orEmpty().substringAfterLast('/')),
                onSegmentClick = { if (it == 0) openFolder = null },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
        }
        if (!selecting && chips.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ControlChip(FilesIcons.Folder, stringResource(R.string.chip_all), { chip = null }, selected = chip == null)
            chips.forEach { (label, exts) -> ControlChip(FilesIcons.Folder, label, { chip = exts }, selected = chip == exts) }
        }
        if (!selecting) {
            if (state.isDirectory && state.crumbs.isNotEmpty()) {
                val root = stringResource(R.string.browser_storage_root)
                Breadcrumb(
                    segments = state.crumbs.map { it.label ?: root },
                    onSegmentClick = { onCrumb(state.crumbs[it].path) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                ControlChip(FilesIcons.Sort, stringResource(sortLabel(state.sort.field)), { onAction(BrowserAction.OpenSortView) })
                val grid = state.viewMode == ViewMode.Grid
                ControlChip(
                    if (grid) FilesIcons.Grid else FilesIcons.List,
                    stringResource(if (grid) R.string.browser_view_grid else R.string.browser_view_list),
                    { onAction(BrowserAction.SetViewMode(if (grid) ViewMode.List else ViewMode.Grid)) },
                )
                if (state.title is BrowserTitle.Category && shownAll.isNotEmpty()) {
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    val count = when {
                        byFolder && imagesCategory && !inFolder -> pluralStringResource(R.plurals.browser_folder_count, folders.size, folders.size)
                        else -> pluralStringResource(com.cyberav3s.core.ui.R.plurals.file_items_count, shown.size, shown.size)
                    }
                    Text(count, style = MaterialTheme.typography.bodySmall, color = com.cyberav3s.core.designsystem.theme.FilesTheme.colors.textTertiary, maxLines = 1)
                }
            }
        }
        if (shown.isEmpty()) {
            when {
                state.isDirectory -> CenteredHero(stringResource(R.string.browser_empty_folder_title), stringResource(R.string.browser_empty_folder_body))
                state.title == BrowserTitle.Starred -> CenteredHero(stringResource(R.string.browser_empty_starred_title), stringResource(R.string.browser_empty_starred_body), FilesIcons.StarOutline)
                state.title == BrowserTitle.Recents -> CenteredHero(stringResource(R.string.browser_empty_recents_title), stringResource(R.string.browser_empty_recents_body), FilesIcons.DocRound)
                else -> CenteredHero(stringResource(R.string.browser_empty_list_title), stringResource(R.string.browser_empty_list_body))
            }
            return@Column
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 104.dp + com.cyberav3s.core.designsystem.component.BottomOverlays.playerInset // clears action bar + mini player
        val pad = PaddingValues(start = if (state.viewMode == ViewMode.Grid) 20.dp else 12.dp, end = if (state.viewMode == ViewMode.Grid) 20.dp else 12.dp, top = 4.dp, bottom = bottom)
        if (byFolder && imagesCategory && !inFolder) {
            ImageFolders(folders, state.viewMode == ViewMode.Grid, pad) { f -> openFolder = f.path }
        } else if (state.viewMode == ViewMode.Grid) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3), contentPadding = pad,
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(shown, key = { it.path }) { item ->
                    FileGridItem(item, onClick = { onAction(BrowserAction.ItemClick(item)) }, selected = item.path in state.selection, onLongClick = { onAction(BrowserAction.ItemLongClick(item)) })
                }
            }
        } else {
            var menuItemPath by remember { mutableStateOf<String?>(null) }
            LazyColumn(contentPadding = pad) {
                items(shown, key = { it.path }) { item ->
                    val starred = item.path in state.starred
                    FileRow(
                        item = item, onClick = { onAction(BrowserAction.ItemClick(item)) },
                        selected = item.path in state.selection,
                        onLongClick = { onAction(BrowserAction.ItemLongClick(item)) },
                        onMoreClick = { menuItemPath = item.path },
                        moreMenu = {
                            if (menuItemPath == item.path) {
                                com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenu(
                                    expanded = true,
                                    onDismissRequest = { menuItemPath = null },
                                ) {
                                    fun pick(action: BrowserAction) { menuItemPath = null; onAction(action) }
                                    if (!item.isDirectory) {
                                        com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_open_with), FilesIcons.OpenWith, { pick(BrowserAction.OpenWith(item)) })
                                        com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.action_share), FilesIcons.Share, { pick(BrowserAction.Share(listOf(item.path))) })
                                        com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_send_nearby), FilesIcons.Nearby, { pick(BrowserAction.SendNearby(listOf(item.path))) })
                                    }
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(
                                        stringResource(if (starred) R.string.options_remove_star else R.string.options_add_star),
                                        if (starred) FilesIcons.Star else FilesIcons.StarOutline,
                                        { pick(BrowserAction.ToggleStar(item)) },
                                    )
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_copy_to), FilesIcons.FileRound, { pick(BrowserAction.Pick(PickerKind.Copy, listOf(item.path))) })
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_move_to), FilesIcons.Move, { pick(BrowserAction.Pick(PickerKind.Move, listOf(item.path))) })
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_rename), FilesIcons.Rename, { pick(BrowserAction.RequestRename(item)) })
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_add_safe), FilesIcons.LockRound, { pick(BrowserAction.AddToSafe(listOf(item.path))) })
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.options_details), FilesIcons.Info, { pick(BrowserAction.ShowDetails(item)) })
                                    com.cyberav3s.core.designsystem.component.FilesLiquidGlassMenuItem(stringResource(R.string.action_delete), FilesIcons.Delete, { pick(BrowserAction.RequestDelete(listOf(item.path))) }, destructive = true)
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

private data class ImageFolder(val path: String, val name: String, val count: Int, val cover: com.cyberav3s.core.model.FileItem, val modified: Long) {
    fun asItem() = com.cyberav3s.core.model.FileItem(path, name, true, 0L, modified, childCount = count)
}

private fun folderGroups(items: List<com.cyberav3s.core.model.FileItem>): List<ImageFolder> =
    items.filter { !it.isDirectory }
        .groupBy { it.path.substringBeforeLast('/', "") }
        .filterKeys { it.isNotEmpty() }
        .map { (dir, files) ->
            val newest = files.maxBy { it.modifiedMillis }
            ImageFolder(dir, dir.substringAfterLast('/'), files.size, newest, newest.modifiedMillis)
        }
        .sortedByDescending { it.modified }

@Composable
private fun ImageFolders(folders: List<ImageFolder>, grid: Boolean, pad: PaddingValues, onOpen: (ImageFolder) -> Unit) {
    val colors = com.cyberav3s.core.designsystem.theme.FilesTheme.colors
    if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2), contentPadding = pad,
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(folders, key = { it.path }) { f ->
                Column(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable { onOpen(f) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).background(colors.chip)) {
                        com.cyberav3s.core.ui.FileThumbnail(f.cover, Modifier.fillMaxSize())
                    }
                    Text(f.name, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(pluralStringResource(R.plurals.browser_folder_images, f.count, f.count), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
        }
    } else {
        LazyColumn(contentPadding = pad) {
            items(folders, key = { it.path }) { f ->
                Row(
                    Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).clickable { onOpen(f) }.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    com.cyberav3s.core.ui.FileLeadingTile(f.cover)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(f.name, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(pluralStringResource(R.plurals.browser_folder_images, f.count, f.count), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    com.cyberav3s.core.designsystem.icon.FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
                }
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
private fun filterChipsFor(title: BrowserTitle): List<Pair<String, Set<String>>> = emptyList()

internal fun sortLabel(field: SortField): Int = when (field) {
    SortField.Name -> R.string.browser_sort_name
    SortField.Size -> R.string.browser_sort_size
    SortField.Date -> R.string.browser_sort_date
    SortField.Type -> R.string.browser_sort_type
}

@Composable
private fun SelectionActionBar(state: BrowserUiState.Content, onAction: (BrowserAction) -> Unit, modifier: Modifier) {
    val items = state.selectedItems
    val paths = items.map { it.path }
    val onlyFiles = items.none { it.isDirectory }
    FilesActionBar(
        modifier = modifier,
        items = listOf(
            ActionBarItem(FilesIcons.Share, stringResource(R.string.action_share), { onAction(BrowserAction.Share(paths)) }, enabled = onlyFiles),
            ActionBarItem(FilesIcons.FileRound, stringResource(R.string.action_copy), { onAction(BrowserAction.Clip(ClipKind.Copy, paths)) }),
            ActionBarItem(FilesIcons.Move, stringResource(R.string.action_move), { onAction(BrowserAction.Clip(ClipKind.Move, paths)) }),
            ActionBarItem(FilesIcons.Delete, stringResource(R.string.action_delete), { onAction(BrowserAction.RequestDelete(paths)) }),
            ActionBarItem(FilesIcons.Compress, stringResource(R.string.action_compress), { onAction(BrowserAction.RequestCompress(paths)) }),
        ),
    )
}

@Composable
private fun PasteBar(clip: FileClip, canPaste: Boolean, onAction: (BrowserAction) -> Unit, modifier: Modifier) {
    androidx.compose.foundation.layout.Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.cyberav3s.core.designsystem.component.FilesSecondaryButton(
            text = stringResource(R.string.action_cancel),
            onClick = { onAction(BrowserAction.ClearClip) },
            modifier = Modifier.weight(1f),
        )
        com.cyberav3s.core.designsystem.component.FilesPrimaryButton(
            text = stringResource(R.string.paste_here),
            onClick = { onAction(BrowserAction.Paste) },
            enabled = canPaste,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun CenteredHero(title: String, body: String, icon: Int = FilesIcons.FolderRound) {
    Box(Modifier.fillMaxSize().padding(bottom = 64.dp), contentAlignment = Alignment.Center) {
        FilesHero(icon = icon, title = title, body = body)
    }
}

@Composable
private fun LoadingList() {
    FilesLoadingState()
}

@Composable
private fun RestrictedAccess(path: String, onGranted: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data
        if (uri != null && com.cyberav3s.core.data.storage.RestrictedStorage.takeGrant(uri)) onGranted()
        else com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.browser_restricted_denied, long = true)
    }
    val installer = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        if (!com.cyberav3s.core.data.storage.RestrictedStorage.needsInstallerAccess(path)) onGranted()
        else com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.browser_restricted_denied, long = true)
    }
    val obb = remember(path) { com.cyberav3s.core.data.storage.RestrictedStorage.needsInstallerAccess(path) }
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        com.cyberav3s.core.designsystem.component.FilesHero(
            FilesIcons.LockRound, stringResource(R.string.browser_restricted_title),
            stringResource(if (obb) R.string.browser_restricted_obb_body else R.string.browser_restricted_body),
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(28.dp))
        if (obb) {
            com.cyberav3s.core.designsystem.component.FilesPrimaryButton(
                stringResource(R.string.browser_restricted_obb_allow),
                { runCatching { installer.launch(com.cyberav3s.core.data.storage.RestrictedStorage.installerAccessIntent()) } },
            )
        } else {
            com.cyberav3s.core.designsystem.component.FilesPrimaryButton(
                stringResource(R.string.browser_restricted_allow),
                { runCatching { launcher.launch(com.cyberav3s.core.data.storage.RestrictedStorage.accessIntent(path)) } },
            )
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
            com.cyberav3s.core.designsystem.component.FilesSecondaryButton(
                stringResource(R.string.browser_restricted_system),
                { runCatching { context.startActivity(com.cyberav3s.core.data.storage.RestrictedStorage.systemFilesIntent(path)) } },
            )
        }
    }
}
