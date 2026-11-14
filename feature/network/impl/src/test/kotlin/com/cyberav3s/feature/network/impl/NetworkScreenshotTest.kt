package com.cyberav3s.feature.network.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.data.operation.ClipKind
import com.cyberav3s.core.data.operation.FileClip
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.network.NetworkServer
import com.cyberav3s.core.network.Protocol
import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.RemoteException
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class NetworkScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val server = NetworkServer(1, Protocol.Sftp, "Home NAS", "nas.local", path = "/volume1")
    private val entries = listOf(
        RemoteEntry("Photos", "/volume1/Photos", true, 0, 1_730_000_000_000),
        RemoteEntry("Backups", "/volume1/Backups", true, 0, 1_729_000_000_000),
        RemoteEntry("budget-2026.xlsx", "/volume1/budget-2026.xlsx", false, 48_200, 1_731_000_000_000),
        RemoteEntry("holiday.mp4", "/volume1/holiday.mp4", false, 812_000_000, 1_728_000_000_000),
    )
    private val noop = object : RemoteActions {
        override fun refresh() {}; override fun click(entry: RemoteEntry) {}; override fun toggle(entry: RemoteEntry) {}
        override fun clearSelection() {}; override fun selectAll() {}; override fun show(overlay: RemoteOverlay?) {}
        override fun download(entries: List<RemoteEntry>) {}; override fun requestUpload() {}; override fun paste() {}; override fun clearClip() {}
        override fun newFolder(name: String) {}; override fun rename(entry: RemoteEntry, name: String) {}; override fun delete(entries: List<RemoteEntry>) {}
        override fun editServer() {}; override fun disconnect() {}; override fun cancelJob() {}; override fun trustHostKey() {}
    }

    @Test fun browserContent() = remote("net_browser", RemoteUiState(server, "/volume1", RemoteStatus.Content, entries))
    @Test fun browserPasteBar() = remote("net_browser_paste", RemoteUiState(server, "/volume1/Photos", RemoteStatus.Content, entries.take(1), clip = FileClip(ClipKind.Copy, listOf("/a", "/b"))))
    @Test fun browserOffline() = remote("net_browser_offline", RemoteUiState(server, "/volume1", RemoteStatus.Offline))
    @Test fun browserAuthError() = remote("net_browser_auth_error", RemoteUiState(server, "/volume1", RemoteStatus.Error(RemoteException.AuthFailed())))

    @Test fun serverForm() = form("net_server_form", ServerEditUiState(loading = false, form = ServerForm(host = "nas.local", username = "me", path = "/volume1")))
    @Test fun serverFormFtpWarning() = form("net_server_form_ftp", ServerEditUiState(loading = false, form = ServerForm(protocol = Protocol.Ftp, port = "21", host = "192.168.1.20"), test = TestResult.Ok(12)))

    @Test fun n1AddServer() = form("net_n1_add_server", ServerEditUiState(loading = false, form = ServerForm(protocol = Protocol.Ftp, name = "Home NAS", port = "21", host = "192.168.1.20", username = "admin")))
    @Test fun n1Anonymous() = form("net_n1_anonymous", ServerEditUiState(loading = false, form = ServerForm(protocol = Protocol.Ftp, port = "21", host = "ftp.example.org", anonymous = true)))
    @Test fun n1TestFailed() = form("net_n1_test_failed", ServerEditUiState(loading = false, form = ServerForm(host = "nas.local", username = "me"), test = TestResult.Failed(RemoteException.Unreachable())))

    private fun remote(name: String, state: RemoteUiState) {
        compose.mainClock.autoAdvance = false
        compose.setContent { FilesAppTheme(darkTheme = true) { RemoteBrowserScreen(state, noop, onBack = {}) } }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun form(name: String, state: ServerEditUiState) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FilesAppTheme(darkTheme = true) {
                ServerEditScreen(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
