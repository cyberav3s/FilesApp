package com.cyberav3s.feature.settings.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.cloud.CloudAccount
import com.cyberav3s.core.cloud.DriveQuota
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.model.ThemeMode
import com.cyberav3s.core.model.UserData
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class SettingsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val state = SettingsUiState(UserData(themeMode = ThemeMode.Dark), hasStorageAccess = true, trashBytes = 124_000_000, cacheBytes = 86_000_000)
    private val account = CloudAccount("burge@gmail.com", "Burge", null)

    @Test fun main() = shot("settings_main") { SettingsMain(state, account, {}, {}, {}, {}) }
    @Test fun g1Appearance() = shot("settings_g1_appearance") { AppearanceScreen(state, {}, {}, {}, { _, _ -> }) }
    @Test fun g2Notifications() = shot("settings_g2_notifications") { NotificationsScreen(state, systemAllowed = true, {}, {}, { _, _ -> }) }
    @Test fun g3StorageAbout() = shot("settings_g3_storage_about") { StorageAboutScreen(state, "1.0", {}, {}, {}, {}, {}, {}) }
    @Test fun n2Cloud() = shot("settings_n2_cloud") { CloudAccountsScreen(account, DriveQuota(4_200_000_000, 15_000_000_000), {}, {}) }
    @Test fun n2CloudDisconnected() = shot("settings_n2_cloud_off") { CloudAccountsScreen(null, null, {}, {}) }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { FilesAppTheme(darkTheme = true) { content() } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
