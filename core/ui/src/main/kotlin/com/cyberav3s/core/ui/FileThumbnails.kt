package com.cyberav3s.core.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.graphics.drawable.toBitmap
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.Options
import coil3.size.Dimension
import com.cyberav3s.core.model.FileKind
import java.io.File

data class FileThumb(val path: String, val kind: FileKind, val modified: Long)

class FileThumbKeyer : Keyer<FileThumb> {
    override fun key(data: FileThumb, options: Options): String = "thumb:${data.path}:${data.modified}"
}

class FileThumbFetcher(private val context: Context, private val data: FileThumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val w = (options.size.width as? Dimension.Pixels)?.px ?: 256
        val h = (options.size.height as? Dimension.Pixels)?.px ?: 256
        val edge = maxOf(w, h).coerceIn(64, 1024)
        val file = File(data.path)
        val bmp = when (data.kind) {
            FileKind.Video -> videoFrame(file, edge)
            FileKind.Audio -> albumArt(file, edge)
            FileKind.Apk -> apkIcon(file, edge)
            FileKind.Document -> if (file.extension.equals("pdf", true)) pdfPage(file, edge) else null
            FileKind.Image -> ImageFiles.decode(file, edge)
            else -> null
        } ?: error("No thumbnail")
        return ImageFetchResult(bmp.asImage(), true, DataSource.DISK)
    }

    private fun videoFrame(file: File, edge: Int): Bitmap? = MediaMetadataRetriever().run {
        try {
            setDataSource(file.path)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                getScaledFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, edge, edge)
                    ?: getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, edge, edge)
            } else {
                getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: getFrameAtTime(0)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { release() }
        }
    }

    private fun albumArt(file: File, edge: Int): Bitmap? = MediaMetadataRetriever().run {
        try {
            setDataSource(file.path)
            val bytes = embeddedPicture ?: return@run null
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, b)
            var s = 1
            while (maxOf(b.outWidth, b.outHeight) / (s * 2) >= edge) s *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })
        } catch (_: Exception) {
            null
        } finally {
            runCatching { release() }
        }
    }

    private fun apkIcon(file: File, edge: Int): Bitmap? {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(file.path, 0)?.applicationInfo ?: return null
        info.sourceDir = file.path
        info.publicSourceDir = file.path
        return runCatching { info.loadIcon(pm).toBitmap(edge, edge) }.getOrNull()
    }

    private fun pdfPage(file: File, edge: Int): Bitmap? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                if (r.pageCount == 0) return@use null
                r.openPage(0).use { page ->
                    val f = edge.toFloat() / maxOf(page.width, page.height)
                    val bmp = Bitmap.createBitmap((page.width * f).toInt().coerceAtLeast(1), (page.height * f).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()

    class Factory(private val context: Context) : Fetcher.Factory<FileThumb> {
        override fun create(data: FileThumb, options: Options, imageLoader: ImageLoader): Fetcher = FileThumbFetcher(context.applicationContext, data, options)
    }
}

private val ThumbDocs = setOf("pdf")

fun thumbnailFor(item: com.cyberav3s.core.model.FileItem): Any? {
    if (item.isDirectory || !item.path.startsWith("/")) return null
    val ext = item.name.substringAfterLast('.', "").lowercase()
    return when (item.kind) {
        FileKind.Image -> when {
            ext in ImageFiles.raw || ext in ImageFiles.heif || ext in ImageFiles.exotic -> FileThumb(item.path, item.kind, item.modifiedMillis)
            item.hasImagePreview() -> File(item.path)
            else -> null
        }
        FileKind.Video, FileKind.Audio, FileKind.Apk -> FileThumb(item.path, item.kind, item.modifiedMillis)
        FileKind.Document -> if (ext in ThumbDocs) FileThumb(item.path, item.kind, item.modifiedMillis) else null
        else -> null
    }
}
