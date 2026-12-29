package com.cyberav3s.feature.image.impl

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesHero
import android.os.Environment
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import coil3.compose.AsyncImage
import com.cyberav3s.core.designsystem.component.DialogButton
import com.cyberav3s.core.designsystem.component.DialogButtonStyle
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesDialog
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.SheetRow
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.component.liquidGlass
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import com.cyberav3s.core.ui.formatFileSize
import com.cyberav3s.core.ui.openWithChooser
import com.cyberav3s.core.ui.shareFiles
import com.cyberav3s.feature.image.api.ImageViewerRoute
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun NavGraphBuilder.imageViewerScreen(onBack: () -> Unit, onEdit: (String) -> Unit) {
    composable<ImageViewerRoute> { ImageViewerDestination(onBack, onEdit) }
}

private enum class ViewerSheet { More, Info, Wallpaper }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ImageViewerDestination(onBack: () -> Unit, onEdit: (String) -> Unit, vm: ImageViewerViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.state.collectAsStateWithLifecycle()
    val images = state.images

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!state.loaded) return@Box
        if (images.isEmpty()) {
            Text(stringResource(R.string.image_empty), Modifier.align(Alignment.Center), color = Color.White, style = MaterialTheme.typography.bodyMedium)
            FilesIconButton(FilesIcons.Back, stringResource(R.string.image_back), onBack, Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(8.dp), tint = Color.White)
            return@Box
        }

        val pager = rememberPagerState(initialPage = images.indexOfFirst { it.path == state.startPath }.coerceAtLeast(0), pageCount = { images.size })
        var chrome by remember { mutableStateOf(true) }
        var zoom by remember { mutableFloatStateOf(1f) }
        var slideshow by remember { mutableStateOf(false) }
        var paused by remember { mutableStateOf(false) }
        var sheet by remember { mutableStateOf<ViewerSheet?>(null) }
        var confirmDelete by remember { mutableStateOf(false) }
        var details by remember { mutableStateOf<ImageDetails?>(null) }
        val current = images.getOrNull(pager.currentPage) ?: images.last()
        val zoomed = zoom > 1.01f

        LaunchedEffect(pager.currentPage) { zoom = 1f }
        LaunchedEffect(slideshow, paused, pager.currentPage) {
            if (slideshow && !paused) { delay(3000); pager.animateScrollToPage((pager.currentPage + 1) % images.size) }
        }

        val glassBackdrop = rememberGlassBackdrop()
        HorizontalPager(pager, Modifier.fillMaxSize().glassBackdrop(glassBackdrop), userScrollEnabled = !zoomed, key = { images.getOrNull(it)?.path ?: it }) { page ->
            ZoomableImage(
                item = images[page], active = page == pager.currentPage,
                onZoom = { if (page == pager.currentPage) zoom = it },
                onTap = { if (slideshow) paused = !paused else chrome = !chrome },
                onOpenWith = { if (!context.openWithChooser(images[page])) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.cant_open) },
                onDetails = { sheet = ViewerSheet.Info },
            )
        }

        val showChrome = chrome && !zoomed && !slideshow
        if (zoomed) Text("${(zoom * 100).roundToInt()}%", Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(16.dp).background(Color.Black.copy(0.55f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp), color = Color.White, style = MaterialTheme.typography.labelMedium)

        if (showChrome) {
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color.Black.copy(0.45f)).windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIconButton(FilesIcons.Back, stringResource(R.string.image_back), onBack, tint = Color.White)
                Text(current.name, Modifier.weight(1f).padding(horizontal = 4.dp), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                FilesIconButton(FilesIcons.More, stringResource(R.string.image_more), { sheet = ViewerSheet.More }, tint = Color.White)
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.60f)),
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.image_counter, pager.currentPage + 1, images.size), color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 8.dp))
                Filmstrip(images, pager.currentPage) { scope.launch { pager.scrollToPage(it) } }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .liquidGlass(shape = CircleShape, backdrop = glassBackdrop, glass = Glass.Clear.dimmed().interactive())
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilesIconButton(
                        FilesIcons.Share,
                        stringResource(R.string.image_share),
                        {
                            if (!context.shareFiles(listOf(current.path))) {
                                com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.cant_open)
                            }
                        },
                        tint = Color.White
                    )

                    FilesIconButton(
                        FilesIcons.Edit,
                        stringResource(R.string.image_edit),
                        { onEdit(current.path) },
                        tint = Color.White
                    )

                    FilesIconButton(
                        FilesIcons.Info,
                        stringResource(R.string.image_info),
                        { sheet = ViewerSheet.Info },
                        tint = Color.White
                    )

                    FilesIconButton(
                        FilesIcons.Delete,
                        stringResource(R.string.image_delete),
                        { confirmDelete = true },
                        tint = Color.White
                    )
                }
            }
        }

        if (slideshow) {
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp).background(Color.Black.copy(0.55f), CircleShape).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilesIconButton(if (paused) FilesIcons.Play else FilesIcons.Pause, stringResource(if (paused) R.string.image_play else R.string.image_pause), { paused = !paused }, tint = Color.White)
                FilesIconButton(FilesIcons.Close, stringResource(R.string.image_close_slideshow), { slideshow = false; paused = false }, tint = Color.White)
            }
        }

        LaunchedEffect(sheet, current.path) { if (sheet == ViewerSheet.Info) details = vm.details(current) }
        when (sheet) {
            ViewerSheet.More -> FilesBottomSheet({ sheet = null }) {
                SheetRow(stringResource(R.string.image_slideshow), { sheet = null; slideshow = true; paused = false }, icon = FilesIcons.Slideshow)
                SheetRow(stringResource(R.string.image_set_wallpaper), { sheet = ViewerSheet.Wallpaper }, icon = FilesIcons.Wallpaper)
                SheetRow(stringResource(R.string.image_open_with), { sheet = null; if (!context.openWithChooser(current)) com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.cant_open) }, icon = FilesIcons.OpenWith)
            }
            ViewerSheet.Wallpaper -> FilesBottomSheet({ sheet = null }) {
                SheetTitle(stringResource(R.string.wallpaper_title))
                listOf(WallpaperTarget.Home to R.string.wallpaper_home, WallpaperTarget.Lock to R.string.wallpaper_lock, WallpaperTarget.Both to R.string.wallpaper_both).forEach { (t, label) ->
                    SheetRow(stringResource(label), {
                        sheet = null
                        scope.launch {
                            val ok = vm.setWallpaper(current.path, t)
                            com.cyberav3s.core.designsystem.component.FilesMessages.show(context, if (ok) R.string.wallpaper_done else R.string.wallpaper_failed)
                        }
                    })
                }
            }
            ViewerSheet.Info -> FilesBottomSheet({ sheet = null }) { InfoContent(current.name, details) }
            null -> Unit
        }
        if (confirmDelete) {
            var days by remember { mutableStateOf(30) }
            LaunchedEffect(Unit) { days = vm.retentionDays() }
            FilesDialog(
                onDismissRequest = { confirmDelete = false },
                title = stringResource(R.string.delete_title), body = stringResource(R.string.delete_body, days),
                actions = {
                    DialogButton(stringResource(R.string.delete_cancel), { confirmDelete = false })
                    DialogButton(stringResource(R.string.delete_confirm), {
                        confirmDelete = false
                        vm.delete(current.path) { com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.delete_done); if (images.size <= 1) onBack() }
                    }, style = DialogButtonStyle.Danger)
                },
            )
        }
    }
}

