package com.cyberav3s.app

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileTypes

enum class OpenWithChoice { TextViewer, OtherApps, Share }

object OpenWithMemory {
    private fun prefs(c: Context) = c.getSharedPreferences("open_with", Context.MODE_PRIVATE)
    fun get(c: Context, item: FileItem): OpenWithChoice? =
        prefs(c).getString(FileTypes.extensionOf(item.name), null)?.let { runCatching { OpenWithChoice.valueOf(it) }.getOrNull() }
    fun set(c: Context, item: FileItem, choice: OpenWithChoice) { prefs(c).edit().putString(FileTypes.extensionOf(item.name), choice.name).apply() }
}

@Composable
fun OpenWithSheet(item: FileItem, onDismiss: () -> Unit, onChoose: (OpenWithChoice, always: Boolean) -> Unit) {
    var choice by remember { mutableStateOf(OpenWithChoice.TextViewer) }
    FilesBottomSheet(onDismiss) {
        SheetTitle(stringResource(R.string.openwith_title, item.name))
        Option(FilesIcons.CodeRound, stringResource(R.string.openwith_text), stringResource(R.string.openwith_text_sub), choice == OpenWithChoice.TextViewer) { choice = OpenWithChoice.TextViewer }
        Option(FilesIcons.FileRound, stringResource(R.string.openwith_apps), stringResource(R.string.openwith_apps_sub), choice == OpenWithChoice.OtherApps) { choice = OpenWithChoice.OtherApps }
        Option(FilesIcons.Share, stringResource(R.string.openwith_share), stringResource(R.string.openwith_share_sub), choice == OpenWithChoice.Share) { choice = OpenWithChoice.Share }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilesSecondaryButton(stringResource(R.string.openwith_once), { onChoose(choice, false) }, Modifier.weight(1f))
            if (choice != OpenWithChoice.Share) FilesPrimaryButton(stringResource(R.string.openwith_always), { onChoose(choice, true) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Option(icon: Int, title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilesIcon(icon, null, Modifier.size(24.dp), tint = if (selected) colors.brand else colors.textPrimary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
        }
        if (selected) FilesIcon(FilesIcons.Check, null, Modifier.size(20.dp), tint = colors.brand)
    }
}
