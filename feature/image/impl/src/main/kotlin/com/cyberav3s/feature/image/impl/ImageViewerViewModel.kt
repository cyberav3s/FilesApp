package com.cyberav3s.feature.image.impl

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import com.cyberav3s.core.model.comparator
import android.app.WallpaperManager
import android.content.Context
import android.graphics.BitmapFactory
import android.location.Geocoder
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.data.repository.FileRepository
import com.cyberav3s.core.data.repository.TrashRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.feature.image.api.ImageViewerRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImageDetails(
    val name: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val takenMillis: Long,
    val camera: String?,
    val location: String?,
    val folder: String,
)

enum class WallpaperTarget { Home, Lock, Both }

data class ViewerState(val images: List<FileItem> = emptyList(), val startPath: String = "", val loaded: Boolean = false)

@OptIn(FlowPreview::class)
@HiltViewModel
class ImageViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val files: FileRepository,
    private val trash: TrashRepository,
    private val media: com.cyberav3s.core.data.repository.MediaRepository,
    private val userData: UserDataRepository,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<ImageViewerRoute>()
    private val startPath = route.path
    private val dir = File(startPath).parent.orEmpty()

    val state: StateFlow<ViewerState> = (
        if (route.allImages) {
            combine(media.observeCategory(com.cyberav3s.core.model.FileCategory.Images), userData.userData.map { it.defaultSort }.distinctUntilChanged()) { list, sort ->
                list.filter { it.path == startPath || it.isViewerImage() }.sortedWith(sort.comparator(foldersFirst = false))
            }
        } else {
            files.observeChanges(dir).debounce(300).onStart { emit(Unit) }
                .map { runCatching { files.listDirectory(dir, SortOrder(), showHidden = false) }.getOrDefault(emptyList()).filter { it.path == startPath || it.isViewerImage() } }
        }
    ).map { list -> ViewerState(list, startPath, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ViewerState(startPath = startPath))

    suspend fun retentionDays(): Int = userData.userData.first().trashRetentionDays

    fun delete(path: String, onDone: () -> Unit) { viewModelScope.launch { trash.trash(listOf(path)); onDone() } }

    suspend fun details(item: FileItem): ImageDetails = withContext(io) {
        val dims = runCatching { com.cyberav3s.core.ui.ImageFiles.size(File(item.path)) }.getOrNull() ?: (0 to 0)
        var taken = item.modifiedMillis; var camera: String? = null; var location: String? = null
        runCatching {
            val exif = ExifInterface(item.path)
            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let { s ->
                runCatching { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(s)?.time }.getOrNull()?.let { taken = it }
            }
            val model = exif.getAttribute(ExifInterface.TAG_MODEL)
            val f = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0).takeIf { it > 0 }?.let { "f/%.1f".format(it).replace(".0", ".0") }
            val t = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0).takeIf { it > 0 }?.let { if (it < 1) "1/${Math.round(1 / it)}s" else "${it}s" }
            val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { "ISO $it" }
            camera = listOfNotNull(model, f, t, iso).joinToString(" · ").ifEmpty { null }
            exif.latLong?.let { ll ->
                location = runCatching {
                    @Suppress("DEPRECATION")
                    Geocoder(context, Locale.getDefault()).getFromLocation(ll[0], ll[1], 1)?.firstOrNull()
                        ?.let { a -> listOfNotNull(a.locality ?: a.subAdminArea, a.adminArea).joinToString(", ").ifEmpty { null } }
                }.getOrNull() ?: "%.4f, %.4f".format(ll[0], ll[1])
            }
        }
        ImageDetails(item.name, item.sizeBytes, dims.first, dims.second, taken, camera, location, File(item.path).parent.orEmpty())
    }

    suspend fun setWallpaper(path: String, target: WallpaperTarget): Boolean = withContext(io) {
        runCatching {
            val metrics = context.resources.displayMetrics
            val max = maxOf(metrics.widthPixels, metrics.heightPixels) * 2
            val bmp = com.cyberav3s.core.ui.ImageFiles.decode(File(path), max) ?: error("decode")
            val flags = when (target) {
                WallpaperTarget.Home -> WallpaperManager.FLAG_SYSTEM
                WallpaperTarget.Lock -> WallpaperManager.FLAG_LOCK
                WallpaperTarget.Both -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
            }
            WallpaperManager.getInstance(context).setBitmap(bmp, null, true, flags)
            true
        }.getOrDefault(false)
    }
}

private fun FileItem.isViewerImage(): Boolean =
    kind == FileKind.Image && com.cyberav3s.core.model.FileTypes.extensionOf(name) in com.cyberav3s.core.model.FileTypes.viewableImage
