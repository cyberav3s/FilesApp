package com.filesapp.app

import android.os.Bundle
import androidx.compose.runtime.CompositionLocalProvider
import com.filesapp.core.ui.FileDisplay
import com.filesapp.core.ui.LocalFileDisplay
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.filesapp.core.designsystem.theme.FilesAppTheme
import com.filesapp.core.model.ThemeMode
import com.filesapp.feature.home.api.HomeRoute
import com.filesapp.feature.onboarding.api.OnboardingRoute
import com.filesapp.core.media.PipRegistry
import dagger.hilt.android.AndroidEntryPoint
import android.view.WindowManager
import androidx.lifecycle.lifecycleScope
import com.filesapp.core.security.VaultManager
import com.filesapp.core.security.VaultState
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val viewModel: MainViewModel by viewModels()
    @Inject lateinit var vault: VaultManager
    @Inject lateinit var player: androidx.media3.exoplayer.ExoPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.uiState.value is MainUiState.Loading }
        enableEdgeToEdge()
        guardSafeFolderContent()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val ready = state as? MainUiState.Ready ?: return@setContent

            val darkTheme = when (ready.userData.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            val start: Any = remember {
                if (ready.userData.onboardingCompleted && ready.hasStorageAccess) HomeRoute else OnboardingRoute
            }
            val display = ready.userData.let { FileDisplay(it.showExtensions, it.showThumbnails, it.reduceMotion) }
            FilesAppTheme(darkTheme = darkTheme) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                CompositionLocalProvider(
                    LocalFileDisplay provides display,
                    com.filesapp.core.designsystem.motion.LocalReduceMotion provides display.reduceMotion,
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, fontScale = 1f),
                ) { FilesApp(startDestination = start) }
            }
        }
    }

    private fun guardSafeFolderContent() {
        lifecycleScope.launch {
            vault.state.collect { state ->
                if (state == VaultState.Unlocked) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val playbackNotification = (viewModel.uiState.value as? MainUiState.Ready)?.userData?.playbackNotification ?: true
        if (!playbackNotification && !isChangingConfigurations && !isInPictureInPictureMode) player.pause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        PipRegistry.onUserLeaveHint?.invoke()
    }
}
