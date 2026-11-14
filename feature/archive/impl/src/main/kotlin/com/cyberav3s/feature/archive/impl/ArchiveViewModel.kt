package com.cyberav3s.feature.archive.impl

import com.cyberav3s.core.archive.MissingPartsException
import com.cyberav3s.core.archive.ArchivePart
import android.content.Context
import android.os.Environment
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.archive.ArchiveEngine
import com.cyberav3s.core.archive.ArchiveEntry
import com.cyberav3s.core.archive.ArchiveListing
import com.cyberav3s.core.archive.CorruptArchiveException
import com.cyberav3s.core.archive.PasswordRequiredException
import com.cyberav3s.core.archive.WrongPasswordException
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.operation.FileOperationManager
import com.cyberav3s.core.model.ConflictDecision
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileOperation
import com.cyberav3s.feature.archive.api.ArchiveRoute
import com.cyberav3s.feature.archive.api.PICKED_FOLDER_KEY
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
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

sealed interface ArchiveStatus {
    data object Loading : ArchiveStatus
    data class NeedsPassword(val wrong: Boolean) : ArchiveStatus
    data object Corrupt : ArchiveStatus
    data class MissingParts(val parts: List<ArchivePart>, val listing: ArchiveListing?) : ArchiveStatus
    data class Ready(val listing: ArchiveListing) : ArchiveStatus
}

data class ArchiveUiState(
    val name: String = "",
    val status: ArchiveStatus = ArchiveStatus.Loading,
    val dir: String = "",
    val selection: Set<String> = emptySet(),
    val extractOpen: Boolean = false,
    val destination: String = "",
    val lowSpace: Pair<Long, Long>? = null,
    val info: ArchiveEntry? = null,
    val opening: Boolean = false,
    val imageDetails: Boolean = false,
    val verifying: Boolean = false,
    val archiveSize: Long = 0,
    val preview: List<String>? = null,
    val previewLoading: Boolean = false,
    val previewFailed: Boolean = false,
) {
    val listing: ArchiveListing? get() = (status as? ArchiveStatus.Ready)?.listing ?: (status as? ArchiveStatus.MissingParts)?.listing

    val savedPercent: Int? get() = listing?.totalBytes?.takeIf { it > 0 && archiveSize in 1 until it }?.let { ((1 - archiveSize.toDouble() / it) * 100).toInt() }
    val children: List<ArchiveEntry> get() = listing?.children(dir).orEmpty()
}

sealed interface ArchiveEvent {
    data class OpenFile(val item: FileItem) : ArchiveEvent
    data class Share(val paths: List<String>) : ArchiveEvent
    data object PickFolder : ArchiveEvent
    data object Busy : ArchiveEvent
    data object OpenFailed : ArchiveEvent
    data object FreeUpSpace : ArchiveEvent
    data object Extracted : ArchiveEvent
}

