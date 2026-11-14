package com.cyberav3s.feature.safe.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.security.SafeItem
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class SafeScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val items = listOf(
        SafeItem("1", "Passport scan.pdf", "/storage/emulated/0/Documents/Passport scan.pdf", FileKind.Document, 2_400_000, 1_730_000_000_000, 1_730_000_000_000),
        SafeItem("2", "IMG_2041.jpg", "/storage/emulated/0/DCIM/Camera/IMG_2041.jpg", FileKind.Image, 3_100_000, 1_729_000_000_000, 1_730_100_000_000),
        SafeItem("3", "Tax return 2025.xlsx", "", FileKind.Document, 84_000, 1_728_000_000_000, 1_730_200_000_000),
    )

    @Test fun s1CreatePin() = shot("safe_s1_create_pin", SafeUiState(loading = false, prompt = PinPrompt.Create(), enteredDigits = 0))
    @Test fun s1ConfirmPin() = shot("safe_s1b_confirm_pin", SafeUiState(loading = false, prompt = PinPrompt.Create(confirming = true), enteredDigits = 2))
    @Test fun s2EnterPin() = shot("safe_s2_enter_pin", SafeUiState(loading = false, prompt = PinPrompt.Enter(), enteredDigits = 1))
    @Test fun s2EnterPinFingerprint() = shot("safe_s2b_enter_pin_fingerprint", SafeUiState(loading = false, prompt = PinPrompt.Enter(), biometricEnabled = true, fingerprintOn = true))
    @Test fun s3WrongPin() = shot("safe_s3_wrong_pin", SafeUiState(loading = false, prompt = PinPrompt.Enter(attemptsLeft = 3)))
    @Test fun s3LockedOut() = shot("safe_s3b_locked_out", SafeUiState(loading = false, prompt = PinPrompt.Enter(attemptsLeft = 0, lockedUntilMillis = 31_000), nowMillis = 4_000))
    @Test fun s4Contents() = shot("safe_s4_contents", SafeUiState(loading = false, items = items))
    @Test fun s4Selection() = shot("safe_s4b_selection", SafeUiState(loading = false, items = items, selection = setOf("1", "3")))
    @Test fun s4WithFolder() = shot(
        "safe_s4c_folders",
        SafeUiState(
            loading = false,
            items = listOf(SafeItem("f", "Holidays 2025", "/storage/emulated/0/DCIM/Holidays 2025", FileKind.Folder, 0, 1_730_000_000_000, 1_730_000_000_000, isDirectory = true)) + items,
            childCounts = mapOf("f" to 42),
        ),
    )
    @Test fun s5Empty() = shot("safe_s5_empty", SafeUiState(loading = false))
    @Test fun s5EmptyLight() = shot("safe_s5_empty_light", SafeUiState(loading = false), dark = false)

    private fun shot(name: String, state: SafeUiState, dark: Boolean = true) {
        compose.mainClock.autoAdvance = false
        compose.setContent { FilesAppTheme(darkTheme = dark) { SafeScreen(state, onAction = {}, onBack = {}) } }
        compose.mainClock.advanceTimeBy(500)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
