package com.cyberav3s.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cyberav3s.core.designsystem.component.ActionBarItem
import com.cyberav3s.core.designsystem.component.ChipTile
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.FilesActionBar
import com.cyberav3s.core.designsystem.component.FilesBanner
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesNavPill
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesProgressBar
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.NavPillItem
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesAppTheme
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w375dp-h812dp-xxhdpi")
class ComponentScreenshotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun componentsDark() = capture("components_dark", dark = true)

    @Test fun componentsLight() = capture("components_light", dark = false)

    private fun capture(name: String, dark: Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent { FilesAppTheme(darkTheme = dark) { Gallery() } }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Composable
    private fun Gallery() {
        Column(
            Modifier.width(375.dp).background(FilesTheme.colors.bgApp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FilesTopBar("Safe folder", onBack = {}, backDescription = "Back")
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                FilesBanner(FilesIcons.Info, "Items in Trash are deleted forever after 30 days.")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChipTile(FilesIcons.StarFilled, "Starred", {}, Modifier.weight(1f))
                    ChipTile(FilesIcons.LockFilled, "Safe folder", {}, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlChip(FilesIcons.List, "List", {}, selected = true)
                    ControlChip(FilesIcons.Grid, "Grid", {}, selected = false)
                    FilesSwitch(checked = true, onCheckedChange = {})
                    FilesSwitch(checked = false, onCheckedChange = {})
                }
                FilesProgressBar(0.62f)
                FilesPrimaryButton("Add files", {})
                FilesSecondaryButton("Cancel transfer", {})
                FilesActionBar(
                    listOf(
                        ActionBarItem(FilesIcons.Share, "Share", {}),
                        ActionBarItem(FilesIcons.Move, "Move", {}),
                        ActionBarItem(FilesIcons.Delete, "Delete", {}),
                    ),
                )
                FilesHero(FilesIcons.LockRound, "Nothing hidden yet", "Move private files here from any folder using “Add to Safe folder”.")
                FilesNavPill(
                    listOf(NavPillItem(FilesIcons.Home, "Home"), NavPillItem(FilesIcons.StorageClean, "Clean"), NavPillItem(FilesIcons.Nearby, "Nearby")),
                    selectedIndex = 0, onSelect = {},
                )
            }
        }
    }
}
