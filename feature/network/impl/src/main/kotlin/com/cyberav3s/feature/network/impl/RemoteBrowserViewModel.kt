package com.cyberav3s.feature.network.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.data.operation.ClipKind
import com.cyberav3s.core.data.operation.FileClip
import com.cyberav3s.core.data.operation.FileClipboard
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.network.NetworkMonitor
import com.cyberav3s.core.network.NetworkServer
import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.RemoteException
import com.cyberav3s.core.network.RemoteSessions
import com.cyberav3s.core.network.RemoteTransfers
import com.cyberav3s.core.network.ServerRepository
import com.cyberav3s.core.network.TransferProgress
import com.cyberav3s.core.network.TransferResult
import com.cyberav3s.core.network.childPath
import com.cyberav3s.core.network.nameOf
import com.cyberav3s.core.network.normalizePath
import com.cyberav3s.feature.network.api.RemoteBrowserRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface RemoteStatus {
    data object Loading : RemoteStatus
    data object Offline : RemoteStatus
    data class Error(val error: RemoteException) : RemoteStatus
    data object Content : RemoteStatus
}

sealed interface RemoteOverlay {
    data class Options(val entry: RemoteEntry) : RemoteOverlay
    data object Menu : RemoteOverlay
    data object NewFolder : RemoteOverlay
    data class Rename(val entry: RemoteEntry) : RemoteOverlay
    data class ConfirmDelete(val entries: List<RemoteEntry>) : RemoteOverlay
    data class HostKey(val fingerprint: String, val previous: String?) : RemoteOverlay
}

data class RemoteJob(val kind: Kind, val progress: TransferProgress?) {
    enum class Kind { Opening, Downloading, Uploading }
}

data class RemoteUiState(
    val server: NetworkServer? = null,
    val path: String = "/",
    val status: RemoteStatus = RemoteStatus.Loading,
    val entries: List<RemoteEntry> = emptyList(),
    val selection: Set<String> = emptySet(),
    val overlay: RemoteOverlay? = null,
    val job: RemoteJob? = null,
    val clip: FileClip? = null,
) {
    val title: String get() = if (server == null) "" else if (normalizePath(path) == server.rootPath) server.displayName else nameOf(path)
    val selected: List<RemoteEntry> get() = entries.filter { it.path in selection }
}

sealed interface RemoteEvent {
    data class OpenFolder(val path: String) : RemoteEvent
    data class OpenFile(val item: FileItem) : RemoteEvent
    data object PickUpload : RemoteEvent
    data class EditServer(val serverId: Long) : RemoteEvent
    data object Close : RemoteEvent
    data class Downloaded(val result: TransferResult, val folder: String) : RemoteEvent
    data class Uploaded(val result: TransferResult) : RemoteEvent
    data class Failed(val error: RemoteException) : RemoteEvent
}

