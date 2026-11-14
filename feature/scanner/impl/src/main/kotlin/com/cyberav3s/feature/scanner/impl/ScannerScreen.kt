package com.cyberav3s.feature.scanner.impl

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.cyberav3s.core.designsystem.component.FilesBottomSheet
import com.cyberav3s.core.designsystem.component.FilesHero
import com.cyberav3s.core.designsystem.component.FilesIconButton
import com.cyberav3s.core.designsystem.component.FilesPrimaryButton
import com.cyberav3s.core.designsystem.component.FilesSecondaryButton
import com.cyberav3s.core.designsystem.component.FilesSlider
import com.cyberav3s.core.designsystem.component.FilesSwitch
import com.cyberav3s.core.designsystem.component.FilesTextField
import com.cyberav3s.core.designsystem.component.FilesTopBar
import com.cyberav3s.core.designsystem.component.SheetTitle
import com.cyberav3s.core.designsystem.icon.FilesIcon
import com.cyberav3s.core.designsystem.icon.FilesIcons
import com.cyberav3s.core.designsystem.theme.FilesTheme
import com.cyberav3s.feature.scanner.api.ScannerRoute
import java.util.concurrent.Executors
import kotlin.math.min
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat

fun NavGraphBuilder.scannerScreen(onBack: () -> Unit, onPickFolder: () -> Unit, onSaved: (path: String) -> Unit) {
    composable<ScannerRoute> {
        val vm: ScannerViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        val context = LocalContext.current
        LaunchedEffect(vm) {
            vm.events.collect { e ->
                when (e) {
                    is ScannerEvent.Saved -> { com.cyberav3s.core.designsystem.component.FilesMessages.show(context, context.getString(R.string.scan_saved, e.path.substringAfterLast('/'))); onSaved(e.path) }
                    ScannerEvent.Failed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.scan_save_failed)
                    ScannerEvent.CaptureFailed -> com.cyberav3s.core.designsystem.component.FilesMessages.show(context, R.string.scan_capture_failed)
                }
            }
        }
        BackHandler { if (!vm.back()) onBack() }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::onPicked) }
        val pickImage = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Box(Modifier.fillMaxSize().background(Color(0xFF060606))) {
            when (state.step) {
                ScanStep.Camera -> CameraStage(state, vm, onClose = { if (!vm.back()) onBack() }, onPickImage = pickImage)
                ScanStep.Adjust -> AdjustStage(state, vm) { vm.back() }
                ScanStep.Save -> SaveStage(state, vm, onBack = { vm.back() }, onPickFolder = onPickFolder)
            }
        }
    }
}

@Composable
private fun CameraStage(state: ScannerUiState, vm: ScannerViewModel, onClose: () -> Unit, onPickImage: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }
    if (!granted) {
        Column(Modifier.fillMaxSize()) {
            FilesTopBar("", onClose, stringResource(R.string.scan_close), navigationIcon = FilesIcons.Close)
            Column(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(horizontal = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.weight(1f))
                FilesHero(FilesIcons.Scan, stringResource(R.string.scan_camera_title), stringResource(R.string.scan_camera_body))
                Spacer(Modifier.weight(1f))
                if (asked) FilesPrimaryButton(stringResource(R.string.scan_allow_camera), { permission.launch(Manifest.permission.CAMERA) })
                Spacer(Modifier.height(12.dp))
                FilesSecondaryButton(stringResource(R.string.scan_pick_photo), onPickImage)
                Spacer(Modifier.height(40.dp))
            }
        }
        return
    }
    CameraPreview(state, vm, onClose, onPickImage)
}

