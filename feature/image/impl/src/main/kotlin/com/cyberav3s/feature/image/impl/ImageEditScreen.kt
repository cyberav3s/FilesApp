package com.cyberav3s.feature.image.impl

import com.cyberav3s.core.designsystem.component.FilesLoadingIndicator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.ControlChip
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.feature.image.api.ImageEditRoute
import kotlin.math.hypot

fun NavGraphBuilder.imageEditScreen(onBack: () -> Unit) {
    composable<ImageEditRoute> { ImageEditDestination(onBack) }
}

private enum class Tab { Crop, Adjust, Filters }

@Composable
internal fun ImageEditDestination(onBack: () -> Unit, vm: ImageEditViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val st by vm.state.collectAsStateWithLifecycle()
    val colors = FilesTheme.colors
    var tab by remember { mutableStateOf(Tab.Adjust) }
    val failedMsg = stringResource(R.string.edit_load_failed)
    val saveFailed = stringResource(R.string.edit_save_failed)
    val savedFmt = stringResource(R.string.edit_saved, "%s")
    LaunchedEffect(st.failed) { if (st.failed) { com.cyberav3s.core.designsystem.component.FilesMessages.show(context, failedMsg); onBack() } }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.edit_cancel), Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onBack).padding(horizontal = 12.dp, vertical = 10.dp), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.edit_title), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text(
                stringResource(R.string.edit_save),
                Modifier.clip(CircleShape).background(colors.brand).clickable(enabled = st.bitmap != null && !st.saving, role = Role.Button) {
                    vm.save { name -> if (name != null) { com.cyberav3s.core.designsystem.component.FilesMessages.show(context, savedFmt.format(name)); onBack() } else com.cyberav3s.core.designsystem.component.FilesMessages.show(context, saveFailed) }
                }.padding(horizontal = 16.dp, vertical = 8.dp),
                color = colors.onBrand, style = MaterialTheme.typography.bodyLarge,
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val bmp = st.bitmap
            when {
                st.loading || st.saving -> FilesLoadingIndicator()
                bmp == null -> Unit
                else -> {
                    androidx.compose.foundation.Image(
                        bitmap = remember(bmp) { bmp.asImageBitmap() }, contentDescription = null, contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.colorMatrix(ColorMatrix(st.colorMatrix)), modifier = Modifier.fillMaxSize().padding(8.dp),
                    )
                    if (tab == Tab.Crop) CropOverlay(bmp.width.toFloat() / bmp.height, st.crop, st.aspect.ratio, vm::setCrop, Modifier.fillMaxSize().padding(8.dp))
                }
            }
        }

        Column(Modifier.fillMaxWidth().background(colors.bgApp).navigationBarsPadding().padding(bottom = 8.dp)) {
            Column(Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    Tab.Crop -> {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CropAspect.entries.forEach { a ->
                                ControlChip(FilesIcons.Crop, stringResource(aspectLabel(a)), { vm.setAspect(a) }, selected = st.aspect == a)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilesIconButton(FilesIcons.RotateLeft, stringResource(R.string.crop_rotate_left), { vm.rotate(false) })
                            FilesIconButton(FilesIcons.RotateRight, stringResource(R.string.crop_rotate_right), { vm.rotate(true) })
                            FilesIconButton(FilesIcons.Flip, stringResource(R.string.crop_flip), vm::flip)
                            Box(Modifier.weight(1f))
                            Text(stringResource(R.string.crop_done), Modifier.clip(CircleShape).background(colors.surfaceHigh).clickable(role = Role.Button, onClick = vm::applyCrop).padding(horizontal = 16.dp, vertical = 8.dp), color = colors.textPrimary, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Tab.Adjust -> Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        SliderRow(stringResource(R.string.edit_brightness), st.brightness, vm::setBrightness)
                        SliderRow(stringResource(R.string.edit_contrast), st.contrast, vm::setContrast)
                        SliderRow(stringResource(R.string.edit_saturation), st.saturation, vm::setSaturation)
                    }
                    Tab.Filters -> {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val bitmap = st.bitmap

                            if (bitmap != null) {
                                EditFilter.entries.forEach { filter ->
                                    FilterPreviewItem(
                                        bitmap = bitmap.asImageBitmap(),
                                        name = stringResource(filterLabel(filter)),
                                        selected = st.filter == filter,
                                        colorMatrix = vm.getFilterColorMatrix(filter),
                                        onClick = { vm.setFilter(filter) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(
                    Triple(Tab.Crop, R.string.edit_tab_crop, FilesIcons.Crop),
                    Triple(Tab.Adjust, R.string.edit_tab_adjust, FilesIcons.Tune),
                    Triple(Tab.Filters, R.string.edit_tab_filters, FilesIcons.Filter),
                ).forEach { (t, label, icon) ->
                    EditTab(icon, stringResource(label), tab == t, Role.Tab, { tab = t }, Modifier.weight(1f))
                }
                EditTab(FilesIcons.Undo, stringResource(R.string.edit_reset), false, Role.Button, vm::reset, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EditTab(icon: Int, label: String, selected: Boolean, role: Role, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = FilesTheme.colors
    val tint = if (selected) colors.brand else colors.textSecondary
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).clickable(role = role, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        com.cyberav3s.core.designsystem.icon.FilesIcon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun SliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
            Text("${(value * 100).toInt()}", color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
        }
        FilesSlider(value, onChange, description = label)
    }
}

private fun aspectLabel(a: CropAspect) = when (a) {
    CropAspect.Free -> R.string.crop_free
    CropAspect.Square -> R.string.crop_1_1
    CropAspect.R4x3 -> R.string.crop_4_3
    CropAspect.R16x9 -> R.string.crop_16_9
    CropAspect.R3x4 -> R.string.crop_3_4
}

private fun filterLabel(f: EditFilter) = when (f) {
    EditFilter.Original -> R.string.filter_original
    EditFilter.Vivid -> R.string.filter_vivid
    EditFilter.Mono -> R.string.filter_mono
    EditFilter.Warm -> R.string.filter_warm
    EditFilter.Cool -> R.string.filter_cool
    EditFilter.Fade -> R.string.filter_fade
}

@Composable
private fun CropOverlay(imgAspect: Float, crop: NCrop, ratio: Float?, onChange: (NCrop) -> Unit, modifier: Modifier) {
    val handle = with(LocalDensity.current) { 28.dp.toPx() }
    BoxWithConstraints(modifier) {
        val cw = with(LocalDensity.current) { maxWidth.toPx() }; val ch = with(LocalDensity.current) { maxHeight.toPx() }
        val dispW = if (cw / ch > imgAspect) ch * imgAspect else cw
        val dispH = if (cw / ch > imgAspect) ch else cw / imgAspect
        val left = (cw - dispW) / 2f; val top = (ch - dispH) / 2f
        var current by remember { mutableStateOf(crop) }
        current = crop
        val mode = remember { IntArray(1) { -1 } }

        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxSize().pointerInput(imgAspect, ratio, dispW, dispH) {
                detectDragGestures(
                    onDragStart = { o ->
                        val c = current
                        val xs = listOf(left + c.l * dispW, left + c.r * dispW); val ys = listOf(top + c.t * dispH, top + c.b * dispH)
                        val corners = listOf(Offset(xs[0], ys[0]), Offset(xs[1], ys[0]), Offset(xs[0], ys[1]), Offset(xs[1], ys[1]))
                        val near = corners.indexOfFirst { hypot(it.x - o.x, it.y - o.y) < handle * 1.4f }
                        mode[0] = if (near >= 0) near else if (o.x in xs[0]..xs[1] && o.y in ys[0]..ys[1]) 4 else -1
                    },
                ) { change, drag ->
                    change.consume()
                    val dx = drag.x / dispW; val dy = drag.y / dispH
                    val c = current
                    val next = when (mode[0]) {
                        4 -> {
                            val w = c.r - c.l; val h = c.b - c.t
                            val l = (c.l + dx).coerceIn(0f, 1f - w); val t = (c.t + dy).coerceIn(0f, 1f - h)
                            NCrop(l, t, l + w, t + h)
                        }
                        in 0..3 -> resizeCorner(c, mode[0], dx, dy, ratio, imgAspect)
                        else -> c
                    }
                    current = next; onChange(next)
                }
            },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val l = left + current.l * dispW; val t = top + current.t * dispH; val r = left + current.r * dispW; val b = top + current.b * dispH
                val dim = Color.Black.copy(alpha = 0.55f)
                drawRect(dim, Offset(left, top), Size(dispW, t - top)); drawRect(dim, Offset(left, b), Size(dispW, top + dispH - b))
                drawRect(dim, Offset(left, t), Size(l - left, b - t)); drawRect(dim, Offset(r, t), Size(left + dispW - r, b - t))
                drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2f))
                val grid = Color.White.copy(alpha = 0.35f)
                for (i in 1..2) {
                    drawLine(grid, Offset(l + (r - l) * i / 3f, t), Offset(l + (r - l) * i / 3f, b), 1f)
                    drawLine(grid, Offset(l, t + (b - t) * i / 3f), Offset(r, t + (b - t) * i / 3f), 1f)
                }
                listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { drawCircle(Color.White, 8.dp.toPx(), it) }
            }
        }
    }
}

private const val MIN_CROP = 0.1f

internal fun resizeCorner(c: NCrop, corner: Int, dx: Float, dy: Float, ratio: Float?, imgAspect: Float): NCrop {
    var l = c.l; var t = c.t; var r = c.r; var b = c.b
    when (corner) { 0 -> { l += dx; t += dy }; 1 -> { r += dx; t += dy }; 2 -> { l += dx; b += dy }; 3 -> { r += dx; b += dy } }
    l = l.coerceIn(0f, r - MIN_CROP); r = r.coerceIn(l + MIN_CROP, 1f); t = t.coerceIn(0f, b - MIN_CROP); b = b.coerceIn(t + MIN_CROP, 1f)
    if (ratio != null) {
        val h = (r - l) * imgAspect / ratio
        if (corner < 2) {
            t = b - h
            if (t < 0f) { t = 0f; val w = (b - t) * ratio / imgAspect; if (corner == 0) l = r - w else r = l + w }
        } else {
            b = t + h
            if (b > 1f) { b = 1f; val w = (b - t) * ratio / imgAspect; if (corner == 2) l = r - w else r = l + w }
        }
    }
    return NCrop(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
}


@Composable
private fun FilterPreviewItem(
    bitmap: androidx.compose.ui.graphics.ImageBitmap,
    name: String,
    selected: Boolean,
    colorMatrix: FloatArray,
    onClick: () -> Unit,
) {
    val colors = FilesTheme.colors
    val outer = RoundedCornerShape(14.dp)
    val inner = RoundedCornerShape(11.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(68.dp).clip(outer).clickable(role = Role.RadioButton, onClick = onClick),
    ) {
        Box(
            Modifier.size(68.dp).clip(outer)
                .border(2.dp, if (selected) colors.brand else Color.Transparent, outer)
                .padding(4.dp),
        ) {
            androidx.compose.foundation.Image(
                bitmap = bitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                colorFilter = ColorFilter.colorMatrix(ColorMatrix(colorMatrix)),
                modifier = Modifier.fillMaxSize().clip(inner),
            )
        }
        Text(
            text = name,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}
