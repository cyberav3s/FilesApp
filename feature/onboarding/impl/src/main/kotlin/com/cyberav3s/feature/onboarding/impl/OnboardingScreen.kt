package com.cyberav3s.feature.onboarding.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesTextButton
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.designsystem.theme.FilesTheme

@Composable
internal fun OnboardingScreen(
    step: OnboardingStep,
    onGetStarted: () -> Unit,
    onAllowAccess: () -> Unit,
    onNotNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onMaybeLater: () -> Unit,
    onTurnOnNotifications: () -> Unit,
    onSkipNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenNotificationSettings: () -> Unit = {},
    onContinueWithoutNotifications: () -> Unit = {},
) {
    when (step) {
        OnboardingStep.Welcome -> OnboardingPage(
            icon = FilesIcons.Folder,
            title = stringResource(R.string.onboarding_welcome_title),
            body = stringResource(R.string.onboarding_welcome_body),
            primaryText = stringResource(R.string.onboarding_get_started),
            onPrimary = onGetStarted,
            modifier = modifier,
        )
        OnboardingStep.StorageAccess -> OnboardingPage(
            icon = FilesIcons.Folder,
            title = stringResource(R.string.onboarding_access_title),
            body = stringResource(R.string.onboarding_access_body),
            primaryText = stringResource(R.string.onboarding_allow_access),
            onPrimary = onAllowAccess,
            secondaryText = stringResource(R.string.onboarding_not_now),
            onSecondary = onNotNow,
            modifier = modifier,
        )
        OnboardingStep.AccessDenied -> OnboardingPage(
            icon = FilesIcons.Lock,
            title = stringResource(R.string.onboarding_denied_title),
            body = stringResource(R.string.onboarding_denied_body),
            primaryText = stringResource(R.string.onboarding_open_settings),
            onPrimary = onOpenSettings,
            secondaryText = stringResource(R.string.onboarding_maybe_later),
            onSecondary = onMaybeLater,
            modifier = modifier,
        )
        OnboardingStep.Notifications -> OnboardingPage(
            icon = FilesIcons.Notifications,
            title = stringResource(R.string.onboarding_notifications_title),
            body = stringResource(R.string.onboarding_notifications_body),
            primaryText = stringResource(R.string.onboarding_turn_on_notifications),
            onPrimary = onTurnOnNotifications,
            secondaryText = stringResource(R.string.onboarding_skip),
            onSecondary = onSkipNotifications,
            modifier = modifier,
        )
        OnboardingStep.NotificationsDenied -> OnboardingPage(
            icon = FilesIcons.Notifications,
            title = stringResource(R.string.onboarding_notifications_denied_title),
            body = stringResource(R.string.onboarding_notifications_denied_body),
            primaryText = stringResource(R.string.onboarding_open_settings),
            onPrimary = onOpenNotificationSettings,
            secondaryText = stringResource(R.string.onboarding_continue_without),
            onSecondary = onContinueWithoutNotifications,
            modifier = modifier,
        )
    }
}

@Composable
private fun OnboardingPage(
    icon: Int,
    title: String,
    body: String,
    primaryText: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().background(FilesTheme.colors.bgApp).safeDrawingPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        FilesHero(icon = icon, title = title, body = body, compact = false)
        Spacer(Modifier.weight(1f))
        Column(
            modifier = Modifier.padding(horizontal = 56.dp).padding(bottom = 24.dp),
        ) {
            FilesPrimaryButton(text = primaryText, onClick = onPrimary)
            if (secondaryText != null && onSecondary != null) {
                Spacer(Modifier.height(8.dp))
                FilesTextButton(text = secondaryText, onClick = onSecondary)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 375, heightDp = 812)
@Composable
private fun WelcomePreview() = FilesAppTheme(darkTheme = true) {
    OnboardingScreen(OnboardingStep.Welcome, {}, {}, {}, {}, {}, {}, {})
}

@Preview(showBackground = true, widthDp = 375, heightDp = 812)
@Composable
private fun DeniedPreviewLight() = FilesAppTheme(darkTheme = false) {
    OnboardingScreen(OnboardingStep.AccessDenied, {}, {}, {}, {}, {}, {}, {})
}
