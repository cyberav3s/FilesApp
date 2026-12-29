package com.cyberav3s.feature.browser.impl

import android.os.Environment
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.data.operation.FileOperationManager
import com.cyberav3s.core.data.repository.FileOpException
import com.cyberav3s.core.data.repository.FileOperationsRepository
import com.cyberav3s.core.data.repository.FileRepository
import com.cyberav3s.core.data.repository.MediaRepository
import com.cyberav3s.core.data.repository.StarredRepository
import com.cyberav3s.core.data.repository.TrashRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.model.BrowserSource
import com.cyberav3s.core.model.FileCategory
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileOperation
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.core.model.ViewMode
import com.cyberav3s.core.model.comparator
import com.cyberav3s.feature.browser.api.BrowserRoute
import com.cyberav3s.feature.browser.api.PickerKind
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import com.cyberav3s.core.data.repository.FolderPrefs
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Crumb(val label: String?, val path: String)

sealed interface BrowserTitle {
    data class Folder(val name: String, val isStorageRoot: Boolean) : BrowserTitle
    data class Category(val category: FileCategory) : BrowserTitle
    data object Recents : BrowserTitle
    data object Starred : BrowserTitle
}

data class BrowserDeleteProgress(val done: Int, val total: Int, val name: String = "")

sealed interface BrowserOverlay {
    data object SortView : BrowserOverlay
    data class Options(val item: FileItem, val starred: Boolean) : BrowserOverlay
    data class Rename(val item: FileItem, val conflict: Boolean = false) : BrowserOverlay
    data class NewFolder(val conflict: Boolean = false) : BrowserOverlay
    data class Compress(val paths: List<String>, val defaultName: String) : BrowserOverlay
    data class Delete(val paths: List<String>, val retentionDays: Int) : BrowserOverlay
    data class Deleting(val progress: BrowserDeleteProgress) : BrowserOverlay
    data class Details(val item: FileItem, val sizeBytes: Long?) : BrowserOverlay
    data class ConfirmSafe(val paths: List<String>) : BrowserOverlay
}

sealed interface BrowserUiState {
    data object Loading : BrowserUiState
    data class Error(val title: BrowserTitle, val restrictedPath: String? = null) : BrowserUiState
    data class Content(
        val title: BrowserTitle,
        val crumbs: List<Crumb>,
        val items: List<FileItem>,
        val sort: SortOrder,
        val viewMode: ViewMode,
        val foldersFirst: Boolean,
        val showHidden: Boolean,
        val selection: Set<String>,
        val starred: Set<String>,
        val isDirectory: Boolean,
        val overlay: BrowserOverlay?,
        val folderOverride: Boolean = false,
        val clip: com.cyberav3s.core.data.operation.FileClip? = null,
        val canPaste: Boolean = false,
    ) : BrowserUiState {
        val selectedItems: List<FileItem> get() = items.filter { it.path in selection }
    }
}