@HiltViewModel
class RemoteBrowserViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val servers: ServerRepository,
    private val sessions: RemoteSessions,
    private val transfers: RemoteTransfers,
    private val clipboard: FileClipboard,
    monitor: NetworkMonitor,
) : ViewModel(), RemoteActions {
    private val route = savedStateHandle.toRoute<RemoteBrowserRoute>()
    private val serverId = route.serverId

    private val _state = MutableStateFlow(RemoteUiState())
    val state: StateFlow<RemoteUiState> = combine(_state, clipboard.clip) { s, clip -> s.copy(clip = clip) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemoteUiState())
    private val _events = Channel<RemoteEvent>(Channel.BUFFERED)
    val events: Flow<RemoteEvent> = _events.receiveAsFlow()
    private var job: Job? = null
    private var online = true

    init {
        viewModelScope.launch {
            val s = servers.get(serverId) ?: run { send(RemoteEvent.Close); return@launch }
            _state.update { it.copy(server = s, path = normalizePath(route.path ?: s.rootPath)) }
            refresh()
        }
        viewModelScope.launch {
            monitor.isOnline.collect { on ->
                val wasOffline = !online; online = on
                if (!on && _state.value.status != RemoteStatus.Content) _state.update { it.copy(status = RemoteStatus.Offline) }
                if (on && wasOffline && _state.value.server != null) refresh()
            }
        }
    }

    override fun refresh() {
        if (!online) { _state.update { it.copy(status = RemoteStatus.Offline) }; return }
        viewModelScope.launch {
            if (_state.value.entries.isEmpty()) _state.update { it.copy(status = RemoteStatus.Loading) }
            try {
                val path = _state.value.path
                val list = sessions.use(serverId) { fs, _ -> fs.list(path) }
                    .sortedWith(compareByDescending<RemoteEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
                _state.update { it.copy(status = RemoteStatus.Content, entries = list, selection = it.selection.intersect(list.map { e -> e.path }.toSet())) }
            } catch (e: RemoteException) {
                handle(e, showAsScreen = true)
            }
        }
    }

    private fun handle(e: RemoteException, showAsScreen: Boolean) {
        when (e) {
            is RemoteException.UnknownHostKey -> _state.update { it.copy(overlay = RemoteOverlay.HostKey(e.fingerprint, null), status = RemoteStatus.Error(e)) }
            is RemoteException.HostKeyChanged -> _state.update { it.copy(overlay = RemoteOverlay.HostKey(e.actual, e.expected), status = RemoteStatus.Error(e)) }
            else -> if (showAsScreen && _state.value.status != RemoteStatus.Content) _state.update { it.copy(status = RemoteStatus.Error(e)) }
            else send(RemoteEvent.Failed(e))
        }
    }

    override fun trustHostKey() {
        val ov = _state.value.overlay as? RemoteOverlay.HostKey ?: return
        _state.update { it.copy(overlay = null) }
        viewModelScope.launch {
            servers.trustHostKey(serverId, ov.fingerprint)
            sessions.invalidate(serverId)
            _state.update { it.copy(server = servers.get(serverId)) }
            refresh()
        }
    }

    override fun click(entry: RemoteEntry) {
        if (_state.value.selection.isNotEmpty()) return toggle(entry)
        if (entry.isDirectory) send(RemoteEvent.OpenFolder(entry.path)) else open(entry)
    }

    override fun toggle(entry: RemoteEntry) = _state.update { s -> s.copy(selection = if (entry.path in s.selection) s.selection - entry.path else s.selection + entry.path) }
    override fun clearSelection() = _state.update { it.copy(selection = emptySet()) }
    override fun selectAll() = _state.update { s -> s.copy(selection = if (s.selection.size == s.entries.size) emptySet() else s.entries.map { it.path }.toSet()) }
    override fun show(overlay: RemoteOverlay?) = _state.update { it.copy(overlay = overlay) }

    private fun open(entry: RemoteEntry) = runJob(RemoteJob.Kind.Opening) { progress ->
        val local = transfers.openCopy(serverId, entry, progress)
        send(RemoteEvent.OpenFile(FileItem(local.absolutePath, entry.name, false, entry.sizeBytes, entry.modifiedMillis)))
    }

    override fun download(entries: List<RemoteEntry>) {
        val server = _state.value.server ?: return
        clearSelection(); show(null)
        runJob(RemoteJob.Kind.Downloading) { progress ->
            val (result, folder) = transfers.download(serverId, server.displayName, entries, progress)
            send(RemoteEvent.Downloaded(result, folder.absolutePath))
        }
    }

    override fun requestUpload() = send(RemoteEvent.PickUpload)

    fun upload(uris: List<String>) {
        if (uris.isEmpty()) return
        val dir = _state.value.path
        runJob(RemoteJob.Kind.Uploading) { progress ->
            send(RemoteEvent.Uploaded(transfers.upload(serverId, uris, dir, progress)))
            refresh()
        }
    }

    override fun paste() {
        val clip = clipboard.clip.value ?: return
        val dir = _state.value.path
        runJob(RemoteJob.Kind.Uploading) { progress ->
            val uploaded = ArrayList<String>()
            val result = transfers.upload(serverId, clip.paths, dir, progress) { uploaded += it }
            if (clip.kind == ClipKind.Move) withContext(Dispatchers.IO) {
                uploaded.forEach { File(it).delete() }
                clip.paths.map(::File).filter { it.isDirectory }.forEach { root ->
                    root.walkBottomUp().filter { it.isDirectory }.forEach { d -> if (d.list()?.isEmpty() == true) d.delete() }
                }
            }
            clipboard.clear()
            send(RemoteEvent.Uploaded(result))
            refresh()
        }
    }

    override fun clearClip() = clipboard.clear()

    override fun newFolder(name: String) = mutate { fs -> fs.mkdir(childPath(_state.value.path, name)) }

    override fun rename(entry: RemoteEntry, name: String) = mutate { fs -> fs.rename(entry.path, childPath(_state.value.path, name)) }

    override fun delete(entries: List<RemoteEntry>) = mutate { fs -> entries.forEach { fs.delete(it.path, it.isDirectory) } }

    override fun editServer() { show(null); send(RemoteEvent.EditServer(serverId)) }

    override fun disconnect() {
        show(null)
        sessions.invalidate(serverId)
        transfers.clearCache(serverId)
        send(RemoteEvent.Close)
    }

    override fun cancelJob() { job?.cancel() }

    private fun mutate(op: (com.cyberav3s.core.network.RemoteFileSystem) -> Unit) {
        show(null); clearSelection()
        viewModelScope.launch {
            try { sessions.use(serverId) { fs, _ -> op(fs) } } catch (e: RemoteException) { handle(e, showAsScreen = false) }
            refresh()
        }
    }

    private fun runJob(kind: RemoteJob.Kind, block: suspend (onProgress: (TransferProgress) -> Unit) -> Unit) {
        if (job?.isActive == true) return
        _state.update { it.copy(job = RemoteJob(kind, null)) }
        job = viewModelScope.launch {
            try {
                block { p -> _state.update { it.copy(job = RemoteJob(kind, p)) } }
            } catch (e: RemoteException) {
                handle(e, showAsScreen = false)
            } catch (e: java.io.IOException) {
                handle(RemoteException.Failed(e.message ?: "I/O error", e), showAsScreen = false)
            } finally {
                _state.update { it.copy(job = null) }
            }
        }
    }

    private fun send(e: RemoteEvent) { _events.trySend(e) }
}
