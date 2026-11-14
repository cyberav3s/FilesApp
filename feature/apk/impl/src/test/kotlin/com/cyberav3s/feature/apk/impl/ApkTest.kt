package com.cyberav3s.feature.apk.impl

import android.content.pm.PackageInstaller
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class ApkTest {
    @get:Rule val compose = createComposeRule()
    private val info = ApkInfo("recompa", "com.burge.recompa", "2.4.1", 9_000_000, null,
        listOf(PermissionGroup.Storage, PermissionGroup.Network, PermissionGroup.Notifications), 26)

    @Test fun groupsPermissions() {
        val g = ApkViewModel.groupsOf(listOf(
            "android.permission.INTERNET", "android.permission.READ_MEDIA_IMAGES", "android.permission.POST_NOTIFICATIONS",
            "android.permission.WAKE_LOCK", "android.permission.ACCESS_FINE_LOCATION", "com.vendor.permission.C2D_MESSAGE",
        ))
        assertEquals(listOf(PermissionGroup.Location, PermissionGroup.Storage, PermissionGroup.Network, PermissionGroup.Notifications, PermissionGroup.Other), g)
        assertEquals(InstallFailure.Conflict, ApkViewModel.failureOf(PackageInstaller.STATUS_FAILURE_CONFLICT))
    }

    @Test fun e21Details() = shot("apk_e21_details", ApkUiState.Details(info))
    @Test fun e22UnknownSources() = shot("apk_e22_unknown_sources", ApkUiState.Details(info, askUnknownSources = true))
    @Test fun e23Failed() = shot("apk_e23_failed", ApkUiState.Failed(info, InstallFailure.Conflict, null))

    private fun shot(name: String, state: ApkUiState) {
        compose.setContent { FilesAppTheme(darkTheme = true) { ApkScreen("recompa.apk", state, {}, {}, {}, {}, {}) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
