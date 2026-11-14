package com.cyberav3s.core.network.client

import com.cyberav3s.core.network.NetworkServer
import com.cyberav3s.core.network.Protocol
import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.RemoteException
import com.cyberav3s.core.network.RemoteFileSystem
import com.cyberav3s.core.network.ServerCredentials
import com.cyberav3s.core.network.copyStream
import com.cyberav3s.core.network.nameOf
import com.cyberav3s.core.network.normalizePath
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.TimeUnit
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink

class WebDavFileSystem internal constructor(
    private val server: NetworkServer,
    private val credentials: ServerCredentials?,
    private val baseUrlOverride: HttpUrl?,
) : RemoteFileSystem {
    constructor(server: NetworkServer, credentials: ServerCredentials?) : this(server, credentials, null)

    private var client: OkHttpClient? = null
    private val origin: HttpUrl = baseUrlOverride ?: HttpUrl.Builder()
        .scheme(if (server.protocol == Protocol.WebDavs) "https" else "http").host(server.host).port(server.port).build()

    override val isConnected: Boolean get() = client != null

    override fun connect() {
        val auth = if (server.username.isNotBlank()) Credentials.basic(server.username, credentials?.password.orEmpty(), Charsets.UTF_8) else null
        client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(false)
            .addInterceptor { chain -> chain.proceed(auth?.let { chain.request().newBuilder().header("Authorization", it).build() } ?: chain.request()) }
            .build()
        try {
            propfind(server.rootPath, depth = 0).close()
        } catch (e: Exception) {
            client = null; throw e
        }
    }

    private fun http() = client ?: throw RemoteException.Failed("Not connected")

    internal fun url(path: String): HttpUrl {
        val b = origin.newBuilder().encodedPath("/")
        normalizePath(path).split('/').filter { it.isNotEmpty() }.forEach { b.addPathSegment(it) }
        return b.build()
    }

    private fun execute(request: Request, path: String): Response {
        val response = try { http().newCall(request).execute() } catch (e: Exception) { throw mapNetwork(e) }
        if (response.isSuccessful || response.code == 207) return response
        response.close()
        throw when (response.code) {
            401 -> RemoteException.AuthFailed()
            403 -> RemoteException.PermissionDenied()
            404 -> RemoteException.NotFound(path)
            405, 409 -> if (request.method == "MKCOL") RemoteException.AlreadyExists(path) else RemoteException.Failed("HTTP ${response.code}")
            412 -> RemoteException.AlreadyExists(path)
            in 300..399 -> RemoteException.Failed("Server redirected to ${response.header("Location")} – use that address instead")
            else -> RemoteException.Failed("HTTP ${response.code} ${response.message}")
        }
    }

    private fun propfind(path: String, depth: Int): Response {
        val body = PROPFIND_BODY.toRequestBody("application/xml; charset=utf-8".toMediaType())
        val url = url(path).let { if (depth == 1 && path != "/") it.newBuilder().addPathSegment("").build() else it }
        return execute(Request.Builder().url(url).method("PROPFIND", body).header("Depth", depth.toString()).build(), path)
    }

    override fun list(path: String): List<RemoteEntry> = propfind(path, 1).use { r ->
        val self = normalizePath(path)
        WebDavXml.parseMultistatus(r.body?.byteStream() ?: throw RemoteException.Failed("Empty response"))
            .filter { normalizePath(it.path) != self }
    }

    override fun stat(path: String): RemoteEntry? = try {
        propfind(path, 0).use { r -> WebDavXml.parseMultistatus(r.body!!.byteStream()).firstOrNull()?.copy(name = nameOf(path), path = normalizePath(path)) }
    } catch (e: RemoteException.NotFound) { null }

    override fun mkdir(path: String) {
        execute(Request.Builder().url(url(path)).method("MKCOL", null).build(), path).close()
    }

    override fun rename(from: String, to: String) {
        execute(
            Request.Builder().url(url(from)).method("MOVE", null).header("Destination", url(to).toString()).header("Overwrite", "F").build(),
            from,
        ).close()
    }

    override fun delete(path: String, isDirectory: Boolean) {
        execute(Request.Builder().url(url(path)).delete().build(), path).close()
    }

    override fun download(path: String, out: OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit) {
        execute(Request.Builder().url(url(path)).get().build(), path).use { r ->
            val body = r.body ?: throw RemoteException.Failed("Empty response")
            try { copyStream(body.byteStream(), out, onBytes, checkCancelled) } catch (e: Exception) { throw mapNetwork(e) }
        }
    }

    override fun upload(input: InputStream, size: Long, path: String, onBytes: (Long) -> Unit, checkCancelled: () -> Unit) {
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = size
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) { copyStream(input, sink.outputStream(), onBytes, checkCancelled) }
        }
        execute(Request.Builder().url(url(path)).put(body).build(), path).close()
    }

    override fun close() {
        client?.let { it.dispatcher.executorService.shutdown(); it.connectionPool.evictAll() }
        client = null
    }

    private companion object {
        const val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
    }
}
