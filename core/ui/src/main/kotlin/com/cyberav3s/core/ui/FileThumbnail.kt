package com.cyberav3s.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import com.cyberav3s.core.designsystem.component.FileTile
import com.cyberav3s.core.designsystem.component.SelectionCheck
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import java.io.File

@Composable
fun FileThumbnail(item: FileItem, modifier: Modifier = Modifier) {
    AsyncImage(model = File(item.path), contentDescription = item.name, modifier = modifier, contentScale = ContentScale.Crop)
}

private val PreviewableImages: Set<String> = buildSet {
    addAll(listOf("jpg", "jpeg", "jpe", "jfif", "png", "apng", "gif", "webp", "bmp", "dib", "wbmp", "ico", "cur", "svg", "tif", "tiff", "psd"))
    addAll(listOf("dng", "cr2", "nef", "nrw", "arw", "srw", "orf", "rw2", "raf", "pef"))
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) addAll(listOf("heic", "heif"))
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) add("avif")
}

fun FileItem.hasImagePreview(): Boolean =
    kind == FileKind.Image && !isDirectory && path.startsWith("/") && name.substringAfterLast('.', "").lowercase() in PreviewableImages

@Composable
fun FileLeadingTile(item: FileItem, modifier: Modifier = Modifier, size: Dp = 56.dp, thumbnail: Any? = null) {
    val model = if (LocalFileDisplay.current.showThumbnails) thumbnail ?: remember(item.path, item.modifiedMillis) { thumbnailFor(item) } else null
    if (model == null) {
        FileTile(item.tileIcon(), modifier, size = size, iconSize = 24.dp, tint = item.tileTint())
        return
    }
    var loaded by remember(model) { mutableStateOf(false) }
    Box(modifier.size(size).clip(RoundedCornerShape(8.dp))) {
        if (!loaded) FileTile(item.tileIcon(), size = size, iconSize = 24.dp, tint = item.tileTint())
        AsyncImage(
            model = model as? ImageRequest ?: ImageRequest.Builder(LocalPlatformContext.current)
                .data(model)
                .crossfade(true)
                .build(),
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
            onSuccess = { loaded = true },
            onError = { loaded = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridItem(
    item: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = FilesTheme.colors
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(colors.chip)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick).semantics { this.selected = selected },
    ) {
        val thumb = if (LocalFileDisplay.current.showThumbnails) remember(item.path, item.modifiedMillis) { thumbnailFor(item) } else null
        var loaded by remember(thumb) { mutableStateOf(false) }
        if (!loaded) {
            Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                FileTile(item.tileIcon(), tint = item.tileTint())
                Text(item.displayName(LocalFileDisplay.current), style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
        if (thumb != null) AsyncImage(
            model = thumb, contentDescription = item.name, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            onSuccess = { loaded = true }, onError = { loaded = false },
        )
        if (selected) {
            Box(Modifier.fillMaxSize().background(colors.brand.copy(alpha = 0.25f)))
            SelectionCheck(Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
    }
}
