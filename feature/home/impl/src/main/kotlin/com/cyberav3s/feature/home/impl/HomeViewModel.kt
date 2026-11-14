package com.cyberav3s.feature.home.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.data.repository.MediaRepository
import com.cyberav3s.core.data.repository.StorageRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.StorageVolumeInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object Error : HomeUiState
    data class Success(
        val recents: List<FileItem>,
        val phone: StorageVolumeInfo?,
        val other: StorageVolumeInfo?,
        val showCoachMark: Boolean,
    ) : HomeUiState
}

sealed interface HomeAction {
    data object CoachMarkDismissed : HomeAction
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    media: MediaRepository,
    storage: StorageRepository,
    private val userData: UserDataRepository,
    googleAuth: com.cyberav3s.core.cloud.GoogleAuth,
) : ViewModel() {

    val account: StateFlow<com.cyberav3s.core.cloud.CloudAccount?> = googleAuth.account

    val uiState: StateFlow<HomeUiState> = combine(
        media.observeRecents(RECENT_LIMIT).map { it to storage.volumes() },
        userData.userData.map { it.coachMarkShown }.distinctUntilChanged(),
    ) { (recents, volumes), coachShown ->
        HomeUiState.Success(
            recents = recents,
            phone = volumes.firstOrNull { it.isPrimary },
            other = volumes.firstOrNull { !it.isPrimary },
            showCoachMark = !coachShown,
        ) as HomeUiState
    }
        .catch { emit(HomeUiState.Error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.CoachMarkDismissed -> viewModelScope.launch { userData.setCoachMarkShown(true) }
        }
    }

    private companion object { const val RECENT_LIMIT = 10 }
}