sealed interface BrowserAction {
    data class ItemClick(val item: FileItem) : BrowserAction
    data class ItemLongClick(val item: FileItem) : BrowserAction
    data class ItemMore(val item: FileItem) : BrowserAction
    data object ClearSelection : BrowserAction
    data object ToggleSelectAll : BrowserAction
    data object DismissOverlay : BrowserAction
    data object OpenSortView : BrowserAction
    data class SetSort(val field: SortField) : BrowserAction
    data class SetViewMode(val mode: ViewMode) : BrowserAction
    data object ResetFolderPrefs : BrowserAction
    data object Reload : BrowserAction
    data object ToggleFoldersFirst : BrowserAction
    data object ToggleHidden : BrowserAction
    data object NewFolder : BrowserAction
    data class CheckName(val text: String) : BrowserAction
    data class ConfirmNewFolder(val name: String) : BrowserAction
    data class ConfirmRename(val name: String) : BrowserAction
    data class RequestRename(val item: FileItem) : BrowserAction
    data class RequestCompress(val paths: List<String>) : BrowserAction
    data class ConfirmCompress(
        val paths: List<String>, val name: String, val format: com.cyberav3s.core.model.ArchiveFormat,
        val level: com.cyberav3s.core.model.CompressionLevel, val password: String?, val splitMb: Int?,
        val options: com.cyberav3s.core.model.ArchiveOptions = com.cyberav3s.core.model.ArchiveOptions(),
    ) : BrowserAction
    data class RequestDelete(val paths: List<String>) : BrowserAction
    data class ConfirmDelete(val paths: List<String>) : BrowserAction
    data class ToggleStar(val item: FileItem) : BrowserAction
    data class Pick(val kind: PickerKind, val paths: List<String>) : BrowserAction
    data class Share(val paths: List<String>) : BrowserAction
    data class OpenWith(val item: FileItem) : BrowserAction
    data class ShowDetails(val item: FileItem) : BrowserAction
    data class AddToSafe(val paths: List<String>) : BrowserAction
    data class ConfirmAddToSafe(val paths: List<String>) : BrowserAction
    data class Clip(val kind: com.cyberav3s.core.data.operation.ClipKind, val paths: List<String>) : BrowserAction
    data object Paste : BrowserAction
    data object ClearClip : BrowserAction
    data class SendNearby(val paths: List<String>) : BrowserAction
}

sealed interface BrowserEvent {
    data class OpenItem(val item: FileItem) : BrowserEvent
    data class OpenWith(val item: FileItem) : BrowserEvent
    data class Share(val paths: List<String>) : BrowserEvent
    data class PickDestination(val kind: PickerKind, val paths: List<String>) : BrowserEvent
    data class Message(@StringRes val res: Int) : BrowserEvent
    data class AddToSafe(val paths: List<String>) : BrowserEvent
    data class SendNearby(val paths: List<String>) : BrowserEvent
    data class PluralMessage(@PluralsRes val res: Int, val count: Int) : BrowserEvent
    data class Trashed(val ids: List<Long>) : BrowserEvent
}

