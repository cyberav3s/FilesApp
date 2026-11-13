package com.filesapp.feature.cloud.impl

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.StringRes
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.filesapp.core.cloud.CloudAccount
import com.filesapp.core.cloud.DriveException
import com.filesapp.core.cloud.DriveItem
import com.filesapp.core.cloud.DriveProgress
import com.filesapp.core.cloud.DriveQuota
import com.filesapp.core.cloud.DriveRepository
import com.filesapp.core.cloud.DriveRoots
import com.filesapp.core.cloud.DriveTransferResult
import com.filesapp.core.cloud.GoogleAuth
import com.filesapp.core.data.operation.ClipKind
import com.filesapp.core.data.operation.FileClip
import com.filesapp.core.data.operation.FileClipboard
import com.filesapp.core.model.FileItem
import com.filesapp.feature.cloud.api.DriveRoute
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

sealed interface DriveStatus {
    data object Loading : DriveStatus
    data object NeedsConnect : DriveStatus
    data object Offline : DriveStatus
    data class Error(val error: DriveException) : DriveStatus
    data object Content : DriveStatus
}

sealed interface DriveOverlay {
    data class Options(val item: DriveItem) : DriveOverlay
    data object Menu : DriveOverlay
    data object NewFolder : DriveOverlay
    data class Rename(val item: DriveItem) : DriveOverlay
    data class ConfirmDelete(val items: List<DriveItem>) : DriveOverlay
    data object ConfirmDisconnect : DriveOverlay
}

data class DriveJob(val kind: Kind, val progress: DriveProgress?) { enum class Kind { Opening, Downloading, Uploading } }

data class DriveUiState(
    val configured: Boolean = true,
    val account: CloudAccount? = null,
    val folderId: String? = null,
    val title: String? = null,
    val status: DriveStatus = DriveStatus.Loading,
    val items: List<DriveItem> = emptyList(),
    val quota: DriveQuota? = null,
    val selection: Set<String> = emptySet(),
    val overlay: DriveOverlay? = null,
    val job: DriveJob? = null,
    val clip: FileClip? = null,
    val connecting: Boolean = false,
) {
    val isAccountPage: Boolean get() = folderId == null
    val canWriteHere: Boolean get() = folderId != null && folderId != DriveRoots.SHARED_WITH_ME
    val selected: List<DriveItem> get() = items.filter { it.id in selection }
}

sealed interface DriveEvent {
    data class OpenFolder(val id: String, val title: String) : DriveEvent
    data class OpenFile(val item: FileItem) : DriveEvent
    data object PickUpload : DriveEvent
    data class Consent(val intent: PendingIntent) : DriveEvent
    data class Message(@StringRes val res: Int) : DriveEvent
    data class Downloaded(val result: DriveTransferResult, val folder: String) : DriveEvent
    data class Uploaded(val result: DriveTransferResult) : DriveEvent
    data class Failed(val error: DriveException) : DriveEvent
    data object Disconnected : DriveEvent
}

