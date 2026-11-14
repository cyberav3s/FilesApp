package com.cyberav3s.feature.svg.impl

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.media.MediaScannerConnection
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.caverock.androidsvg.SVG
import com.cyberav3s.core.docs.InvalidSvgException
import com.cyberav3s.core.docs.Languages
import com.cyberav3s.core.docs.Span
import com.cyberav3s.core.docs.SvgDocument
import com.cyberav3s.core.docs.SvgInfo
import com.cyberav3s.core.docs.SyntaxHighlighter
import com.cyberav3s.feature.svg.api.SvgRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SvgTab { Preview, Code }
enum class SvgBackground { Transparent, Dark, Light, Custom }
enum class ExportFormat(val ext: String, val compress: Bitmap.CompressFormat, val alpha: Boolean) {
    Png("png", Bitmap.CompressFormat.PNG, true),
    Jpg("jpg", Bitmap.CompressFormat.JPEG, false),
    @Suppress("DEPRECATION") WebP("webp", Bitmap.CompressFormat.WEBP, true),
}

sealed interface SvgContent {
    data object Loading : SvgContent
    data class Invalid(val message: String, val source: String) : SvgContent
    data class Ready(val info: SvgInfo, val sanitized: String, val source: String, val sizeBytes: Long) : SvgContent
}

sealed interface SvgSheet { data object Background : SvgSheet; data object Export : SvgSheet; data object Details : SvgSheet; data object Wallpaper : SvgSheet }

data class SvgUiState(
    val name: String = "",
    val path: String = "",
    val content: SvgContent = SvgContent.Loading,
    val tab: SvgTab = SvgTab.Preview,
    val background: SvgBackground = SvgBackground.Transparent,
    val customColor: Long = 0xFF2563EB,
    val sheet: SvgSheet? = null,
    val scriptWarning: Boolean = false,
    val playing: Boolean = true,
    val speed: Float = 1f,
    val busy: Boolean = false,
)

sealed interface SvgEvent { data class Saved(val path: String) : SvgEvent; data object WallpaperSet : SvgEvent; data object Failed : SvgEvent }

