package com.cyberav3s.feature.browser.impl

import android.os.Environment
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.data.operation.ClipKind
import com.cyberav3s.core.data.operation.FileClipboard
import com.cyberav3s.core.data.operation.FileOperationManager
import com.cyberav3s.core.data.repository.StorageRepository
import com.cyberav3s.core.cloud.GoogleAuth
import com.cyberav3s.core.network.ServerRepository
import com.cyberav3s.core.data.repository.FileOpException
import com.cyberav3s.core.data.repository.FileOperationsRepository
import com.cyberav3s.core.data.repository.FileRepository
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileOperation
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.feature.browser.api.PickerKind
import com.cyberav3s.feature.browser.api.PickerRoute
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PickLocation {
    val label: String
    data class Local(override val label: String, val path: String, val isPrimary: Boolean, val freeBytes: Long) : PickLocation
    data class Drive(override val label: String) : PickLocation
    data class Server(override val label: String, val id: Long, val host: String) : PickLocation
}

data class PickerUiState(
    val kind: PickerKind,
    val sourceCount: Int,
    val crumbs: List<Crumb>,
    val folders: List<FileItem>,
    val canConfirm: Boolean,
    val newFolderDialog: Boolean,
    val newFolderConflict: Boolean,
    val loading: Boolean,
    val locations: List<PickLocation>? = null,
)

