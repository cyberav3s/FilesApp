package com.cyberav3s.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.SelectionCheck
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem

enum class FileRowStyle {
    Standard,
    Compact,
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(
    item: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: FileRowStyle = FileRowStyle.Standard,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    moreMenu: (@Composable () -> Unit)? = null,
    /** Replaces the size shown under the name (e.g. "Google Docs" for files that have no byte size). */
    sizeText: String? = null,
    /** Thumbnail to show instead of the one derived from the file path (e.g. a remote URL or a prepared ImageRequest). */
    thumbnail: Any? = null,
) {
    val colors = FilesTheme.colors
    val standard = style == FileRowStyle.Standard
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.surface else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected }
            .padding(
                start = if (standard) 8.dp else 0.dp,
                end = if (selected) 12.dp else if (standard && onMoreClick == null) 8.dp else 0.dp,
                top = if (standard) 8.dp else 0.dp,
                bottom = if (standard) 8.dp else 0.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FileLeadingTile(item, thumbnail = thumbnail)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.displayName(LocalFileDisplay.current), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.kind == com.cyberav3s.core.model.FileKind.Archive) com.cyberav3s.core.model.ArchiveFormat.forName(item.name)?.let { f ->
                    val label = if (f.isTar && f != com.cyberav3s.core.model.ArchiveFormat.Tar) "TAR." + f.label else f.label
                    Text(label, Modifier.clip(RoundedCornerShape(4.dp)).background(colors.surfaceHigh).padding(horizontal = 6.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val first = sizeText ?: if (item.isDirectory) item.childCount?.let { pluralStringResource(R.plurals.file_items_count, it, it) } else formatFileSize(item.sizeBytes)
                if (first != null) {
                    Text(first, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
                    Box(Modifier.width(1.dp).height(12.dp).alpha(0.5f).background(colors.textTertiary))
                }
                Text(formatModified(item.modifiedMillis), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
            }
        }
        when {
            selected -> SelectionCheck()
            onMoreClick != null -> Box {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onMoreClick),
                    contentAlignment = Alignment.Center,
                ) { FilesIcon(FilesIcons.More, stringResource(R.string.more_options), Modifier.size(24.dp), tint = colors.textSecondary) }
                moreMenu?.invoke()
            }
        }
    }
}