@HiltViewModel
class ArchiveViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val engine: ArchiveEngine,
    private val operations: FileOperationManager,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : ViewModel() {

    val path: String = handle.toRoute<ArchiveRoute>().path
    private val file = File(path)
    private var password: String? = null
    private val ui = MutableStateFlow(ArchiveUiState(name = file.name, destination = defaultDestination(), archiveSize = file.length()))
    private val _events = Channel<ArchiveEvent>(Channel.BUFFERED)
    val events: Flow<ArchiveEvent> = _events.receiveAsFlow()

    val state: StateFlow<ArchiveUiState> = combine(ui, handle.getStateFlow<String?>(PICKED_FOLDER_KEY, null)) { u, picked ->
        if (picked != null) { handle[PICKED_FOLDER_KEY] = null; ui.update { it.copy(destination = picked, extractOpen = true, lowSpace = null) } }
        u
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArchiveUiState(name = file.name))

    @Volatile private var awaitingExtract = false

    init {
        open(null)
        viewModelScope.launch {
            operations.state.collect { st ->
                if (!awaitingExtract || st == null || st.kind != com.cyberav3s.core.model.OperationKind.Extract) return@collect
                when (st.phase) {
                    com.cyberav3s.core.model.OperationPhase.Done -> { awaitingExtract = false; _events.send(ArchiveEvent.Extracted) }
                    com.cyberav3s.core.model.OperationPhase.Cancelled, com.cyberav3s.core.model.OperationPhase.Failed -> awaitingExtract = false
                    else -> Unit
                }
            }
        }
    }

    private fun defaultDestination() =
        if (com.cyberav3s.core.model.ArchiveFormat.forName(file.name)?.singleFile == true) (file.parentFile ?: File("/")).path
        else File(file.parentFile, file.name.substringBefore('.').ifEmpty { "extracted" }).path

    fun open(pw: String?) {
        password = pw
        ui.update { it.copy(status = ArchiveStatus.Loading) }
        viewModelScope.launch {
            val r = withContext(io) { runCatching { engine.list(file, pw) } }
            val status = r.fold(
                onSuccess = { if (it.missingParts.isNotEmpty()) ArchiveStatus.MissingParts(it.details.parts, it) else ArchiveStatus.Ready(it) },
                onFailure = {
                    when (it) {
                        is PasswordRequiredException -> ArchiveStatus.NeedsPassword(false)
                        is WrongPasswordException -> ArchiveStatus.NeedsPassword(true)
                        is MissingPartsException -> ArchiveStatus.MissingParts(it.parts, null)
                        else -> ArchiveStatus.Corrupt
                    }
                },
            )
            ui.update { it.copy(status = status) }
        }
    }

    fun openDir(p: String) = ui.update { it.copy(dir = p, selection = emptySet()) }
    fun up(): Boolean { val d = ui.value.dir; if (d.isEmpty()) return false; openDir(d.substringBeforeLast('/', "")); return true }
    fun toggle(p: String) = ui.update { it.copy(selection = if (p in it.selection) it.selection - p else it.selection + p) }
    fun clearSelection() = ui.update { it.copy(selection = emptySet()) }

    fun openEntry(e: ArchiveEntry) {
        ui.update { it.copy(opening = true) }
        viewModelScope.launch {
            val out = withContext(io) {
                runCatching {
                    val dir = File(context.cacheDir, "archive_open/${file.name.hashCode()}").apply { mkdirs() }
                    engine.extract(file, password, setOf(e.path), dir, { ConflictDecision.Replace }, {}, {})
                    File(dir, e.path)
                }.getOrNull()
            }
            ui.update { it.copy(opening = false) }
            if (out != null && out.exists()) _events.trySend(ArchiveEvent.OpenFile(FileItem(out.path, e.name, false, e.size, e.modifiedMillis))) else _events.trySend(ArchiveEvent.OpenFailed)
        }
    }

    fun shareSelected() {
        val s = ui.value; val listing = s.listing ?: return
        viewModelScope.launch {
            val paths = withContext(io) {
                runCatching {
                    val dir = File(context.cacheDir, "archive_share").apply { deleteRecursively(); mkdirs() }
                    engine.extract(file, password, s.selection, dir, { ConflictDecision.Replace }, {}, {})
                    s.selection.flatMap { sel -> listing.entriesUnder(sel).map { File(dir, it.path).path } }
                }.getOrDefault(emptyList())
            }
            if (paths.isEmpty()) _events.trySend(ArchiveEvent.OpenFailed) else _events.trySend(ArchiveEvent.Share(paths))
        }
    }

    fun showInfo(e: ArchiveEntry?) = ui.update { it.copy(info = e) }
    fun showImageDetails(show: Boolean) = ui.update { it.copy(imageDetails = show) }

    fun supplyPart(uri: android.net.Uri) {
        val missing = (ui.value.status as? ArchiveStatus.MissingParts)?.parts?.firstOrNull { !it.present } ?: return
        viewModelScope.launch {
            val ok = withContext(io) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input -> File(file.parentFile, missing.name).outputStream().use { input.copyTo(it) } } != null
                }.getOrDefault(false)
            }
            if (ok) open(password) else _events.trySend(ArchiveEvent.OpenFailed)
        }
    }

    fun extractAvailable() {
        val op = FileOperation.Extract(path, null, ui.value.destination, password, tolerant = true)
        if (operations.start(op)) awaitingExtract = true else _events.trySend(ArchiveEvent.Busy)
    }

    fun verifySingle() {
        val listing = ui.value.listing ?: return
        val single = listing.details.single ?: return
        ui.update { it.copy(verifying = true) }
        viewModelScope.launch {
            val size = withContext(io) { runCatching { engine.verifySingle(file) }.getOrNull() }
            val updated = single.copy(checksumOk = size != null, uncompressedBytes = size ?: single.uncompressedBytes)
            val newListing = listing.copy(
                entries = listing.entries.map { e -> if (size != null) e.copy(size = size) else e },
                details = listing.details.copy(single = updated),
            )
            ui.update { it.copy(verifying = false, status = ArchiveStatus.Ready(newListing)) }
        }
    }

    fun previewSingle() {
        if (ui.value.listing?.details?.single == null || ui.value.previewLoading || ui.value.preview != null) return
        ui.update { it.copy(previewLoading = true) }
        viewModelScope.launch {
            val lines = withContext(io) { runCatching { engine.previewSingle(file) }.getOrNull() }
            ui.update { it.copy(previewLoading = false, preview = lines, previewFailed = lines == null) }
        }
    }

    fun closePreview() = ui.update { it.copy(preview = null) }

    fun freeAtDestination(): Long {
        var probe: File? = File(ui.value.destination); while (probe != null && !probe.exists()) probe = probe.parentFile
        return (probe ?: Environment.getExternalStorageDirectory()).usableSpace
    }

    fun openExtract() = ui.update { it.copy(extractOpen = true, lowSpace = null) }
    fun closeExtract() = ui.update { it.copy(extractOpen = false, lowSpace = null) }
    fun pickFolder() { _events.trySend(ArchiveEvent.PickFolder) }
    fun freeUpSpace() { closeExtract(); _events.trySend(ArchiveEvent.FreeUpSpace) }

    fun requiredBytes(): Long {
        val s = ui.value; val listing = s.listing ?: return 0
        return if (s.selection.isEmpty()) listing.totalBytes else s.selection.sumOf { sel -> listing.entriesUnder(sel).sumOf { it.size } }
    }

    fun confirmExtract() {
        val s = ui.value
        val need = requiredBytes()
        var probe: File? = File(s.destination); while (probe != null && !probe.exists()) probe = probe.parentFile
        val free = (probe ?: Environment.getExternalStorageDirectory()).usableSpace
        if (need > free) { ui.update { it.copy(lowSpace = need to free) }; return }
        val op = FileOperation.Extract(path, s.selection.takeIf { it.isNotEmpty() }, s.destination, password)
        if (operations.start(op)) { awaitingExtract = true; ui.update { it.copy(extractOpen = false, selection = emptySet()) } } else _events.trySend(ArchiveEvent.Busy)
    }
}