sealed interface PickerEvent {
    data object Finished : PickerEvent
    data object Busy : PickerEvent
    data class Chosen(val path: String) : PickerEvent
    data object OpenDrive : PickerEvent
    data class OpenServer(val id: Long) : PickerEvent
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@HiltViewModel
class PickerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val files: FileRepository,
    private val fileOps: FileOperationsRepository,
    private val operations: FileOperationManager,
    private val storage: StorageRepository,
    private val clipboard: FileClipboard,
    googleAuth: GoogleAuth,
    servers: ServerRepository,
) : ViewModel() {

    private val route: PickerRoute = savedStateHandle.toRoute()
    private val primary = Environment.getExternalStorageDirectory().absolutePath
    private val currentDir = MutableStateFlow(primary)
    private val volumes = MutableStateFlow<List<PickLocation.Local>?>(null)
    @Volatile private var locationCount = 0
    private val dialog = MutableStateFlow<Boolean?>(null)
    private val _events = Channel<PickerEvent>(Channel.BUFFERED)
    val events: Flow<PickerEvent> = _events.receiveAsFlow()
    private val remoteAllowed = route.kind != PickerKind.ChooseFolder

    private val locations: Flow<List<PickLocation>> = combine(
        volumes.filterNotNull(),
        if (remoteAllowed) googleAuth.account else kotlinx.coroutines.flow.flowOf(null),
        if (remoteAllowed) servers.servers.catch { emit(emptyList()) } else kotlinx.coroutines.flow.flowOf(emptyList()),
    ) { vols, account, srv ->
        vols + listOfNotNull(account?.let { PickLocation.Drive(it.email) }) + srv.map { PickLocation.Server(it.displayName, it.id, it.host) }
    }

    init {
        viewModelScope.launch {
            val vols = runCatching { storage.volumes() }.getOrDefault(emptyList())
                .map { PickLocation.Local(it.label, it.path, it.isPrimary, it.freeBytes) }
            volumes.value = vols.ifEmpty { listOf(PickLocation.Local("", primary, true, 0)) }
            val locs = locations.first()
            if (remoteAllowed && locs.size > 1 && currentDir.value == primary) currentDir.value = LOCATIONS
        }
    }

    val uiState: StateFlow<PickerUiState> = combine(
        currentDir,
        currentDir.flatMapLatest { dir ->
            if (dir == LOCATIONS) kotlinx.coroutines.flow.flowOf(emptyList())
            else files.observeChanges(dir).debounce(300).onStart { emit(Unit) }.map {
                runCatching { files.listDirectory(dir, SortOrder(), showHidden = false) }.getOrDefault(emptyList())
                    .filter { it.isDirectory && it.path !in route.sources }
            }
        },
        dialog,
        locations,
    ) { dir, folders, dlg, locs ->
        locationCount = locs.size
        val atLocations = dir == LOCATIONS
        PickerUiState(
            kind = route.kind, sourceCount = route.sources.size, crumbs = crumbs(dir, locs.size > 1), folders = folders,
            canConfirm = !atLocations && route.sources.none { dir == it || dir.startsWith("$it/") },
            newFolderDialog = dlg != null, newFolderConflict = dlg == true, loading = false,
            locations = if (atLocations) locs else null,
        )
    }
        .catch { currentDir.value = primary }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PickerUiState(route.kind, route.sources.size, crumbs(primary, false), emptyList(), false, false, false, true))

    fun open(path: String) { currentDir.value = path }

    fun openLocation(location: PickLocation) {
        when (location) {
            is PickLocation.Local -> currentDir.value = location.path
            is PickLocation.Drive -> handOff(PickerEvent.OpenDrive)
            is PickLocation.Server -> handOff(PickerEvent.OpenServer(location.id))
        }
    }

    private fun handOff(event: PickerEvent) {
        clipboard.set(if (route.kind == PickerKind.Move) ClipKind.Move else ClipKind.Copy, route.sources)
        _events.trySend(event)
    }

    fun navigateUp(): Boolean {
        val dir = currentDir.value
        if (dir == LOCATIONS) return false
        val root = rootOf(dir)
        if (dir == root) {
            if (hasOtherLocations()) { currentDir.value = LOCATIONS; return true }
            return false
        }
        currentDir.value = File(dir).parent?.takeIf { it.startsWith(root) } ?: root
        return true
    }

    private fun hasOtherLocations(): Boolean = locationCount > 1

    fun confirm() {
        val dest = currentDir.value
        if (dest == LOCATIONS) return
        val op = when (route.kind) {
            PickerKind.Copy -> FileOperation.Copy(route.sources, dest)
            PickerKind.Move -> FileOperation.Move(route.sources, dest)
            PickerKind.ChooseFolder -> { _events.trySend(PickerEvent.Chosen(dest)); return }
        }
        _events.trySend(if (operations.start(op)) PickerEvent.Finished else PickerEvent.Busy)
    }

    fun openNewFolder() { if (currentDir.value != LOCATIONS) dialog.value = false }
    fun dismissNewFolder() { dialog.value = null }

    fun checkName(text: String) {
        viewModelScope.launch { if (dialog.value != null) dialog.value = fileOps.nameExists(currentDir.value, text) }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            try {
                val created = fileOps.createFolder(currentDir.value, name)
                dialog.value = null
                currentDir.value = created
            } catch (_: FileOpException.NameConflict) {
                dialog.value = true
            }
        }
    }

    private fun rootOf(dir: String): String =
        volumes.value.orEmpty().map { it.path }.filter { dir == it || dir.startsWith("$it/") }.maxByOrNull { it.length } ?: primary

    private fun crumbs(path: String, withLocations: Boolean): List<Crumb> {
        val out = arrayListOf<Crumb>()
        if (withLocations) out += Crumb(LOCATIONS_LABEL, LOCATIONS)
        if (path == LOCATIONS) return out.ifEmpty { arrayListOf(Crumb(null, primary)) }
        val root = rootOf(path)
        val rootLabel = volumes.value.orEmpty().firstOrNull { it.path == root }?.takeIf { !it.isPrimary }?.label
        out += Crumb(rootLabel, root)
        var acc = root
        path.removePrefix(root).split('/').filter { it.isNotEmpty() }.forEach { seg -> acc = "$acc/$seg"; out += Crumb(seg, acc) }
        return out
    }

    companion object {
        const val LOCATIONS = "::locations"
        const val LOCATIONS_LABEL = "::locations-label"
    }
}
