package com.cyberav3s.feature.storage.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.data.repository.StorageAnalysisRepository
import com.cyberav3s.core.data.repository.StorageRepository
import com.cyberav3s.core.model.StorageBreakdown
import com.cyberav3s.core.model.StorageVolumeInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StorageUiState {
    data object Loading : StorageUiState
    data object Error : StorageUiState
    data class Content(val breakdown: StorageBreakdown) : StorageUiState
}

@HiltViewModel
class StorageViewModel @Inject constructor(private val analysis: StorageAnalysisRepository) : ViewModel() {
    private val _state = MutableStateFlow<StorageUiState>(StorageUiState.Loading)
    val uiState: StateFlow<StorageUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.value = try { StorageUiState.Content(analysis.breakdown()) } catch (_: Exception) { StorageUiState.Error }
        }
    }
}

@HiltViewModel
class OtherStorageViewModel @Inject constructor(
    private val storage: StorageRepository,
    serverRepository: com.cyberav3s.core.network.ServerRepository,
    googleAuth: com.cyberav3s.core.cloud.GoogleAuth,
) : ViewModel() {
    val driveAccount: StateFlow<com.cyberav3s.core.cloud.CloudAccount?> = googleAuth.account
    val servers: StateFlow<List<com.cyberav3s.core.network.NetworkServer>> = serverRepository.servers
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _volumes = MutableStateFlow<List<StorageVolumeInfo>?>(null)
    val volumes: StateFlow<List<StorageVolumeInfo>?> = _volumes.asStateFlow()

    init { viewModelScope.launch { _volumes.value = storage.volumes().filter { !it.isPrimary } } }
}