@Composable
private fun ZoomableImage(
    item: com.cyberav3s.core.model.FileItem,
    active: Boolean,
    onZoom: (Float) -> Unit,
    onTap: () -> Unit,
    onOpenWith: () -> Unit = {},
    onDetails: () -> Unit = {},
) {
    var failed by remember(item.path) { mutableStateOf(false) }
    if (failed) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            FilesHero(
                FilesIcons.Error, stringResource(R.string.image_error_title),
                stringResource(R.string.image_error_body, item.name.substringAfterLast('.', "").uppercase().ifEmpty { "?" }),
            )
            Spacer(Modifier.height(32.dp))
            FilesPrimaryButton(stringResource(R.string.image_open_with), onOpenWith)
            Spacer(Modifier.height(12.dp))
            FilesSecondaryButton(stringResource(R.string.image_error_details), onDetails)
        }
        return
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(active) { if (!active) { scale = 1f; offset = Offset.Zero } }
    val reduceMotion = com.cyberav3s.core.ui.LocalFileDisplay.current.reduceMotion
    val zoomScope = androidx.compose.runtime.rememberCoroutineScope()

    fun clamp(o: Offset, s: Float): Offset {
        val mx = size.width * (s - 1f) / 2f; val my = size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(
        Modifier.fillMaxSize().onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        val target = if (scale > 1.01f) 1f else 2.5f
                        if (reduceMotion) { scale = target; offset = Offset.Zero; onZoom(scale) }
                        else zoomScope.launch {
                            val startOffset = offset; val from = scale
                            androidx.compose.animation.core.animate(from, target, animationSpec = androidx.compose.animation.core.tween(com.cyberav3s.core.designsystem.motion.FilesMotion.IMAGE_ZOOM, easing = com.cyberav3s.core.designsystem.motion.FilesMotion.EaseOut)) { v, _ ->
                                scale = v; offset = startOffset * ((target - v) / (target - from)).coerceIn(0f, 1f); onZoom(v)
                            }
                            offset = Offset.Zero
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2 || scale > 1.01f) {
                            val zoom = event.calculateZoom(); val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale <= 1.01f) Offset.Zero else clamp(offset + pan, scale)
                            onZoom(scale)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = File(item.path), contentDescription = item.name, contentScale = ContentScale.Fit, onError = { failed = true },
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
        )
    }
}

