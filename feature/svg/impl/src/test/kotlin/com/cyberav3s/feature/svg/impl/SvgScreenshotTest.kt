package com.cyberav3s.feature.svg.impl

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.docs.SvgInfo
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class SvgScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val info = SvgInfo(240f, 240f, listOf(0f, 0f, 240f, 240f), 6, 1, hasScripts = false, animated = false, animationSeconds = 0f)
    private val ready = SvgContent.Ready(info, "<svg/>", "<svg/>", 3_400)

    @Test fun v9Invalid() = shot("svg_v9_invalid", SvgUiState(name = "broken.svg", content = SvgContent.Invalid("Unexpected end", "<svg")))
    @Test fun v2Code() = shot("svg_v2_code", SvgUiState(name = "logo.svg", content = ready, tab = SvgTab.Code))
    @Test fun v2CodeLight() = shot("svg_v2_code_light", SvgUiState(name = "logo.svg", content = ready, tab = SvgTab.Code), dark = false)

    private fun shot(name: String, state: SvgUiState, dark: Boolean = true) {
        compose.setContent { FilesAppTheme(darkTheme = dark) { SvgScreen(state, vm = null, onBack = {}, onShare = {}) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }
}
