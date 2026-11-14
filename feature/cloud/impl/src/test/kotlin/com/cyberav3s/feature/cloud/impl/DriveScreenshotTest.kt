package com.cyberav3s.feature.cloud.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.cloud.CloudAccount
import com.cyberav3s.core.cloud.DriveItem
import com.cyberav3s.core.cloud.DriveQuota
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class DriveScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val account = CloudAccount("aarav@example.com", "Aarav Shah", null)
    private val noop = object : DriveActions {
        override fun refresh() {}; override fun openRoot(id: String, title: String) {}; override fun click(item: DriveItem) {}
        override fun toggle(item: DriveItem) {}; override fun clearSelection() {}; override fun selectAll() {}; override fun show(overlay: DriveOverlay?) {}
        override fun download(items: List<DriveItem>) {}; override fun requestUpload() {}; override fun paste() {}; override fun clearClip() {}
        override fun newFolder(name: String) {}; override fun rename(item: DriveItem, name: String) {}; override fun delete(items: List<DriveItem>) {}
        override fun disconnect() {}; override fun cancelJob() {}
    }

    @Test fun connect() = shot("drive_connect", DriveUiState(status = DriveStatus.NeedsConnect))
    @Test fun notConfigured() = shot("drive_not_configured", DriveUiState(configured = false, status = DriveStatus.NeedsConnect))
    @Test fun accountPage() = shot("drive_account", DriveUiState(account = account, status = DriveStatus.Content, quota = DriveQuota(9_800_000_000, 16_106_127_360)))
    @Test fun folder() = shot(
        "drive_folder",
        DriveUiState(
            account = account, folderId = "root", title = "My Drive", status = DriveStatus.Content,
            items = listOf(
                DriveItem("1", "Projects", DriveItem.FOLDER_MIME, 0, 1_730_000_000_000),
                DriveItem("2", "Q3 plan", "application/vnd.google-apps.document", 0, 1_731_000_000_000),
                DriveItem("3", "Budget", "application/vnd.google-apps.spreadsheet", 0, 1_729_000_000_000),
                DriveItem("4", "IMG_2041.jpg", "image/jpeg", 3_100_000, 1_728_000_000_000),
            ),
        ),
    )
    @Test fun offline() = shot("drive_offline", DriveUiState(account = account, folderId = "root", title = "My Drive", status = DriveStatus.Offline))

    private fun shot(name: String, state: DriveUiState) {
        compose.mainClock.autoAdvance = false
        compose.setContent { FilesAppTheme(darkTheme = true) { DriveScreen(state, noop, onBack = {}, onConnect = {}) } }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
