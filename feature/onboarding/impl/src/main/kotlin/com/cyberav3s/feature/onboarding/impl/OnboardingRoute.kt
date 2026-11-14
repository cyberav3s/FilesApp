package com.cyberav3s.feature.onboarding.impl

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.ui.openAllFilesAccessSettings
import com.cyberav3s.core.ui.openAppDetailsSettings
import com.cyberav3s.feature.onboarding.api.OnboardingRoute

fun NavGraphBuilder.onboardingScreen(onFinished: () -> Unit) {
    composable<OnboardingRoute> { OnboardingDestination(onFinished = onFinished) }
}

@Composable
internal fun OnboardingDestination(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    fun notificationStepNeeded() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.hasNotificationPermission()

    LaunchedEffect(state.finished) { if (state.finished) onFinished() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAction(OnboardingAction.Resumed(notificationStepNeeded()))
    }

    val legacyStorageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onAction(OnboardingAction.Resumed(notificationStepNeeded()))
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.onAction(if (granted) OnboardingAction.NotificationsHandled else OnboardingAction.NotificationsDenied)
    }

    val step = state.step ?: return
    OnboardingScreen(
        step = step,
        onGetStarted = { viewModel.onAction(OnboardingAction.GetStarted) },
        onAllowAccess = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.openAllFilesAccessSettings()
            else legacyStorageLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE),
            )
        },
        onNotNow = { viewModel.onAction(OnboardingAction.NotNow) },
        onOpenSettings = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) context.openAllFilesAccessSettings()
            else context.openAppDetailsSettings()
        },
        onMaybeLater = { viewModel.onAction(OnboardingAction.MaybeLater) },
        onTurnOnNotifications = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            else viewModel.onAction(OnboardingAction.NotificationsHandled)
        },
        onSkipNotifications = { viewModel.onAction(OnboardingAction.NotificationsHandled) },
        onOpenNotificationSettings = { context.openNotificationSettings() },
        onContinueWithoutNotifications = { viewModel.onAction(OnboardingAction.ContinueWithoutNotifications) },
        modifier = modifier,
    )
}

private fun Context.hasNotificationPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun Context.openNotificationSettings() {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
    } else null
    val ok = intent != null && runCatching { startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!ok) openAppDetailsSettings()
}