@HiltViewModel
class DriveViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val auth: GoogleAuth,
    private val drive: DriveRepository,
    private val clipboard: FileClipboard,
) : ViewModel(), DriveActions {
    private val route = savedStateHandle.toRoute<DriveRoute>()
    private val _state = MutableStateFlow(DriveUiState(configured = auth.isConfigured, folderId = route.folderId, title = route.title))
    val state: StateFlow<DriveUiState> = combine(_state, auth.account, clipboard.clip) { s, account, clip -> s.copy(account = account, clip = clip) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), _state.value)
    private val _events = Channel<DriveEvent>(Channel.BUFFERED)
    val events: Flow<DriveEvent> = _events.receiveAsFlow()
    private var job: Job? = null
    private var pendingAccount: CloudAccount? = null

    init { refresh() }

    override fun refresh() {
        if (auth.account.value == null) { _state.update { it.copy(status = DriveStatus.NeedsConnect) }; return }
        viewModelScope.launch {
            val s = _state.value
            if (s.items.isEmpty()) _state.update { it.copy(status = DriveStatus.Loading) }
            try {
                if (s.isAccountPage) {
                    val q = drive.quota()
                    _state.update { it.copy(status = DriveStatus.Content, quota = q) }
                } else {
                    val list = drive.list(s.folderId!!)
                    _state.update { it.copy(status = DriveStatus.Content, items = list, selection = it.selection.intersect(list.map { i -> i.id }.toSet())) }
                }
            } catch (e: DriveException) { handle(e, asScreen = true) }
        }
    }

    fun connect(activity: Activity) {
        if (_state.value.connecting) return
        if (!auth.isConfigured) { send(DriveEvent.Message(R.string.drive_not_configured)); return }
        _state.update { it.copy(connecting = true) }
        viewModelScope.launch {
            try {
                val account = auth.signIn(activity)
                pendingAccount = account
                auth.authorize(account.email)
                auth.save(account); pendingAccount = null
                refresh()
            } catch (e: DriveException.NeedsConsent) {
                send(DriveEvent.Consent(e.pendingIntent))
            } catch (e: GetCredentialCancellationException) {
            } catch (e: NoCredentialException) {
                send(DriveEvent.Message(R.string.drive_no_account))
            } catch (e: GetCredentialException) {
                send(DriveEvent.Message(R.string.drive_signin_failed))
            } catch (e: DriveException) {
                handle(e, asScreen = false)
            } finally {
                _state.update { it.copy(connecting = false) }
            }
        }
    }

    fun onConsentResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) { pendingAccount = null; send(DriveEvent.Message(R.string.drive_consent_declined)); return }
        try {
            pendingAccount?.let { auth.completeConsent(data, it) }
            pendingAccount = null
            refresh()
        } catch (e: Exception) {
            send(DriveEvent.Message(R.string.drive_signin_failed))
        }
    }

    override fun disconnect() {
        show(null)
        viewModelScope.launch {
            drive.disconnect()
            _state.update { it.copy(items = emptyList(), quota = null, status = DriveStatus.NeedsConnect) }
            send(DriveEvent.Disconnected)
        }
    }

    override fun openRoot(id: String, title: String) = send(DriveEvent.OpenFolder(id, title))

    override fun click(item: DriveItem) {
        if (_state.value.selection.isNotEmpty()) return toggle(item)
        when {
            item.isFolder -> send(DriveEvent.OpenFolder(item.id, item.name))
            item.isUnsupportedGoogleType -> send(DriveEvent.Message(R.string.drive_unsupported_google))
            else -> runJob(DriveJob.Kind.Opening) { progress ->
                val f = drive.openCopy(item, progress)
                send(DriveEvent.OpenFile(FileItem(f.absolutePath, item.localName, false, f.length(), item.modifiedMillis)))
            }
        }
    }

    override fun toggle(item: DriveItem) = _state.update { s -> s.copy(selection = if (item.id in s.selection) s.selection - item.id else s.selection + item.id) }
    override fun clearSelection() = _state.update { it.copy(selection = emptySet()) }
    override fun selectAll() = _state.update { s -> s.copy(selection = if (s.selection.size == s.items.size) emptySet() else s.items.map { it.id }.toSet()) }
    override fun show(overlay: DriveOverlay?) = _state.update { it.copy(overlay = overlay) }

    override fun download(items: List<DriveItem>) {
        clearSelection(); show(null)
        runJob(DriveJob.Kind.Downloading) { progress ->
            val (result, folder) = drive.download(items, progress)
            send(DriveEvent.Downloaded(result, folder.absolutePath))
        }
    }

    override fun requestUpload() { show(null); send(DriveEvent.PickUpload) }

    fun upload(uris: List<String>) {
        val parent = _state.value.folderId?.takeIf { _state.value.canWriteHere } ?: return
        if (uris.isEmpty()) return
        runJob(DriveJob.Kind.Uploading) { progress ->
            send(DriveEvent.Uploaded(drive.upload(parent, uris, progress)))
            refresh()
        }
    }

    override fun paste() {
        val clip = clipboard.clip.value ?: return
        val parent = _state.value.folderId?.takeIf { _state.value.canWriteHere } ?: return
        runJob(DriveJob.Kind.Uploading) { progress ->
            val uploaded = ArrayList<String>()
            val result = drive.upload(parent, clip.paths, progress) { uploaded += it }
            if (clip.kind == ClipKind.Move) withContext(Dispatchers.IO) {
                uploaded.forEach { File(it).delete() }
                clip.paths.map(::File).filter { it.isDirectory }.forEach { root ->
                    root.walkBottomUp().filter { it.isDirectory }.forEach { d -> if (d.list()?.isEmpty() == true) d.delete() }
                }
            }
            clipboard.clear()
            send(DriveEvent.Uploaded(result))
            refresh()
        }
    }

    override fun clearClip() = clipboard.clear()

    override fun newFolder(name: String) = mutate { drive.createFolder(_state.value.folderId!!, name) }
    override fun rename(item: DriveItem, name: String) = mutate { drive.rename(item.id, name) }
    override fun delete(items: List<DriveItem>) = mutate { drive.trash(items.map { it.id }) }

    override fun cancelJob() { job?.cancel() }

    private fun mutate(op: suspend () -> Unit) {
        show(null); clearSelection()
        viewModelScope.launch {
            try { op() } catch (e: DriveException) { handle(e, asScreen = false) }
            refresh()
        }
    }

    private fun runJob(kind: DriveJob.Kind, block: suspend (onProgress: (DriveProgress) -> Unit) -> Unit) {
        if (job?.isActive == true) return
        _state.update { it.copy(job = DriveJob(kind, null)) }
        job = viewModelScope.launch {
            try {
                block { p -> _state.update { it.copy(job = DriveJob(kind, p)) } }
            } catch (e: DriveException) {
                handle(e, asScreen = false)
            } catch (e: java.io.IOException) {
                handle(DriveException.Failed(e.message ?: "I/O error", e), asScreen = false)
            } finally {
                _state.update { it.copy(job = null) }
            }
        }
    }

    private fun handle(e: DriveException, asScreen: Boolean) {
        when {
            e is DriveException.NeedsConsent -> send(DriveEvent.Consent(e.pendingIntent))
            e is DriveException.NotConnected -> _state.update { it.copy(status = if (it.isAccountPage) DriveStatus.NeedsConnect else DriveStatus.Error(e)) }
            asScreen && _state.value.status != DriveStatus.Content ->
                _state.update { it.copy(status = if (e is DriveException.Offline) DriveStatus.Offline else DriveStatus.Error(e)) }
            else -> send(DriveEvent.Failed(e))
        }
    }

    private fun send(e: DriveEvent) { _events.trySend(e) }
}
