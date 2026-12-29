package com.cyberav3s.feature.clean.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.data.repository.FileOperationsRepository
import com.cyberav3s.core.data.repository.StorageAnalysisRepository
import com.cyberav3s.core.model.CleanKind
import com.cyberav3s.core.model.JunkGroup
import com.cyberav3s.core.model.ScanProgress
import com.cyberav3s.core.model.CleanScan
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.feature.clean.api.CleanReviewRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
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

@HiltViewModel
class CleanViewModel @Inject constructor(private val analysis: StorageAnalysisRepository) : ViewModel() {
    private val scanning = MutableStateFlow(true)

    val uiState: StateFlow<CleanUiState> = combine(analysis.lastScan, scanning, analysis.scanProgress) { scan, busy, progress ->
        if (scan == null || busy) CleanUiState.Scanning(progress) else CleanUiState.Result(scan, rescanning = false)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CleanUiState.Scanning(null))

    init { rescan() }

    fun rescan() {
        viewModelScope.launch {
            scanning.value = true
            try { analysis.scan() } catch (_: Exception) { } finally { scanning.value = false }
        }
    }
}

sealed interface CleanUiState {
    data class Scanning(val progress: ScanProgress?) : CleanUiState
    data class Result(val scan: CleanScan, val rescanning: Boolean) : CleanUiState
}

data class CleanDeleteProgress(val done: Int, val total: Int, val name: String = "")

data class ReviewUiState(
    val kind: CleanKind,
    val items: List<FileItem> = emptyList(),
    val selection: Set<String> = emptySet(),
    val confirm: Boolean = false,
    val loading: Boolean = true,
    val freed: Freed? = null,
    val duplicatesLeft: Int = 0,
    val allClean: Boolean = false,
    val deleteProgress: CleanDeleteProgress? = null,
) {
    val selectedBytes: Long get() = items.filter { it.path in selection }.sumOf { it.sizeBytes }

    val junkGroups: List<Pair<JunkGroup, List<FileItem>>> get() =
        JunkGroup.entries.map { g -> g to items.filter { JunkGroup.of(it) == g } }
}

data class Freed(val bytes: Long, val freeNow: Long)

@HiltViewModel
class CleanReviewViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val analysis: StorageAnalysisRepository,
    private val fileOps: FileOperationsRepository,
) : ViewModel() {

    private val kind = savedStateHandle.toRoute<CleanReviewRoute>().kind
    private val selection = MutableStateFlow<Set<String>?>(null)
    private val confirm = MutableStateFlow(false)
    private val freed = MutableStateFlow<Freed?>(null)
    private val deleteProgress = MutableStateFlow<CleanDeleteProgress?>(null)

    val uiState: StateFlow<ReviewUiState> = combine(analysis.lastScan, selection, confirm, freed, deleteProgress) { scan, sel, conf, fr, progress ->
        val items = scan?.of(kind)?.items.orEmpty()
        val defaults = items.filter { kind != CleanKind.Junk || JunkGroup.of(it) == JunkGroup.Thumbnails || JunkGroup.of(it) == JunkGroup.Temporary }.map { it.path }.toSet()
        ReviewUiState(
            kind, items, sel?.intersect(items.map { it.path }.toSet()) ?: defaults, conf, loading = scan == null, freed = fr,
            duplicatesLeft = scan?.of(CleanKind.Duplicates)?.items?.size ?: 0,
            allClean = scan != null && scan.categories.all { it.items.isEmpty() },
            deleteProgress = progress,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState(kind))

    init { if (analysis.lastScan.value == null) viewModelScope.launch { runCatching { analysis.scan() } } }

    fun toggle(path: String) = selection.update { (it ?: uiState.value.selection).let { s -> if (path in s) s - path else s + path } }

    fun toggleGroup(group: JunkGroup) {
        val s = uiState.value
        val paths = s.items.filter { JunkGroup.of(it) == group }.map { it.path }.toSet()
        if (paths.isEmpty()) return
        selection.value = if (s.selection.containsAll(paths)) s.selection - paths else s.selection + paths
    }

    fun toggleAll() {
        val s = uiState.value
        selection.value = if (s.selection.size == s.items.size) emptySet() else s.items.map { it.path }.toSet()
    }

    fun requestDelete() { if (uiState.value.selection.isNotEmpty()) confirm.value = true }
    fun dismiss() { confirm.value = false }

    fun confirmDelete() {
        val paths = uiState.value.selection.toList()
        confirm.value = false
        if (paths.isEmpty()) return
        deleteProgress.value = CleanDeleteProgress(0, paths.size)
        viewModelScope.launch {
            try {
                val bytes = fileOps.deletePermanently(paths) { done, total, name ->
                    deleteProgress.value = CleanDeleteProgress(done, total, name)
                }
                analysis.forget(paths)
                selection.value = null
                freed.value = Freed(bytes, analysis.freeBytes())
            } finally {
                deleteProgress.value = null
            }
        }
    }
}