@Composable
private fun CameraPreview(state: ScannerUiState, vm: ScannerViewModel, onClose: () -> Unit, onPickImage: () -> Unit) {
    val context = LocalContext.current
    val colors = FilesTheme.colors
    val lifecycleOwner = LocalLifecycleOwner.current
    var settings by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var frameAspect by remember { mutableFloatStateOf(3f / 4f) }
    val ratio = remember { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build() }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val capture = remember { ImageCapture.Builder().setResolutionSelector(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    val workers = remember { Executors.newSingleThreadExecutor() to Executors.newSingleThreadExecutor() }
    val currentVm by rememberUpdatedState(vm)

    fun shoot() {
        if (currentVm.state.value.busy) return
        currentVm.setBusy(true)
        capture.takePicture(workers.second, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val raw = runCatching { image.toBitmap() }.getOrNull()
                val degrees = image.imageInfo.rotationDegrees
                image.close()
                if (raw == null) { currentVm.onCaptureFailed(); return }
                val upright = if (degrees == 0) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
                currentVm.onCaptured(upright)
            }
            override fun onError(exception: ImageCaptureException) = currentVm.onCaptureFailed()
        })
    }

    DisposableEffect(lifecycleOwner) {
        val preview = Preview.Builder().setResolutionSelector(ratio).build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder().setResolutionSelector(ratio).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(workers.first) { image ->
            val result = runCatching { analyze(image) }.getOrNull()
            image.close()
            if (result != null) {
                frameAspect = result.second
                if (currentVm.onFrame(result.first, System.currentTimeMillis())) ContextCompat.getMainExecutor(context).execute { shoot() }
            }
        }
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis)
            }.onFailure { currentVm.onCaptureFailed() }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            analysis.clearAnalyzer()
            runCatching { future.get().unbindAll() }
        }
    }
    DisposableEffect(Unit) { onDispose { workers.first.shutdown(); workers.second.shutdown() } }
    LaunchedEffect(state.torch, camera) { camera?.cameraControl?.enableTorch(state.torch) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(top = 36.dp, start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilesIconButton(FilesIcons.Close, stringResource(R.string.scan_close), onClose, tint = Color.White)
            Spacer(Modifier.weight(1f))
            if (state.pages.isNotEmpty()) Text(stringResource(R.string.scan_page_n, state.pages.size + 1), color = Color.White, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            FilesIconButton(FilesIcons.Tune, stringResource(R.string.scan_settings), { settings = true }, tint = Color.White)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val q = state.detected ?: return@Canvas
                val boxAspect = size.width / size.height
                val (w, h) = if (frameAspect > boxAspect) size.width to size.width / frameAspect else size.height * frameAspect to size.height
                val ox = (size.width - w) / 2f; val oy = (size.height - h) / 2f
                val pts = q.points.map { Offset(ox + it.x * w, oy + it.y * h) }
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(path, colors.brand.copy(alpha = 0.18f))
                drawPath(path, colors.brand, style = Stroke(width = 3.dp.toPx()))
            }
        }
        Text(
            stringResource(
                when {
                    state.busy -> R.string.scan_processing
                    state.detected == null -> R.string.scan_looking
                    state.autoCapture -> R.string.scan_hold_steady
                    else -> R.string.scan_detected
                },
            ),
            Modifier.fillMaxWidth().padding(bottom = 24.dp), color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 32.dp, vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                FilesIconButton(FilesIcons.Image, stringResource(R.string.scan_pick_photo), onPickImage, tint = Color.White)
            }
            val shutterLabel = stringResource(R.string.scan_shutter)
            Box(
                Modifier.size(76.dp).clip(CircleShape).background(Color.White).border(4.dp, colors.brand, CircleShape)
                    .clickable(enabled = !state.busy, role = Role.Button, onClick = ::shoot)
                    .semantics { contentDescription = shutterLabel },
                contentAlignment = Alignment.Center,
            ) {
                if (state.autoCapture && state.steady > 0f) Canvas(Modifier.size(68.dp)) {
                    drawArc(colors.brand, -90f, 360f * state.steady, useCenter = false, style = Stroke(width = 4.dp.toPx()))
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    stringResource(if (state.autoCapture) R.string.scan_auto else R.string.scan_manual),
                    Modifier.clip(CircleShape).clickable(role = Role.Switch, onClick = vm::toggleAuto).padding(horizontal = 12.dp, vertical = 8.dp),
                    color = if (state.autoCapture) Color.White else Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
    if (settings) FilesBottomSheet({ settings = false }) {
        SheetTitle(stringResource(R.string.scan_settings))
        ToggleLine(stringResource(R.string.scan_flash), state.torch, vm::toggleTorch)
        ToggleLine(stringResource(R.string.scan_auto_capture), state.autoCapture, vm::toggleAuto)
        Spacer(Modifier.height(8.dp))
    }
}

private fun analyze(image: ImageProxy): Pair<Quad?, Float> {
    val plane = image.planes[0]
    val w = image.width; val h = image.height
    val buf = plane.buffer.apply { rewind() }
    val mat = Mat(h, w, CvType.CV_8UC1)
    val row = ByteArray(w)
    for (y in 0 until h) { buf.position(y * plane.rowStride); buf.get(row, 0, w); mat.put(y, 0, row) }
    when (image.imageInfo.rotationDegrees) {
        90 -> Core.rotate(mat, mat, Core.ROTATE_90_CLOCKWISE)
        180 -> Core.rotate(mat, mat, Core.ROTATE_180)
        270 -> Core.rotate(mat, mat, Core.ROTATE_90_COUNTERCLOCKWISE)
    }
    val uw = mat.cols(); val uh = mat.rows()
    val quad = ScanProcessor.detectGray(mat)?.scaled(1f / uw, 1f / uh)
    mat.release()
    return quad to uw.toFloat() / uh
}

@Composable
private fun ToggleLine(text: String, checked: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Switch, onClick = onToggle), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = FilesTheme.colors.textPrimary)
        FilesSwitch(checked, { onToggle() })
    }
}

