package com.cyberav3s.feature.scanner.impl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.feature.scanner.api.SCAN_PICKED_FOLDER_KEY
import com.cyberav3s.feature.scanner.api.ScannerRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ScanStep { Camera, Adjust, Save }
enum class ScanFormat(val ext: String) { Pdf("pdf"), Jpg("jpg"), Png("png") }

data class ScannerUiState(
    val step: ScanStep = ScanStep.Camera,
    val detected: Quad? = null,
    val steady: Float = 0f,
    val autoCapture: Boolean = true,
    val torch: Boolean = false,
    val busy: Boolean = false,
    val source: Bitmap? = null,
    val quad: Quad? = null,
    val detectedQuad: Quad? = null,
    val preview: Bitmap? = null,
    val filter: ScanFilter = ScanFilter.Auto,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val pages: List<Bitmap> = emptyList(),
    val fileName: String = "Scan ${LocalDate.now()}",
    val format: ScanFormat = ScanFormat.Pdf,
    val folder: String = "",
)

sealed interface ScannerEvent {
    data class Saved(val path: String) : ScannerEvent
    data object Failed : ScannerEvent
    data object CaptureFailed : ScannerEvent
}

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val defaultFolder = handle.toRoute<ScannerRoute>().folder
        ?: File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Scans").absolutePath
    private val _state = MutableStateFlow(ScannerUiState(folder = defaultFolder))
    val state: StateFlow<ScannerUiState> = _state.asStateFlow()
    private val _events = Channel<ScannerEvent>(Channel.BUFFERED)
    val events: Flow<ScannerEvent> = _events.receiveAsFlow()
    private var previewJob: Job? = null
    private var steadySince = 0L

    init {
        viewModelScope.launch(Dispatchers.Default) { ScanProcessor.init() }
        viewModelScope.launch {
            handle.getStateFlow<String?>(SCAN_PICKED_FOLDER_KEY, null).collect { picked ->
                if (picked != null) { handle[SCAN_PICKED_FOLDER_KEY] = null; _state.update { it.copy(folder = picked) } }
            }
        }
    }

    fun onFrame(quad: Quad?, now: Long): Boolean {
        val prev = _state.value.detected
        val stable = quad != null && prev != null && quad.closeTo(prev, diagonal = 1.414f, tolerance = 0.025f)
        if (!stable) steadySince = now
        val progress = if (quad == null) 0f else ((now - steadySince) / STEADY_MS.toFloat()).coerceIn(0f, 1f)
        _state.update { it.copy(detected = quad, steady = progress) }
        return quad != null && progress >= 1f && _state.value.autoCapture && !_state.value.busy && _state.value.step == ScanStep.Camera
    }

    fun toggleAuto() = _state.update { it.copy(autoCapture = !it.autoCapture) }
    fun toggleTorch() = _state.update { it.copy(torch = !it.torch) }
    fun setBusy(b: Boolean) = _state.update { it.copy(busy = b) }

    fun onCaptured(raw: Bitmap) {
        steadySince = System.currentTimeMillis()
        viewModelScope.launch {
            val (src, quad) = withContext(Dispatchers.Default) {
                val src = ScanProcessor.fit(raw, MAX_SOURCE)
                src to ScanProcessor.detect(src)
            }
            openAdjust(src, quad)
        }
    }

    fun onCaptureFailed() { _state.update { it.copy(busy = false) }; _events.trySend(ScannerEvent.CaptureFailed) }

    fun onPicked(uri: Uri) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { decode(uri) }.getOrNull() }
            if (loaded == null) { onCaptureFailed(); return@launch }
            val quad = withContext(Dispatchers.Default) { ScanProcessor.detect(loaded) }
            openAdjust(loaded, quad)
        }
    }

    private fun openAdjust(src: Bitmap, detected: Quad?) {
        val full = Quad.full(src.width, src.height)
        _state.update {
            it.copy(step = ScanStep.Adjust, busy = false, source = src, quad = detected ?: full.inset(src.width, src.height), detectedQuad = detected,
                brightness = 0f, contrast = 1f)
        }
        refreshPreview()
    }

    fun moveCorner(index: Int, p: Pt) {
        val s = _state.value; val src = s.source ?: return; val q = s.quad ?: return
        val next = q.with(index, p).clampedTo(src.width, src.height)
        if (next.isConvex && next.area > src.width * src.height * 0.01f) _state.update { it.copy(quad = next) }
    }

    fun toggleCrop() = _state.update { s ->
        val src = s.source ?: return@update s
        val full = Quad.full(src.width, src.height)
        s.copy(quad = if (s.quad == full) (s.detectedQuad ?: full.inset(src.width, src.height)) else full)
    }

    fun rotate() {
        val s = _state.value; val src = s.source ?: return
        viewModelScope.launch {
            val rotated = withContext(Dispatchers.Default) { ScanProcessor.rotateClockwise(src) }
            _state.update {
                it.copy(source = rotated, quad = it.quad?.rotatedClockwise(src.height), detectedQuad = it.detectedQuad?.rotatedClockwise(src.height))
            }
            refreshPreview()
        }
    }

    fun setFilter(f: ScanFilter) { _state.update { it.copy(filter = f) }; refreshPreview() }
    fun setTune(brightness: Float, contrast: Float) { _state.update { it.copy(brightness = brightness, contrast = contrast) }; refreshPreview() }

    private fun refreshPreview() {
        val s = _state.value; val src = s.source ?: return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val p = withContext(Dispatchers.Default) {
                ScanProcessor.adjust(ScanProcessor.filter(ScanProcessor.fit(src, PREVIEW_SIDE), s.filter), s.brightness, s.contrast)
            }
            _state.update { it.copy(preview = p) }
        }
    }

    fun next() {
        val s = _state.value; val src = s.source ?: return; val q = s.quad ?: return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val page = withContext(Dispatchers.Default) {
                ScanProcessor.adjust(ScanProcessor.filter(ScanProcessor.warp(src, q), s.filter), s.brightness, s.contrast)
            }
            _state.update { it.copy(busy = false, step = ScanStep.Save, pages = it.pages + page) }
        }
    }

    fun addPage() = _state.update { it.copy(step = ScanStep.Camera, source = null, preview = null, quad = null, detectedQuad = null, detected = null, steady = 0f) }
    fun removePage(i: Int) = _state.update { s -> s.copy(pages = s.pages.filterIndexed { j, _ -> j != i }).let { if (it.pages.isEmpty()) it.copy(step = ScanStep.Camera) else it } }
    fun setName(n: String) = _state.update { it.copy(fileName = n) }
    fun setFormat(f: ScanFormat) = _state.update { it.copy(format = f) }

    fun save() {
        val s = _state.value
        if (s.pages.isEmpty()) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { runCatching { write(s) }.getOrNull() }
            _state.update { it.copy(busy = false) }
            _events.trySend(if (path != null) ScannerEvent.Saved(path) else ScannerEvent.Failed)
        }
    }

    fun back(): Boolean {
        val s = _state.value
        return when (s.step) {
            ScanStep.Save -> { if (s.source != null) _state.update { it.copy(step = ScanStep.Adjust, pages = it.pages.dropLast(1)) } else return false; true }
            ScanStep.Adjust -> { _state.update { it.copy(step = if (it.pages.isEmpty()) ScanStep.Camera else ScanStep.Save, source = null, preview = null) }; true }
            ScanStep.Camera -> if (s.pages.isNotEmpty()) { _state.update { it.copy(step = ScanStep.Save) }; true } else false
        }
    }

    private fun write(s: ScannerUiState): String {
        val dir = File(s.folder).apply { mkdirs() }
        val base = s.fileName.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "").trim().ifEmpty { "Scan" }
        fun unique(name: String, ext: String): File {
            var f = File(dir, "$name.$ext"); var n = 1
            while (f.exists()) f = File(dir, "$name ($n).$ext").also { n++ }
            return f
        }
        val written = when (s.format) {
            ScanFormat.Pdf -> {
                val out = unique(base, "pdf")
                val doc = PdfDocument()
                try {
                    s.pages.forEachIndexed { i, page ->
                        val w = 595; val h = (595f * page.height / page.width).roundToInt().coerceAtLeast(1)
                        val p = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                        p.canvas.drawBitmap(page, null, android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
                        doc.finishPage(p)
                    }
                    out.outputStream().use(doc::writeTo)
                } finally { doc.close() }
                listOf(out)
            }
            else -> s.pages.mapIndexed { i, page ->
                val out = unique(if (s.pages.size == 1) base else "$base ${i + 1}", s.format.ext)
                out.outputStream().use { page.compress(if (s.format == ScanFormat.Png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }
                out
            }
        }
        MediaScannerConnection.scanFile(context, written.map { it.absolutePath }.toTypedArray(), null, null)
        return written.first().absolutePath
    }

    private fun decode(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SOURCE) sample *= 2
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val degrees = resolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        val upright = if (degrees == 0) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
        return ScanProcessor.fit(upright, MAX_SOURCE)
    }

    companion object {
        const val STEADY_MS = 1200L
        const val MAX_SOURCE = 3000
        const val PREVIEW_SIDE = 1400
    }
}

private fun Quad.inset(w: Int, h: Int): Quad {
    val dx = w * 0.08f; val dy = h * 0.08f
    return Quad(Pt(dx, dy), Pt(w - dx, dy), Pt(w - dx, h - dy), Pt(dx, h - dy))
}