@HiltViewModel
class SvgViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val file = File(savedStateHandle.toRoute<SvgRoute>().path)
    private val _state = MutableStateFlow(SvgUiState(name = file.name, path = file.absolutePath))
    val state: StateFlow<SvgUiState> = _state.asStateFlow()
    private val _events = Channel<SvgEvent>(Channel.BUFFERED)
    val events: Flow<SvgEvent> = _events.receiveAsFlow()

    var codeLines: List<Pair<String, List<Span>>>? = null; private set

    init {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                val text = runCatching {
                    when {
                        file.length() > MAX_BYTES -> null
                        file.extension.equals("svgz", true) -> java.util.zip.GZIPInputStream(file.inputStream()).bufferedReader().use { r ->
                            val sb = StringBuilder(); val buf = CharArray(8192)
                            while (true) { val n = r.read(buf); if (n < 0) break; sb.appendRange(buf, 0, n); if (sb.length > MAX_BYTES * 4) return@runCatching null }
                            sb.toString()
                        }
                        else -> file.readText()
                    }
                }.getOrNull()
                    ?: return@withContext SvgContent.Invalid("File too large or unreadable", "")
                try {
                    val doc = SvgDocument.parse(text)
                    val sanitized = runCatching { doc.sanitized() }.getOrElse { text }
                    SvgContent.Ready(doc.info, sanitized, text, file.length())
                } catch (e: InvalidSvgException) {
                    SvgContent.Invalid(e.message.orEmpty(), text)
                } catch (e: Exception) {
                    SvgContent.Invalid(e.message ?: "Couldn't read this SVG", text)
                } catch (e: StackOverflowError) {
                    SvgContent.Invalid("SVG is nested too deeply", text)
                }
            }
            _state.update { it.copy(content = content, scriptWarning = (content as? SvgContent.Ready)?.info?.hasScripts == true) }
        }
    }

    fun setTab(t: SvgTab) {
        if (t == SvgTab.Code && codeLines == null) {
            val src = when (val c = _state.value.content) { is SvgContent.Ready -> c.source; is SvgContent.Invalid -> c.source; else -> "" }
            val lines = src.lines()
            val spans = runCatching { SyntaxHighlighter.highlight(lines, Languages.all.firstOrNull { "svg" in it.extensions }) }.getOrNull()
            codeLines = lines.mapIndexed { i, l -> l to spans?.getOrNull(i).orEmpty() }
        }
        _state.update { it.copy(tab = t) }
    }

    fun show(sheet: SvgSheet?) = _state.update { it.copy(sheet = sheet) }
    fun setBackground(bg: SvgBackground, color: Long? = null) = _state.update { it.copy(background = bg, customColor = color ?: it.customColor) }
    fun acceptScripts() = _state.update { it.copy(scriptWarning = false) }
    fun togglePlay() = _state.update { it.copy(playing = !it.playing) }
    fun cycleSpeed() = _state.update { it.copy(speed = SPEEDS[(SPEEDS.indexOf(it.speed) + 1) % SPEEDS.size]) }

    fun export(format: ExportFormat, longSide: Int, keepTransparent: Boolean) {
        val ready = _state.value.content as? SvgContent.Ready ?: return
        _state.update { it.copy(sheet = null, busy = true) }
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching {
                    val (w, h) = size(ready.info, longSide)
                    val bmp = render(ready, w, h, if (keepTransparent && format.alpha) null else backgroundArgb())
                    val target = unique(file.parentFile ?: context.filesDir, file.nameWithoutExtension + ".${format.ext}")
                    target.outputStream().use { bmp.compress(format.compress, if (format == ExportFormat.Png) 100 else 92, it) }
                    bmp.recycle()
                    MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
                    target.absolutePath
                }.getOrNull()
            }
            _state.update { it.copy(busy = false) }
            _events.trySend(if (out != null) SvgEvent.Saved(out) else SvgEvent.Failed)
        }
    }

    fun setWallpaper(which: Int) {
        val ready = _state.value.content as? SvgContent.Ready ?: return
        _state.update { it.copy(sheet = null, busy = true) }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val dm = context.resources.displayMetrics
                    val canvasBmp = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
                    Canvas(canvasBmp).apply {
                        drawColor(backgroundArgb() ?: 0xFF060606.toInt())
                        val (w, h) = size(ready.info, (dm.widthPixels * 0.6f).roundToInt())
                        val left = (dm.widthPixels - w) / 2f; val top = (dm.heightPixels - h) / 2f
                        SVG.getFromString(ready.sanitized).renderToCanvas(this, RectF(left, top, left + w, top + h))
                    }
                    WallpaperManager.getInstance(context).setBitmap(canvasBmp, null, true, which)
                    canvasBmp.recycle()
                }.isSuccess
            }
            _state.update { it.copy(busy = false) }
            _events.trySend(if (ok) SvgEvent.WallpaperSet else SvgEvent.Failed)
        }
    }

    fun backgroundArgb(): Int? = when (_state.value.background) {
        SvgBackground.Transparent -> null
        SvgBackground.Dark -> 0xFF0A0A0A.toInt()
        SvgBackground.Light -> 0xFFFFFFFF.toInt()
        SvgBackground.Custom -> _state.value.customColor.toInt()
    }

    private fun render(ready: SvgContent.Ready, w: Int, h: Int, bg: Int?): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (bg != null) canvas.drawColor(bg)
        SVG.getFromString(ready.sanitized).renderToCanvas(canvas, RectF(0f, 0f, w.toFloat(), h.toFloat()))
        return bmp
    }

    private fun size(info: SvgInfo, longSide: Int): Pair<Int, Int> {
        val a = info.aspect.coerceIn(0.05f, 20f)
        return if (a >= 1f) longSide to (longSide / a).roundToInt().coerceAtLeast(1) else (longSide * a).roundToInt().coerceAtLeast(1) to longSide
    }

    private fun unique(dir: File, name: String): File {
        var c = File(dir, name); if (!c.exists()) return c
        val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.')
        var n = 1; while (true) { c = File(dir, "$base ($n).$ext"); if (!c.exists()) return c; n++ }
    }

    companion object {
        private const val MAX_BYTES = 8L * 1024 * 1024
        val SPEEDS = listOf(1f, 1.5f, 2f, 0.5f)
    }
}