@OptIn(FlowPreview::class)
@HiltViewModel
class BrowserViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val files: FileRepository,
    private val media: MediaRepository,
    private val starred: StarredRepository,
    private val fileOps: FileOperationsRepository,
    private val trash: TrashRepository,
    private val userData: UserDataRepository,
    private val operations: FileOperationManager,
    private val clipboard: com.cyberav3s.core.data.operation.FileClipboard,
    private val folderPrefs: com.cyberav3s.core.data.repository.FolderPrefsRepository,
) : ViewModel() {

    private val route: BrowserRoute = savedStateHandle.toRoute()
    private val isDirectory = route.source == BrowserSource.Directory
    private val directory: String? = if (isDirectory) route.arg else null

    private val selection = MutableStateFlow<Set<String>>(emptySet())
    private val overlay = MutableStateFlow<BrowserOverlay?>(null)
    private val _events = Channel<BrowserEvent>(Channel.BUFFERED)
    val events: Flow<BrowserEvent> = _events.receiveAsFlow()

    private var currentItems: List<FileItem> = emptyList()
    private var currentStars: Set<String> = emptySet()
    private var prefsSnapshot = Prefs()

    private data class Prefs(
        val sort: SortOrder = SortOrder(),
        val view: ViewMode = ViewMode.List,
        val foldersFirst: Boolean = true,
        val hidden: Boolean = false,
        val retentionDays: Int = 30,
        val folderOverride: Boolean = false,
    )

    private val prefs: Flow<Prefs> = userData.userData
        .map { Prefs(it.defaultSort, it.viewMode, it.foldersFirst, it.showHidden, it.trashRetentionDays) }
        .combine(directory?.let(folderPrefs::observe) ?: flowOf(null)) { p, f -> if (f == null) p else p.copy(sort = f.sort, view = f.viewMode, folderOverride = true) }
        .distinctUntilChanged()
        .onEach { prefsSnapshot = it }

    private val title: BrowserTitle = when (route.source) {
        BrowserSource.Directory -> {
            val f = File(route.arg.orEmpty())
            BrowserTitle.Folder(f.name, isStorageRoot = f == Environment.getExternalStorageDirectory())
        }
        BrowserSource.Category -> BrowserTitle.Category(FileCategory.valueOf(route.arg.orEmpty()))
        BrowserSource.Recents -> BrowserTitle.Recents
        BrowserSource.Starred -> BrowserTitle.Starred
    }

    private val crumbs: List<Crumb> = directory?.let(::buildCrumbs).orEmpty()

    private val reload = MutableStateFlow(0)

    private val items: Flow<Result<List<FileItem>>> = prefs.combine(reload) { p, _ -> p }.flatMapLatest { p ->
        source(p).map { Result.success(it) }.catch { emit(Result.failure(it)) }
    }.onEach { r -> r.getOrNull()?.let { currentItems = it } }

    val uiState: StateFlow<BrowserUiState> = combine(
        items, prefs, selection, starred.observeStarredPaths().onEach { currentStars = it.toSet() }, overlay,
    ) { result, p, sel, stars, ov ->
        val list = result.getOrElse { e ->
            return@combine BrowserUiState.Error(title, (e as? com.cyberav3s.core.data.storage.RestrictedFolderException)?.path)
        }
        BrowserUiState.Content(
            title = title, crumbs = crumbs, items = list, sort = p.sort, viewMode = p.view, foldersFirst = p.foldersFirst,
            showHidden = p.hidden, selection = sel.intersect(list.map { it.path }.toSet()), starred = stars.toSet(),
            isDirectory = isDirectory, overlay = ov, folderOverride = p.folderOverride,
        ) as BrowserUiState
    }
        .combine(clipboard.clip) { s, clip ->
            if (s is BrowserUiState.Content) s.copy(clip = clip, canPaste = clip != null && directory != null && clip.canPasteInto(directory)) else s
        }
        .catch { emit(BrowserUiState.Error(title)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BrowserUiState.Loading)

    private fun source(p: Prefs): Flow<List<FileItem>> = when (route.source) {
        BrowserSource.Directory -> {
            val path = route.arg.orEmpty()
            files.observeChanges(path).debounce(300).onStart { emit(Unit) }
                .map { files.listDirectory(path, p.sort, p.hidden, p.foldersFirst) }
        }
        BrowserSource.Category ->
            media.observeCategory(FileCategory.valueOf(route.arg.orEmpty())).map { it.sortedWith(p.sort.comparator(p.foldersFirst)) }
        BrowserSource.Recents -> media.observeRecents(RECENTS_LIMIT)
        BrowserSource.Starred -> starred.observeStarredPaths().map { paths ->
            paths.mapNotNull { files.stat(it) }.sortedWith(p.sort.comparator(p.foldersFirst))
        }
    }

    fun onAction(action: BrowserAction) {
        when (action) {
            is BrowserAction.ItemClick ->
                if (selection.value.isNotEmpty()) toggle(action.item.path) else send(BrowserEvent.OpenItem(action.item))
            is BrowserAction.ItemLongClick -> toggle(action.item.path)
            is BrowserAction.ItemMore -> overlay.value = BrowserOverlay.Options(action.item, action.item.path in currentStars)
            BrowserAction.ClearSelection -> selection.value = emptySet()
            BrowserAction.ToggleSelectAll ->
                selection.value = if (selection.value.size == currentItems.size) emptySet() else currentItems.map { it.path }.toSet()
            BrowserAction.DismissOverlay -> overlay.value = null
            BrowserAction.OpenSortView -> overlay.value = BrowserOverlay.SortView
            is BrowserAction.SetSort -> viewModelScope.launch {
                val cur = prefsSnapshot.sort
                val next = if (cur.field == action.field) cur.copy(ascending = !cur.ascending) else SortOrder(action.field, true)
                if (directory != null) folderPrefs.set(directory, FolderPrefs(next, prefsSnapshot.view)) else userData.setDefaultSort(next)
            }
            is BrowserAction.SetViewMode -> viewModelScope.launch {
                if (directory != null) folderPrefs.set(directory, FolderPrefs(prefsSnapshot.sort, action.mode)) else userData.setViewMode(action.mode)
            }
            BrowserAction.ResetFolderPrefs -> viewModelScope.launch { directory?.let { folderPrefs.reset(it) } }
            BrowserAction.Reload -> reload.value++
            BrowserAction.ToggleFoldersFirst -> viewModelScope.launch { userData.setFoldersFirst(!prefsSnapshot.foldersFirst) }
            BrowserAction.ToggleHidden -> viewModelScope.launch { userData.setShowHidden(!prefsSnapshot.hidden) }
            BrowserAction.NewFolder -> overlay.value = BrowserOverlay.NewFolder()
            is BrowserAction.CheckName -> checkName(action.text)
            is BrowserAction.ConfirmNewFolder -> createFolder(action.name)
            is BrowserAction.RequestRename -> overlay.value = BrowserOverlay.Rename(action.item)
            is BrowserAction.ConfirmRename -> rename(action.name)
            is BrowserAction.RequestCompress -> overlay.value = BrowserOverlay.Compress(action.paths, defaultArchiveName(action.paths))
            is BrowserAction.ConfirmCompress -> compress(action)
            is BrowserAction.RequestDelete -> overlay.value = BrowserOverlay.Delete(action.paths, prefsSnapshot.retentionDays)
            is BrowserAction.ConfirmDelete -> delete(action.paths)
            is BrowserAction.ToggleStar -> viewModelScope.launch {
                starred.setStarred(action.item.path, action.item.path !in currentStars)
                overlay.value = null
            }
            is BrowserAction.Pick -> { overlay.value = null; selection.value = emptySet(); send(BrowserEvent.PickDestination(action.kind, action.paths)) }
            is BrowserAction.Share -> { overlay.value = null; send(BrowserEvent.Share(action.paths)) }
            is BrowserAction.OpenWith -> { overlay.value = null; send(BrowserEvent.OpenWith(action.item)) }
            is BrowserAction.ShowDetails -> showDetails(action.item)
            is BrowserAction.AddToSafe -> overlay.value = BrowserOverlay.ConfirmSafe(action.paths)
            is BrowserAction.ConfirmAddToSafe -> { overlay.value = null; selection.value = emptySet(); send(BrowserEvent.AddToSafe(action.paths)) }
            is BrowserAction.Clip -> { clipboard.set(action.kind, action.paths); selection.value = emptySet() }
            BrowserAction.ClearClip -> clipboard.clear()
            BrowserAction.Paste -> paste()
            is BrowserAction.SendNearby -> { overlay.value = null; selection.value = emptySet(); send(BrowserEvent.SendNearby(action.paths)) }
        }
    }

    private fun paste() {
        val clip = clipboard.clip.value ?: return
        val dest = directory ?: return
        if (!clip.canPasteInto(dest)) return
        val op = when (clip.kind) {
            com.cyberav3s.core.data.operation.ClipKind.Copy -> com.cyberav3s.core.model.FileOperation.Copy(clip.paths, dest)
            com.cyberav3s.core.data.operation.ClipKind.Move -> com.cyberav3s.core.model.FileOperation.Move(clip.paths, dest)
        }
        if (operations.start(op)) clipboard.clear() else send(BrowserEvent.Message(R.string.msg_busy))
    }

    private fun toggle(path: String) = selection.update { if (path in it) it - path else it + path }

    private fun send(event: BrowserEvent) { _events.trySend(event) }

    private fun checkName(text: String) {
        viewModelScope.launch {
            when (val ov = overlay.value) {
                is BrowserOverlay.Rename -> {
                    val parent = File(ov.item.path).parent ?: return@launch
                    val conflict = text.trim() != ov.item.name && fileOps.nameExists(parent, text)
                    overlay.update { if (it is BrowserOverlay.Rename) it.copy(conflict = conflict) else it }
                }
                is BrowserOverlay.NewFolder -> {
                    val conflict = directory != null && fileOps.nameExists(directory, text)
                    overlay.update { if (it is BrowserOverlay.NewFolder) it.copy(conflict = conflict) else it }
                }
                else -> Unit
            }
        }
    }

    private fun createFolder(name: String) {
        val parent = directory ?: return
        viewModelScope.launch {
            try {
                fileOps.createFolder(parent, name)
                overlay.value = null
                send(BrowserEvent.Message(R.string.msg_folder_created))
            } catch (_: FileOpException.NameConflict) {
                overlay.update { if (it is BrowserOverlay.NewFolder) it.copy(conflict = true) else it }
            } catch (_: Exception) {
                send(BrowserEvent.Message(R.string.msg_failed))
            }
        }
    }

    private fun rename(newName: String) {
        val ov = overlay.value as? BrowserOverlay.Rename ?: return
        viewModelScope.launch {
            try {
                fileOps.rename(ov.item.path, newName)
                overlay.value = null
                selection.value = emptySet()
                send(BrowserEvent.Message(R.string.msg_renamed))
            } catch (_: FileOpException.NameConflict) {
                overlay.update { if (it is BrowserOverlay.Rename) it.copy(conflict = true) else it }
            } catch (_: Exception) {
                send(BrowserEvent.Message(R.string.msg_failed))
            }
        }
    }

    private fun compress(a: BrowserAction.ConfirmCompress) {
        overlay.value = null
        selection.value = emptySet()
        val destination = directory ?: File(a.paths.first()).parent ?: return
        val op = FileOperation.Compress(a.paths, destination, a.name, a.format, a.level, a.password?.takeIf { it.isNotEmpty() }, a.splitMb, a.options)
        if (!operations.start(op)) send(BrowserEvent.Message(R.string.msg_busy))
    }

    fun undoTrash(ids: List<Long>) {
        viewModelScope.launch { if (trash.restore(ids) == 0) send(BrowserEvent.Message(R.string.msg_failed)) }
    }

    private fun delete(paths: List<String>) {
        if (paths.isEmpty()) { overlay.value = null; return }
        selection.value = emptySet()
        overlay.value = BrowserOverlay.Deleting(BrowserDeleteProgress(0, paths.size))
        viewModelScope.launch {
            try {
                val ids = trash.trashWithIds(paths) { done, total, name ->
                    overlay.value = BrowserOverlay.Deleting(BrowserDeleteProgress(done, total, name))
                }
                send(if (ids.isNotEmpty()) BrowserEvent.Trashed(ids) else BrowserEvent.Message(R.string.msg_failed))
            } finally {
                overlay.value = null
            }
        }
    }

    private fun showDetails(item: FileItem) {
        overlay.value = BrowserOverlay.Details(item, if (item.isDirectory) null else item.sizeBytes)
        if (item.isDirectory) viewModelScope.launch {
            val size = fileOps.treeSizeOf(item.path)
            overlay.update { if (it is BrowserOverlay.Details && it.item.path == item.path) it.copy(sizeBytes = size) else it }
        }
    }

    private fun defaultArchiveName(paths: List<String>): String =
        if (paths.size == 1) File(paths.first()).nameWithoutExtension.ifBlank { "Archive" } else "Archive"

    private fun buildCrumbs(path: String): List<Crumb> {
        val primary = Environment.getExternalStorageDirectory().absolutePath
        val root = when {
            path.startsWith(primary) -> primary
            path.startsWith("/storage/") -> "/storage/" + path.removePrefix("/storage/").substringBefore('/')
            else -> "/"
        }
        val out = ArrayList<Crumb>()
        out += Crumb(if (root == primary) null else File(root).name.ifEmpty { "/" }, root)
        var acc = root
        path.removePrefix(root).split('/').filter { it.isNotEmpty() }.forEach { seg ->
            acc = acc.trimEnd('/') + "/" + seg
            out += Crumb(seg, acc)
        }
        return out
    }

    private companion object { const val RECENTS_LIMIT = 100 }
}