@Composable
private fun Filmstrip(images: List<com.cyberav3s.core.model.FileItem>, current: Int, onSelect: (Int) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(current) { list.animateScrollToItem((current - 3).coerceAtLeast(0)) }
    LazyRow(state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(images, key = { _, it -> it.path }) { i, img ->
            val sel = i == current
            AsyncImage(
                model = File(img.path), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(if (sel) 64.dp else 48.dp).clip(RoundedCornerShape(8.dp)).then(if (sel) Modifier.border(2.dp, Color.White, RoundedCornerShape(8.dp)) else Modifier).clickable { onSelect(i) },
            )
        }
    }
}

@Composable
private fun InfoContent(name: String, d: ImageDetails?) {
    val colors = com.cyberav3s.core.designsystem.theme.FilesTheme.colors
    @Composable fun Row2(value: String, label: String) = Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.textTertiary)
    }
    SheetTitle(stringResource(R.string.info_title))
    Row2(name, stringResource(R.string.info_name))
    if (d == null) return
    Row2(stringResource(R.string.info_size_value, formatFileSize(d.sizeBytes), d.width, d.height), stringResource(R.string.info_size))
    Row2(DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM, java.time.format.FormatStyle.SHORT).format(Instant.ofEpochMilli(d.takenMillis).atZone(ZoneId.systemDefault())), stringResource(R.string.info_taken))
    d.camera?.let { Row2(it, stringResource(R.string.info_camera)) }
    d.location?.let { Row2(it, stringResource(R.string.info_location)) }
    val root = Environment.getExternalStorageDirectory().absolutePath
    val shown = if (d.folder.startsWith(root)) "/${stringResource(R.string.info_storage_root)}${d.folder.removePrefix(root)}/${d.name}" else "${d.folder}/${d.name}"
    Row2(shown, stringResource(R.string.info_path))
}
