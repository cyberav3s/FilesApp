package com.cyberav3s.feature.nearby.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class NearbyScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val peers = listOf(Peer("a", "Pixel 7"), Peer("b", "Aarav’s iPhone"), Peer("c", "Galaxy A54"))
    private val outbox = listOf(OutgoingFile("/x/a.jpg", "a.jpg", 2_000_000), OutgoingFile("/x/b.mp4", "b.mp4", 48_000_000))

    @Test fun t1Idle() = radar("nearby_t1_idle", NearbyUiState(NearbyState(localName = "Pixel 8")))
    @Test fun t1Scanning() = radar("nearby_t1_scanning", NearbyUiState(NearbyState(mode = NearbyMode.Scanning, localName = "Pixel 8", peers = peers)))
    @Test fun t1Queued() = radar("nearby_t1_queued", NearbyUiState(NearbyState(mode = NearbyMode.Scanning, peers = peers, outbox = outbox), wifiOff = true))
    @Test fun t1IncomingRequest() = radar("nearby_t1_incoming", NearbyUiState(NearbyState(mode = NearbyMode.Scanning, localName = "Pixel 8", incoming = IncomingRequest("a", "Pixel 7", "4821"))))
    @Test fun t1Pairing() = radar("nearby_t1_pairing", NearbyUiState(NearbyState(mode = NearbyMode.Scanning, peers = peers, link = Link("a", "Pixel 7", LinkStatus.AwaitingAccept, outgoing = true, code = "4821"))))
    @Test fun t1Connected() = radar("nearby_t1_connected", NearbyUiState(NearbyState(localName = "Pixel 8", link = Link("a", "Pixel 7", LinkStatus.Connected, outgoing = true))))
    @Test fun offlineBluetooth() = radar("nearby_offline_bluetooth", NearbyUiState(blocker = NearbyBlocker.BluetoothOff))
    @Test fun offlinePermissions() = radar("nearby_offline_permissions", NearbyUiState(blocker = NearbyBlocker.PermissionsNeeded))
    @Test fun t1Light() = radar("nearby_t1_scanning_light", NearbyUiState(NearbyState(mode = NearbyMode.Scanning, peers = peers)), dark = false)

    @Test fun t2Transfer() = transfer(
        "nearby_t2_transfer",
        Transfer(
            1, "a", "Pixel 7", TransferDirection.Send, TransferPhase.Transferring,
            files = listOf(
                TransferFile(1, "IMG_2041.jpg", 3_100_000, 3_100_000, FileStatus.Done),
                TransferFile(2, "Trip.mp4", 48_000_000, 19_500_000, FileStatus.InProgress),
                TransferFile(3, "Notes.pdf", 820_000),
            ),
        ),
    )

    @Test fun t2ReceivedDone() = transfer(
        "nearby_t2_received",
        Transfer(
            2, "a", "Pixel 7", TransferDirection.Receive, TransferPhase.Done,
            files = listOf(TransferFile(1, "IMG_2041.jpg", 3_100_000, 3_100_000, FileStatus.Done, "/storage/emulated/0/Download/Nearby/IMG_2041.jpg")),
        ),
    )

    @OptIn(ExperimentalRoborazziApi::class)
    private fun radar(name: String, state: NearbyUiState, dark: Boolean = true) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FilesAppTheme(darkTheme = dark) {
                NearbyScreen(state, onBack = null, onSend = {}, onPeer = {}, onDisconnect = {}, onFixBlocker = {}, onWifiSettings = {},
                    onQuickShare = {}, onAccept = {}, onReject = {}, onCancelPairing = {}, animateRadar = false)
            }
        }
        compose.mainClock.advanceTimeBy(500)
        if (state.nearby.incoming != null || (state.nearby.link?.connected == false)) captureScreenRoboImage("src/test/screenshots/$name.png")
        else compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun transfer(name: String, t: Transfer) {
        compose.mainClock.autoAdvance = false
        compose.setContent { FilesAppTheme(darkTheme = true) { TransferScreen(t, onBack = {}, onCancel = {}, onDone = {}, onOpenFolder = {}) } }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
