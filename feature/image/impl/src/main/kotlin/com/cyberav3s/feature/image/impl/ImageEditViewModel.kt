package com.cyberav3s.feature.image.impl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaScannerConnection
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.feature.image.api.ImageEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CropAspect(val ratio: Float?) { Free(null), Square(1f), R4x3(4f / 3f), R16x9(16f / 9f), R3x4(3f / 4f) }

data class NCrop(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val isFull get() = l <= 0.001f && t <= 0.001f && r >= 0.999f && b >= 0.999f
}

data class EditUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val bitmap: Bitmap? = null,
    val brightness: Float = 0.5f,
    val contrast: Float = 0.5f,
    val saturation: Float = 0.5f,
    val filter: EditFilter = EditFilter.Original,
    val aspect: CropAspect = CropAspect.Free,
    val crop: NCrop = NCrop(),
    val saving: Boolean = false,
) {
    val colorMatrix: FloatArray get() = ColorMath.build(brightness, contrast, saturation, filter)
}

@HiltViewModel
class ImageEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : ViewModel() {

    private val path = savedStateHandle.toRoute<ImageEditRoute>().path
    private val _state = MutableStateFlow(EditUiState())
    val state: StateFlow<EditUiState> = _state.asStateFlow()

    init { viewModelScope.launch { load() } }

    private suspend fun load() {
        val bmp = withContext(io) { runCatching { decode() }.getOrNull() }
        _state.update { if (bmp == null) it.copy(loading = false, failed = true) else it.copy(loading = false, bitmap = bmp) }
    }

    private fun decode(): Bitmap {
        val ext = File(path).extension.lowercase()
        if (ext in com.cyberav3s.core.ui.ImageFiles.raw || ext in com.cyberav3s.core.ui.ImageFiles.heif) {
            return com.cyberav3s.core.ui.ImageFiles.decode(File(path), MAX_SIDE) ?: error("decode")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(path, it) }
        if (bounds.outWidth <= 0) return com.cyberav3s.core.ui.ImageFiles.decode(File(path), MAX_SIDE) ?: error("decode")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
        val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("decode")
        val m = Matrix()
        when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        return if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }

    fun setBrightness(v: Float) = _state.update { it.copy(brightness = v) }
    fun setContrast(v: Float) = _state.update { it.copy(contrast = v) }
    fun setSaturation(v: Float) = _state.update { it.copy(saturation = v) }
    fun setFilter(f: EditFilter) = _state.update { it.copy(filter = f) }
    fun setCrop(c: NCrop) = _state.update { it.copy(crop = c) }

    fun setAspect(a: CropAspect) = _state.update { st ->
        val bmp = st.bitmap ?: return@update st
        val ratio = a.ratio ?: return@update st.copy(aspect = a)
        val imgAspect = bmp.width.toFloat() / bmp.height
        val (w, h) = if (ratio >= imgAspect) 1f to imgAspect / ratio else ratio / imgAspect to 1f
        st.copy(aspect = a, crop = NCrop((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2))
    }

    fun getFilterColorMatrix(filter: EditFilter): FloatArray {
        val st = _state.value
        return ColorMath.build(
            st.brightness,
            st.contrast,
            st.saturation,
            filter = filter,
        )
    }

    fun rotate(clockwise: Boolean) = transform { it.postRotate(if (clockwise) 90f else -90f) }
    fun flip() = transform { it.postScale(-1f, 1f) }

    private fun transform(block: (Matrix) -> Unit) = _state.update { st ->
        val bmp = st.bitmap ?: return@update st
        val m = Matrix().also(block)
        st.copy(bitmap = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true), crop = NCrop(), aspect = CropAspect.Free)
    }

    fun applyCrop() = _state.update { st -> st.bitmap?.let { st.copy(bitmap = cropped(it, st.crop), crop = NCrop()) } ?: st }

    private fun cropped(b: Bitmap, c: NCrop): Bitmap {
        if (c.isFull) return b
        val x = (c.l * b.width).toInt().coerceIn(0, b.width - 1); val y = (c.t * b.height).toInt().coerceIn(0, b.height - 1)
        val w = ((c.r - c.l) * b.width).toInt().coerceIn(1, b.width - x); val h = ((c.b - c.t) * b.height).toInt().coerceIn(1, b.height - y)
        return Bitmap.createBitmap(b, x, y, w, h)
    }

    fun reset() { _state.value = EditUiState(); viewModelScope.launch { load() } }

    fun save(onDone: (String?) -> Unit) {
        val st = _state.value; val src = st.bitmap ?: return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val name = withContext(io) {
                runCatching {
                    val base = cropped(src, st.crop)
                    val out = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
                    Canvas(out).drawBitmap(base, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(st.colorMatrix)) })
                    val original = File(path)
                    var target = File(original.parentFile, original.nameWithoutExtension + "_edited.jpg")
                    var n = 1
                    while (target.exists()) target = File(original.parentFile, "${original.nameWithoutExtension}_edited_${n++}.jpg")
                    target.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                    MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("image/jpeg"), null)
                    target.name
                }.getOrNull()
            }
            _state.update { it.copy(saving = false) }
            onDone(name)
        }
    }

    private companion object { const val MAX_SIDE = 2048 }
}
