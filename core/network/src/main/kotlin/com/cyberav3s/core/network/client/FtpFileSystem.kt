package com.cyberav3s.core.network.client

import com.cyberav3s.core.network.NetworkServer
import com.cyberav3s.core.network.Protocol
import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.RemoteException
import com.cyberav3s.core.network.RemoteFileSystem
import com.cyberav3s.core.network.ServerCredentials
import com.cyberav3s.core.network.childPath
import com.cyberav3s.core.network.copyStream
import com.cyberav3s.core.network.nameOf
import com.cyberav3s.core.network.parentPath
import java.io.InputStream
import java.io.OutputStream
import java.time.Duration
import javax.net.ssl.HttpsURLConnection
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import org.apache.commons.net.util.TrustManagerUtils

class FtpFileSystem(private val server: NetworkServer, private val credentials: ServerCredentials?) : RemoteFileSystem {
    private var ftp: FTPClient? = null
    private var mlsdSupported = true

    override val isConnected: Boolean get() = ftp?.isConnected == true

    override fun connect() {
        val tls = server.protocol == Protocol.Ftps
        val c = if (tls) FTPSClient("TLS", false).apply {
            trustManager = TrustManagerUtils.getValidateServerCertificateTrustManager()
            hostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
            setEndpointCheckingEnabled(true)
        } else FTPClient()
        c.connectTimeout = 15_000
        c.setDefaultTimeout(30_000)
        c.controlEncoding = "UTF-8"
        c.setControlKeepAliveTimeout(Duration.ofSeconds(60))
        try {
            c.connect(server.host, server.port)
            if (!FTPReply.isPositiveCompletion(c.replyCode)) throw RemoteException.Unreachable()
            c.soTimeout = 30_000
            val anonymous = server.username.isBlank()
            val ok = c.login(if (anonymous) "anonymous" else server.username, if (anonymous) "anonymous@" else credentials?.password.orEmpty())
            if (!ok) throw RemoteException.AuthFailed()
            if (c is FTPSClient) { c.execPBSZ(0); c.execPROT("P") }
            c.enterLocalPassiveMode()
            c.setFileType(FTP.BINARY_FILE_TYPE)
            ftp = c
        } catch (e: Exception) {
            runCatching { c.disconnect() }
            throw mapNetwork(e)
        }
    }

    private fun ftp() = ftp ?: throw RemoteException.Failed("Not connected")

    override fun list(path: String): List<RemoteEntry> = guard {
        val files: Array<FTPFile> = if (mlsdSupported) {
            runCatching { ftp().mlistDir(path) }.getOrNull()?.takeIf { FTPReply.isPositiveCompletion(ftp().replyCode) }
                ?: run { mlsdSupported = false; ftp().listFiles(path) }
        } else ftp().listFiles(path)
        if (!FTPReply.isPositiveCompletion(ftp().replyCode)) throw replyError(path)
        files.filter { it.name != "." && it.name != ".." && it.name != null }.map { f ->
            RemoteEntry(f.name.substringAfterLast('/'), childPath(path, f.name.substringAfterLast('/')), f.isDirectory, f.size.coerceAtLeast(0), f.timestamp?.timeInMillis ?: 0L)
        }
    }

    override fun stat(path: String): RemoteEntry? = guard {
        if (path == "/") return@guard RemoteEntry("", "/", true, 0, 0)
        list(parentPath(path)).firstOrNull { it.name == nameOf(path) }
    }

    override fun mkdir(path: String): Unit = guard { if (!ftp().makeDirectory(path)) throw replyError(path) }

    override fun rename(from: String, to: String): Unit = guard { if (!ftp().rename(from, to)) throw replyError(from) }

    override fun delete(path: String, isDirectory: Boolean): Unit = guard {
        if (!isDirectory) { if (!ftp().deleteFile(path)) throw replyError(path) }
        else {
            list(path).forEach { delete(it.path, it.isDirectory) }
            if (!ftp().removeDirectory(path)) throw replyError(path)
        }
    }

    override fun download(path: String, out: OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): Unit = guard {
        val input = ftp().retrieveFileStream(path) ?: throw replyError(path)
        var finished = false
        try { copyStream(input, out, onBytes, checkCancelled); finished = true } finally {
            runCatching { input.close() }
            if (finished) { if (!ftp().completePendingCommand()) throw replyError(path) } else close()
        }
    }

    override fun upload(input: InputStream, size: Long, path: String, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): Unit = guard {
        val out = ftp().storeFileStream(path) ?: throw replyError(path)
        var finished = false
        try { copyStream(input, out, onBytes, checkCancelled); finished = true } finally {
            runCatching { out.close() }
            if (finished) { if (!ftp().completePendingCommand()) throw replyError(path) } else close()
        }
    }

    override fun close() {
        ftp?.let { runCatching { it.logout() }; runCatching { it.disconnect() } }
        ftp = null
    }

    private fun replyError(path: String): RemoteException {
        val code = ftp?.replyCode ?: 0
        return when (code) {
            550 -> RemoteException.NotFound(path)
            530 -> RemoteException.AuthFailed()
            553, 532 -> RemoteException.PermissionDenied()
            else -> RemoteException.Failed(ftp?.replyString?.trim().orEmpty().ifBlank { "FTP error $code" })
        }
    }

    private inline fun <T> guard(block: () -> T): T = try { block() } catch (e: Exception) { throw mapNetwork(e) }
}