@Composable
internal fun AdjustStage(state: ScannerUiState, vm: ScannerViewModel?, onBack: () -> Unit) {
    val colors = FilesTheme.colors
    var tune by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(stringResource(R.string.scan_adjust), onBack, stringResource(R.string.scan_back))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
            val src = state.source
            val img = state.preview ?: src
            if (src != null && img != null) {
                val density = LocalDensity.current
                val boxW = with(density) { maxWidth.toPx() }; val boxH = with(density) { maxHeight.toPx() }
                val scale = min(boxW / src.width, boxH / src.height)
                val dw = src.width * scale; val dh = src.height * scale
                val bitmap = remember(img) { img.asImageBitmap() }
                Box(Modifier.size(with(density) { dw.toDp() }, with(density) { dh.toDp() })) {
                    Image(bitmap, stringResource(R.string.scan_page_preview), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    CornerOverlay(state.quad, scale) { i, p -> vm?.moveCorner(i, p) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            listOf(ScanFilter.Original to R.string.scan_f_original, ScanFilter.Auto to R.string.scan_f_auto, ScanFilter.BlackWhite to R.string.scan_f_bw, ScanFilter.Grayscale to R.string.scan_f_gray)
                .forEach { (f, label) -> Chip(stringResource(label), state.filter == f) { vm?.setFilter(f) } }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
            FilesIconButton(FilesIcons.RotateRight, stringResource(R.string.scan_rotate), { vm?.rotate() })
            FilesIconButton(FilesIcons.Crop, stringResource(R.string.scan_crop), { vm?.toggleCrop() })
            FilesIconButton(FilesIcons.Tune, stringResource(R.string.scan_tune), { tune = true })
        }
        FilesPrimaryButton(stringResource(R.string.scan_next), { vm?.next() }, Modifier.navigationBarsPadding().padding(20.dp), enabled = !state.busy && state.quad != null)
    }
    if (tune) FilesBottomSheet({ tune = false }) {
        SheetTitle(stringResource(R.string.scan_tune))
        Text(stringResource(R.string.scan_brightness), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        FilesSlider((state.brightness + 0.5f), { vm?.setTune(it - 0.5f, state.contrast) }, Modifier.padding(vertical = 12.dp))
        Text(stringResource(R.string.scan_contrast), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
        FilesSlider((state.contrast - 0.5f) / 1.5f, { vm?.setTune(state.brightness, 0.5f + it * 1.5f) }, Modifier.padding(vertical = 12.dp))
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CornerOverlay(quad: Quad?, scale: Float, onMove: (Int, Pt) -> Unit) {
    val colors = FilesTheme.colors
    val q by rememberUpdatedState(quad)
    var active by remember { mutableIntStateOf(-1) }
    Canvas(
        Modifier.fillMaxSize().pointerInput(scale) {
            val grab = 40.dp.toPx()
            detectDragGestures(
                onDragStart = { pos ->
                    active = q?.points?.withIndex()?.minByOrNull { (_, p) -> Offset(p.x * scale, p.y * scale).minus(pos).getDistance() }
                        ?.takeIf { (_, p) -> Offset(p.x * scale, p.y * scale).minus(pos).getDistance() <= grab }?.index ?: -1
                },
                onDragEnd = { active = -1 }, onDragCancel = { active = -1 },
            ) { change, drag ->
                val cur = q ?: return@detectDragGestures
                if (active < 0) return@detectDragGestures
                change.consume()
                val p = cur.points[active]
                onMove(active, Pt(p.x + drag.x / scale, p.y + drag.y / scale))
            }
        },
    ) {
        val cur = q ?: return@Canvas
        val pts = cur.points.map { Offset(it.x * scale, it.y * scale) }
        val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
        drawPath(path, colors.brand, style = Stroke(width = 2.dp.toPx()))
        pts.forEachIndexed { i, o ->
            drawCircle(Color.White, radius = (if (i == active) 13 else 10).dp.toPx(), center = o)
            drawCircle(colors.brand, radius = (if (i == active) 10 else 8).dp.toPx(), center = o)
        }
    }
}

@Composable
internal fun SaveStage(state: ScannerUiState, vm: ScannerViewModel?, onBack: () -> Unit, onPickFolder: () -> Unit) {
    val colors = FilesTheme.colors
    Column(Modifier.fillMaxSize().background(colors.bgApp)) {
        FilesTopBar(stringResource(R.string.scan_save_title), onBack, stringResource(R.string.scan_back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
                state.pages.forEachIndexed { i, page ->
                    val img = remember(page) { page.asImageBitmap() }
                    Box {
                        Image(img, stringResource(R.string.scan_page_n, i + 1), Modifier.height(150.dp).width(150.dp * page.width / page.height).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit)
                        if (state.pages.size > 1) Box(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))
                                .clickable(role = Role.Button) { vm?.removePage(i) },
                            contentAlignment = Alignment.Center,
                        ) { FilesIcon(FilesIcons.Close, stringResource(R.string.scan_remove_page), Modifier.size(14.dp), tint = Color.White) }
                    }
                }
            }
            Text(stringResource(R.string.scan_file_name), Modifier.padding(top = 8.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
            var name by remember { mutableStateOf(TextFieldValue(state.fileName)) }
            FilesTextField(name, { name = it; vm?.setName(it.text) })
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScanFormat.entries.forEach { f -> Chip(f.ext.uppercase(), state.format == f) { vm?.setFormat(f) } }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface).clickable(onClick = onPickFolder).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIcon(FilesIcons.Folder, null, Modifier.size(22.dp), tint = colors.textPrimary)
                Spacer(Modifier.width(14.dp))
                Text(folderLabel(state.folder), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1)
                FilesIcon(FilesIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.textTertiary)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface).clickable(role = Role.Button) { vm?.addPage() }.padding(16.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                FilesIcon(FilesIcons.Add, null, Modifier.size(20.dp), tint = colors.textPrimary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.scan_add_page), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
            }
        }
        val label = when (state.format) { ScanFormat.Pdf -> R.string.scan_save_pdf; ScanFormat.Jpg -> R.string.scan_save_jpg; ScanFormat.Png -> R.string.scan_save_png }
        FilesPrimaryButton(stringResource(label), { vm?.save() }, Modifier.navigationBarsPadding().padding(20.dp), enabled = !state.busy && state.pages.isNotEmpty())
    }
}

private fun folderLabel(path: String): String {
    val root = runCatching { Environment.getExternalStorageDirectory().absolutePath }.getOrDefault("/storage/emulated/0")
    return path.removePrefix(root).trim('/').split('/').filter(String::isNotEmpty).joinToString(" / ").ifEmpty { "/" }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = FilesTheme.colors
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) colors.surfaceHigh else colors.chip)
            .border(1.dp, if (selected) colors.brand else colors.border, RoundedCornerShape(8.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = colors.textPrimary,
    )
}
