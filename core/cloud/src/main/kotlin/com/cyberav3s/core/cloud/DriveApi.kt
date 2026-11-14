package com.cyberav3s.core.cloud

import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink

class DriveApi(
    private val token: suspend () -> String,
    private val onUnauthorized: suspend (String) -> Unit,
    private val base: HttpUrl = "https://www.googleapis.com/".toHttpUrl(),
) {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable internal data class ShortcutDto(val targetId: String? = null, val targetMimeType: String? = null, val targetResourceKey: String? = null)
    @Serializable internal data class CapabilitiesDto(val canDownload: Boolean = true)
    @Serializable internal data class FileDto(
        val id: String, val name: String = "", val mimeType: String = "", val size: String? = null,
        val modifiedTime: String? = null, val thumbnailLink: String? = null,
        val resourceKey: String? = null, val shortcutDetails: ShortcutDto? = null,
        val capabilities: CapabilitiesDto? = null, val exportLinks: Map<String, String>? = null,
    )
    @Serializable internal data class FileListDto(val files: List<FileDto> = emptyList(), val nextPageToken: String? = null)
    @Serializable internal data class UserDto(val displayName: String? = null, val emailAddress: String? = null)
    @Serializable internal data class QuotaDto(val limit: String? = null, val usage: String? = null)
    @Serializable internal data class AboutDto(val user: UserDto? = null, val storageQuota: QuotaDto? = null)

    suspend fun list(folderId: String): List<DriveItem> {
        val q = if (folderId == DriveRoots.SHARED_WITH_ME) "sharedWithMe = true and trashed = false"
        else "'${folderId.replace("'", "\\'")}' in parents and trashed = false"
        val out = ArrayList<DriveItem>(); var page: String? = null
        do {
            val url = base.newBuilder().addPathSegments("drive/v3/files")
                .addQueryParameter("q", q)
                .addQueryParameter("fields", "nextPageToken,files($FILE_FIELDS,shortcutDetails)")
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter("orderBy", "folder,name_natural")
                .addQueryParameter("supportsAllDrives", "true").addQueryParameter("includeItemsFromAllDrives", "true")
                .apply { page?.let { addQueryParameter("pageToken", it) } }.build()
            val dto = call { Request.Builder().url(url).get() }.use { json.decodeFromString(FileListDto.serializer(), it.body!!.string()) }
            dto.files.mapTo(out) { f -> if (f.mimeType == DriveItem.SHORTCUT_MIME) resolveShortcut(f) else f.toItem() }
            page = dto.nextPageToken
        } while (page != null)
        return out
    }

    /** Shortcuts point at another file; list them as that file (under the shortcut's name) so they open and download. */
    private suspend fun resolveShortcut(f: FileDto): DriveItem {
        val target = f.shortcutDetails?.targetId ?: return f.toItem()
        return try {
            get(target, f.shortcutDetails?.targetResourceKey).copy(name = f.name)
        } catch (e: DriveException) {
            if (e is DriveException.Offline) throw e
            f.toItem()
        }
    }

    suspend fun get(id: String, resourceKey: String? = null): DriveItem {
        val url = base.newBuilder().addPathSegments("drive/v3/files").addPathSegment(id)
            .addQueryParameter("fields", FILE_FIELDS).addQueryParameter("supportsAllDrives", "true").build()
        return call { Request.Builder().url(url).get().withResourceKey(id, resourceKey) }.use { json.decodeFromString(FileDto.serializer(), it.body!!.string()).toItem() }
    }

    suspend fun quota(): DriveQuota = call { Request.Builder().url(base.newBuilder().addPathSegments("drive/v3/about").addQueryParameter("fields", "storageQuota").build()).get() }
        .use { r -> json.decodeFromString(AboutDto.serializer(), r.body!!.string()).storageQuota.let { DriveQuota(it?.usage?.toLongOrNull() ?: 0, it?.limit?.toLongOrNull()) } }

    suspend fun download(item: DriveItem, out: OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit) {
        if (item.isUnsupportedGoogleType) throw DriveException.CantDownload(item.googleTypeLabel ?: "Google")
        if (!item.canDownload) throw DriveException.DownloadBlocked()
        val export = item.export
        val url = if (export != null) {
            // exportLinks also work above the 10 MB limit of the export endpoint.
            item.exportLinks[export.exportMime]?.toHttpUrlOrNull()
                ?: base.newBuilder().addPathSegments("drive/v3/files").addPathSegment(item.id).addPathSegment("export").addQueryParameter("mimeType", export.exportMime).build()
        } else {
            base.newBuilder().addPathSegments("drive/v3/files").addPathSegment(item.id).addQueryParameter("alt", "media").addQueryParameter("supportsAllDrives", "true").build()
        }
        val response = try {
            call { Request.Builder().url(url).get().withResourceKey(item.id, item.resourceKey) }
        } catch (e: DriveException.AbuseFlagged) {
            // The user explicitly chose to download it; Google requires the acknowledgement flag.
            call { Request.Builder().url(url.newBuilder().addQueryParameter("acknowledgeAbuse", "true").build()).get().withResourceKey(item.id, item.resourceKey) }
        }
        response.use { r -> copy(r.body!!.byteStream(), out, onBytes, checkCancelled) }
    }

    private fun Request.Builder.withResourceKey(id: String, key: String?): Request.Builder =
        if (key.isNullOrBlank()) this else header("X-Goog-Drive-Resource-Keys", "$id/$key")

    suspend fun upload(parentId: String, name: String, mime: String, size: Long, input: InputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): DriveItem {
        val meta = buildJsonObject { put("name", name); putJsonArray("parents") { add(JsonPrimitive(parentId)) } }.toString()
        val start = base.newBuilder().addPathSegments("upload/drive/v3/files").addQueryParameter("uploadType", "resumable")
            .addQueryParameter("supportsAllDrives", "true").addQueryParameter("fields", "id,name,mimeType,size,modifiedTime").build()
        val session = call {
            Request.Builder().url(start).post(meta.toRequestBody(JSON)).header("X-Upload-Content-Type", mime)
                .apply { if (size >= 0) header("X-Upload-Content-Length", size.toString()) }
        }.use { it.header("Location") } ?: throw DriveException.Failed("No upload session")
        val body = object : RequestBody() {
            override fun contentType() = mime.toMediaType()
            override fun contentLength() = size
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) { copy(input, sink.outputStream(), onBytes, checkCancelled) }
        }
        return call(retryAuth = false) { Request.Builder().url(session).put(body) }.use { json.decodeFromString(FileDto.serializer(), it.body!!.string()).toItem() }
    }

    suspend fun createFolder(parentId: String, name: String): DriveItem {
        val meta = buildJsonObject { put("name", name); put("mimeType", DriveItem.FOLDER_MIME); putJsonArray("parents") { add(JsonPrimitive(parentId)) } }.toString()
        val url = base.newBuilder().addPathSegments("drive/v3/files").addQueryParameter("supportsAllDrives", "true").addQueryParameter("fields", "id,name,mimeType,modifiedTime").build()
        return call { Request.Builder().url(url).post(meta.toRequestBody(JSON)) }.use { json.decodeFromString(FileDto.serializer(), it.body!!.string()).toItem() }
    }

    suspend fun rename(id: String, name: String) = patch(id, buildJsonObject { put("name", name) }.toString())

    suspend fun trash(id: String) = patch(id, buildJsonObject { put("trashed", true) }.toString())

    private suspend fun patch(id: String, body: String) {
        val url = base.newBuilder().addPathSegments("drive/v3/files").addPathSegment(id).addQueryParameter("supportsAllDrives", "true").build()
        call { Request.Builder().url(url).patch(body.toRequestBody(JSON)) }.close()
    }

    private suspend fun call(retryAuth: Boolean = true, build: () -> Request.Builder): Response {
        var t = token()
        var r = execute(build().header("Authorization", "Bearer $t").build())
        if (r.code == 401 && retryAuth) {
            r.close(); onUnauthorized(t); t = token()
            r = execute(build().header("Authorization", "Bearer $t").build())
        }
        if (r.isSuccessful) return r
        val text = runCatching { r.body?.string() }.getOrNull().orEmpty()
        r.close()
        throw when {
            r.code == 401 -> DriveException.NotConnected()
            r.code == 404 -> DriveException.NotFound()
            r.code == 403 && "storageQuotaExceeded" in text -> DriveException.QuotaExceeded()
            r.code == 403 && ("rateLimitExceeded" in text || "userRateLimitExceeded" in text) -> DriveException.RateLimited()
            r.code == 403 && "cannotDownloadAbusiveFile" in text -> DriveException.AbuseFlagged()
            r.code == 403 && ("cannotDownloadFile" in text || "downloadRestricted" in text || "cannotCopyFile" in text) -> DriveException.DownloadBlocked()
            r.code == 403 && "fileNotDownloadable" in text -> DriveException.CantDownload("Google")
            r.code == 403 && "exportSizeLimitExceeded" in text -> DriveException.Failed("This Google file is too large to export")
            r.code == 429 -> DriveException.RateLimited()
            r.code == 403 -> DriveException.PermissionDenied()
            else -> DriveException.Failed("Drive error ${r.code}")
        }
    }

    private fun execute(request: Request): Response = try {
        http.newCall(request).execute()
    } catch (e: UnknownHostException) { throw DriveException.Offline(e) } catch (e: java.net.ConnectException) { throw DriveException.Offline(e) } catch (e: SocketTimeoutException) {
        throw DriveException.Offline(e)
    } catch (e: java.io.IOException) { throw if (e is DriveException) e else DriveException.Failed(e.message ?: "Network error", e) }

    private fun FileDto.toItem() = DriveItem(
        id, name, mimeType, size?.toLongOrNull() ?: 0L,
        modifiedTime?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L, thumbnailLink,
        canDownload = capabilities?.canDownload ?: true,
        resourceKey = resourceKey,
        exportLinks = exportLinks.orEmpty(),
    )

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        const val FILE_FIELDS = "id,name,mimeType,size,modifiedTime,thumbnailLink,resourceKey,capabilities/canDownload,exportLinks"
        fun copy(input: InputStream, out: OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit) {
            val buf = ByteArray(128 * 1024); var total = 0L
            while (true) { checkCancelled(); val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); total += n; onBytes(total) }
        }
    }
}
