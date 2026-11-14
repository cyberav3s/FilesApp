package com.cyberav3s.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.data.repository.StoragePermissionRepository
import com.cyberav3s.core.data.repository.TrashRepository
import kotlinx.coroutines.launch
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.model.UserData
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val userData: UserData, val hasStorageAccess: Boolean) : MainUiState
}

@HiltViewModel
class MainViewModel @Inject constructor(
    userDataRepository: UserDataRepository,
    permissions: StoragePermissionRepository,
    trash: TrashRepository,
    storageWarnings: com.cyberav3s.core.data.operation.StorageWarnings,
) : ViewModel() {

    init {
        viewModelScope.launch { runCatching { trash.purgeExpired(userDataRepository.userData.first().trashRetentionDays) } }
        storageWarnings.check()
    }

    val uiState: StateFlow<MainUiState> = userDataRepository.userData
        .map { MainUiState.Ready(it, permissions.hasAllFilesAccess()) as MainUiState }
        .stateIn(viewModelScope, SharingStarted.Eagerly, MainUiState.Loading)
}
