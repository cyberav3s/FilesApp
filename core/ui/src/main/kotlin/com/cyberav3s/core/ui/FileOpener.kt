package com.cyberav3s.core.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileTypes
import java.io.File

private const val MAIN_ACTIVITY_CLASS = "com.cyberav3s.app.MainActivity"

fun Context.openFileExternally(item: FileItem): Boolean {
    val file = File(item.path)
    val mime = mimeOf(item.name)
    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    val selfComponent = ComponentName(packageName, MAIN_ACTIVITY_CLASS)
    @Suppress("DEPRECATION")
    val others = packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        .filter { it.activityInfo.packageName != packageName }
    if (others.isEmpty()) return false
    val resolved = intent.resolveActivity(packageManager)
    if (resolved == selfComponent || resolved?.packageName == packageName) {
        val target = others.first().activityInfo
        intent.setClassName(target.packageName, target.name)
    }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

private fun Context.uriFor(path: String) = FileProvider.getUriForFile(this, "$packageName.fileprovider", File(path))

private val EXTRA_MIME_TYPES = mapOf(
    "torrent" to "application/x-bittorrent",
    "magnet" to "application/x-magnet",
    "dds" to "image/vnd.ms-dds", "exr" to "image/x-exr", "fts" to "image/fits", "fits" to "image/fits", "fit" to "image/fits", "hdr" to "image/vnd.radiance", "xbm" to "image/x-xbitmap",
    "heic" to "image/heic", "heif" to "image/heif", "avif" to "image/avif", "jxl" to "image/jxl", "jp2" to "image/jp2",
    "psd" to "image/vnd.adobe.photoshop", "xcf" to "image/x-xcf", "eps" to "application/postscript", "ai" to "application/postscript",
    "dng" to "image/x-adobe-dng", "cr2" to "image/x-canon-cr2", "cr3" to "image/x-canon-cr3", "nef" to "image/x-nikon-nef",
    "arw" to "image/x-sony-arw", "raw" to "image/x-raw",
    "mkv" to "video/x-matroska", "wmv" to "video/x-ms-wmv", "asf" to "video/x-ms-asf", "rm" to "application/vnd.rn-realmedia",
    "rmvb" to "application/vnd.rn-realmedia-vbr", "vob" to "video/dvd", "ogv" to "video/ogg", "m2ts" to "video/mp2t", "mts" to "video/mp2t",
    "dv" to "video/x-dv", "mxf" to "application/mxf", "f4v" to "video/mp4", "3g2" to "video/3gpp2",
    "opus" to "audio/opus", "oga" to "audio/ogg", "wma" to "audio/x-ms-wma", "aiff" to "audio/x-aiff", "aif" to "audio/x-aiff",
    "ape" to "audio/x-ape", "dsf" to "audio/x-dsf", "dff" to "audio/x-dff", "caf" to "audio/x-caf", "mka" to "audio/x-matroska",
    "ac3" to "audio/ac3", "dts" to "audio/vnd.dts", "amr" to "audio/amr", "3ga" to "audio/3gpp",
    "epub" to "application/epub+zip", "mobi" to "application/x-mobipocket-ebook", "azw" to "application/vnd.amazon.ebook",
    "azw3" to "application/vnd.amazon.mobi8-ebook", "djvu" to "image/vnd.djvu", "xps" to "application/vnd.ms-xpsdocument",
    "pages" to "application/vnd.apple.pages", "numbers" to "application/vnd.apple.numbers", "key" to "application/vnd.apple.keynote",
    "7z" to "application/x-7z-compressed", "rar" to "application/vnd.rar", "zst" to "application/zstd", "xz" to "application/x-xz",
    "lz4" to "application/x-lz4", "dmg" to "application/x-apple-diskimage", "cab" to "application/vnd.ms-cab-compressed",
    "ttf" to "font/ttf", "otf" to "font/otf", "woff" to "font/woff", "woff2" to "font/woff2",
    "sqlite" to "application/vnd.sqlite3", "db" to "application/vnd.sqlite3", "apks" to "application/octet-stream",
    "srt" to "application/x-subrip", "vtt" to "text/vtt", "ass" to "text/x-ssa", "ssa" to "text/x-ssa",
    "m3u8" to "application/vnd.apple.mpegurl", "ics" to "text/calendar", "eml" to "message/rfc822", "msg" to "application/vnd.ms-outlook",
    "stl" to "model/stl", "obj" to "model/obj", "gltf" to "model/gltf+json", "glb" to "model/gltf-binary", "dwg" to "image/vnd.dwg", "dxf" to "image/vnd.dxf",
)

private fun mimeOf(name: String): String {
    val ext = FileTypes.extensionOf(name)
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: EXTRA_MIME_TYPES[ext] ?: "*/*"
}

fun isTorrent(name: String): Boolean = FileTypes.extensionOf(name) == "torrent"

fun Context.openTorrentStoreSearch() {
    val market = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=torrent&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val web = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/search?q=torrent&c=apps")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { startActivity(market) } catch (_: ActivityNotFoundException) { runCatching { startActivity(web) } }
}

fun Context.openWithChooser(item: FileItem): Boolean {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uriFor(item.path), mimeOf(item.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val self = arrayOf(ComponentName(packageName, MAIN_ACTIVITY_CLASS))
    return try {
        val chooser = Intent.createChooser(view, getString(R.string.open_with_chooser_title))
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, self)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) { false }
}

fun Context.shareFiles(paths: List<String>): Boolean {
    val files = paths.map(::File).filter { it.isFile }
    if (files.isEmpty()) return false
    val uris = ArrayList(files.map { uriFor(it.path) })
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).setType(mimeOf(files.first().name)).putExtra(Intent.EXTRA_STREAM, uris.first())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        startActivity(Intent.createChooser(intent, getString(R.string.share_chooser_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) { false }
}
