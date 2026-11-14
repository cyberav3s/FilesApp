package com.cyberav3s.feature.onboarding.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyberav3s.core.data.repository.StoragePermissionRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class OnboardingStep { Welcome, StorageAccess, AccessDenied, Notifications, NotificationsDenied }

data class OnboardingUiState(
    val step: OnboardingStep? = null,
    val finished: Boolean = false,
)

sealed interface OnboardingAction {
    data object GetStarted : OnboardingAction
    data object NotNow : OnboardingAction
    data object MaybeLater : OnboardingAction
    data object NotificationsHandled : OnboardingAction
    data object NotificationsDenied : OnboardingAction
    data object ContinueWithoutNotifications : OnboardingAction

    data class Resumed(val notificationStepNeeded: Boolean) : OnboardingAction
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val userData: UserDataRepository,
    private val permissions: StoragePermissionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private var returningUser = false

    init {
        viewModelScope.launch {
            returningUser = userData.userData.first().onboardingCompleted
            _uiState.update { it.copy(step = if (returningUser) OnboardingStep.StorageAccess else OnboardingStep.Welcome) }
        }
    }

    fun onAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.GetStarted -> setStep(OnboardingStep.StorageAccess)
            OnboardingAction.NotNow -> setStep(OnboardingStep.AccessDenied)
            OnboardingAction.MaybeLater -> finish()
            OnboardingAction.NotificationsHandled -> finish()
            OnboardingAction.NotificationsDenied -> setStep(OnboardingStep.NotificationsDenied)
            OnboardingAction.ContinueWithoutNotifications -> finish()
            is OnboardingAction.Resumed -> {
                val step = _uiState.value.step
                val waitingForAccess = step == OnboardingStep.StorageAccess || step == OnboardingStep.AccessDenied
                if (step == OnboardingStep.NotificationsDenied && !action.notificationStepNeeded) { finish(); return }
                if (waitingForAccess && permissions.hasAllFilesAccess()) {
                    if (action.notificationStepNeeded && !returningUser) setStep(OnboardingStep.Notifications) else finish()
                }
            }
        }
    }

    private fun setStep(step: OnboardingStep) = _uiState.update { it.copy(step = step) }

    private fun finish() {
        viewModelScope.launch {
            userData.setOnboardingCompleted(true)
            _uiState.update { it.copy(finished = true) }
        }
    }
}
