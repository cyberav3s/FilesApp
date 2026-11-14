package com.cyberav3s.feature.scanner.impl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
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
class ScannerScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun page(w: Int = 600, h: Int = 800) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        val c = Canvas(this); c.drawColor(Color.rgb(40, 40, 40))
        val paper = Paint().apply { color = Color.rgb(242, 242, 236) }
        c.drawRect(60f, 70f, 540f, 740f, paper)
        val line = Paint().apply { color = Color.rgb(170, 170, 165); strokeWidth = 8f }
        for (i in 0 until 9) c.drawLine(110f, 140f + i * 60f, if (i % 4 == 3) 360f else 490f, 140f + i * 60f, line)
    }

    @Test fun d2Adjust() {
        val src = page()
        val state = ScannerUiState(step = ScanStep.Adjust, source = src, preview = src, quad = Quad(Pt(60f, 70f), Pt(540f, 70f), Pt(540f, 740f), Pt(60f, 740f)))
        compose.setContent { FilesAppTheme(darkTheme = true) { AdjustStage(state, vm = null, onBack = {}) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/scan_d2_adjust.png")
    }

    @Test fun d3Save() {
        val state = ScannerUiState(step = ScanStep.Save, pages = listOf(page(480, 670)), fileName = "Scan 2026-11-04", folder = "/storage/emulated/0/Documents/Scans")
        compose.setContent { FilesAppTheme(darkTheme = true) { SaveStage(state, vm = null, onBack = {}, onPickFolder = {}) } }
        compose.onRoot().captureRoboImage("src/test/screenshots/scan_d3_save.png")
    }
}
