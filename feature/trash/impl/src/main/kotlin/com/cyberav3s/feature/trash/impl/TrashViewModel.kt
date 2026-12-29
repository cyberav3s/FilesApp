package com.cyberav3s.feature.trash.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.data.repository.TrashRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.model.TrashEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrashDeleteProgress(val done: Int, val total: Int, val name: String = "")

data class TrashUiState(
    val loading: Boolean = true,
    val entries: List<TrashEntry> = emptyList(),
    val selection: Set<Long> = emptySet(),
    val retentionDays: Int = 30,
    val confirmDelete: Boolean = false,
    val deleteProgress: TrashDeleteProgress? = null,
) {
    val targets: List<Long> get() = if (selection.isEmpty()) entries.map { it.id } else selection.toList()
}

sealed interface TrashAction {
    data class Toggle(val id: Long) : TrashAction
    data object ClearSelection : TrashAction
    data object ToggleSelectAll : TrashAction
    data object Restore : TrashAction
    data object RequestDelete : TrashAction
    data object ConfirmDelete : TrashAction
    data object Dismiss : TrashAction
}

sealed interface TrashEvent { data class Restored(val count: Int) : TrashEvent }

@HiltViewModel
class TrashViewModel @Inject constructor(
    private val trash: TrashRepository,
    userData: UserDataRepository,
) : ViewModel() {

    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val confirm = MutableStateFlow(false)
    private val deleteProgress = MutableStateFlow<TrashDeleteProgress?>(null)
    private val _events = Channel<TrashEvent>(Channel.BUFFERED)
    val events: Flow<TrashEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<TrashUiState> = combine(
        trash.observe(), selection, userData.userData.map { it.trashRetentionDays }, confirm, deleteProgress,
    ) { entries, sel, days, conf, progress ->
        TrashUiState(false, entries, sel.intersect(entries.map { it.id }.toSet()), days, conf, progress)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrashUiState())

    init {
        viewModelScope.launch { trash.purgeExpired(userData.userData.first().trashRetentionDays) }
    }

    fun onAction(a: TrashAction) {
        when (a) {
            is TrashAction.Toggle -> selection.update { if (a.id in it) it - a.id else it + a.id }
            TrashAction.ClearSelection -> selection.value = emptySet()
            TrashAction.ToggleSelectAll -> {
                val all = uiState.value.entries.map { it.id }.toSet()
                selection.value = if (selection.value.size == all.size) emptySet() else all
            }
            TrashAction.Restore -> viewModelScope.launch {
                val n = trash.restore(uiState.value.targets)
                selection.value = emptySet()
                _events.trySend(TrashEvent.Restored(n))
            }
            TrashAction.RequestDelete -> confirm.value = true
            TrashAction.Dismiss -> confirm.value = false
            TrashAction.ConfirmDelete -> {
                val targets = uiState.value.targets
                confirm.value = false
                if (targets.isEmpty()) return
                deleteProgress.value = TrashDeleteProgress(0, targets.size)
                viewModelScope.launch {
                    try {
                        trash.deleteForever(targets) { done, total, name ->
                            deleteProgress.value = TrashDeleteProgress(done, total, name)
                        }
                    } finally {
                        deleteProgress.value = null
                        selection.value = emptySet()
                    }
                }
            }
        }
    }
}
