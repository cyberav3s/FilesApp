package com.cyberav3s.core.network.client

import com.cyberav3s.core.network.NetworkServer
import com.cyberav3s.core.network.RemoteEntry
import com.cyberav3s.core.network.RemoteException
import com.cyberav3s.core.network.RemoteFileSystem
import com.cyberav3s.core.network.ServerCredentials
import com.cyberav3s.core.network.childPath
import com.cyberav3s.core.network.copyStream
import com.cyberav3s.core.network.nameOf
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Security
import java.util.Base64
import java.util.EnumSet
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.sftp.FileMode
import net.schmizz.sshj.sftp.OpenMode
import net.schmizz.sshj.sftp.RemoteResourceInfo
import net.schmizz.sshj.sftp.Response
import net.schmizz.sshj.sftp.SFTPClient
import net.schmizz.sshj.sftp.SFTPException
import net.schmizz.sshj.transport.TransportException
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.UserAuthException
import net.schmizz.sshj.userauth.password.PasswordUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider

class SftpFileSystem(private val server: NetworkServer, private val credentials: ServerCredentials?) : RemoteFileSystem {
    private var ssh: SSHClient? = null
    private var sftp: SFTPClient? = null

    override val isConnected: Boolean get() = ssh?.isConnected == true && ssh?.isAuthenticated == true

    override fun connect() {
        ensureBouncyCastle()
        val verifier = PinningVerifier(server.hostKeyFingerprint)
        val client = SSHClient(DefaultConfig()).apply {
            addHostKeyVerifier(verifier)
            connectTimeout = CONNECT_TIMEOUT_MS
            timeout = SOCKET_TIMEOUT_MS
        }
        try {
            client.connect(server.host, server.port)
        } catch (e: TransportException) {
            client.closeQuietly()
            val seen = verifier.seen
            val pinned = server.hostKeyFingerprint
            if (seen != null && seen != pinned) {
                throw if (pinned == null) RemoteException.UnknownHostKey(seen) else RemoteException.HostKeyChanged(pinned, seen)
            }
            throw RemoteException.Unreachable(e)
        } catch (e: Exception) {
            client.closeQuietly(); throw mapNetwork(e)
        }
        try {
            val key = credentials?.privateKey
            if (!key.isNullOrBlank()) {
                val finder = credentials?.passphrase?.takeIf { it.isNotEmpty() }?.let { PasswordUtils.createOneOff(it.toCharArray()) }
                client.authPublickey(server.username, client.loadKeys(key, null, finder))
            } else {
                client.authPassword(server.username, credentials?.password.orEmpty())
            }
            ssh = client
            sftp = client.newSFTPClient()
        } catch (e: UserAuthException) {
            client.closeQuietly(); throw RemoteException.AuthFailed(e)
        } catch (e: Exception) {
            client.closeQuietly(); throw if (e is RemoteException) e else RemoteException.AuthFailed(e)
        }
    }

    private fun sftp() = sftp ?: throw RemoteException.Failed("Not connected")

    override fun list(path: String): List<RemoteEntry> = wrap(path) {
        sftp().ls(path).filter { it.name != "." && it.name != ".." }.map { it.toEntry(path) }
    }

    override fun stat(path: String): RemoteEntry? = try {
        val a = sftp().stat(path)
        RemoteEntry(nameOf(path), path, a.type == FileMode.Type.DIRECTORY, a.size, a.mtime * 1000)
    } catch (e: SFTPException) {
        if (e.statusCode == Response.StatusCode.NO_SUCH_FILE) null else throw map(e, path)
    }

    override fun mkdir(path: String): Unit = wrap(path) { sftp().mkdir(path) }

    override fun rename(from: String, to: String): Unit = wrap(from) { sftp().rename(from, to) }

    override fun delete(path: String, isDirectory: Boolean): Unit = wrap(path) {
        if (!isDirectory) sftp().rm(path)
        else {
            for (child in sftp().ls(path)) {
                if (child.name == "." || child.name == "..") continue
                delete(childPath(path, child.name), child.isDirectory)
            }
            sftp().rmdir(path)
        }
    }

    override fun download(path: String, out: OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): Unit = wrap(path) {
        sftp().open(path).use { rf -> rf.ReadAheadRemoteFileInputStream(16).use { copyStream(it, out, onBytes, checkCancelled) } }
    }

    override fun upload(input: InputStream, size: Long, path: String, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): Unit = wrap(path) {
        sftp().open(path, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.TRUNC)).use { rf ->
            rf.RemoteFileOutputStream(0, 16).use { copyStream(input, it, onBytes, checkCancelled) }
        }
    }

    override fun close() {
        runCatching { sftp?.close() }
        ssh?.closeQuietly()
        sftp = null; ssh = null
    }

    private fun RemoteResourceInfo.toEntry(parent: String) =
        RemoteEntry(name, childPath(parent, name), isDirectory, attributes.size, attributes.mtime * 1000)

    private inline fun <T> wrap(path: String, block: () -> T): T = try { block() } catch (e: Exception) { throw map(e, path) }

    private fun map(e: Exception, path: String): Exception = when (e) {
        is RemoteException, is kotlinx.coroutines.CancellationException -> e
        is SFTPException -> when (e.statusCode) {
            Response.StatusCode.NO_SUCH_FILE -> RemoteException.NotFound(path)
            Response.StatusCode.PERMISSION_DENIED -> RemoteException.PermissionDenied(e)
            Response.StatusCode.FILE_ALREADY_EXISTS -> RemoteException.AlreadyExists(path)
            else -> RemoteException.Failed(e.message ?: "SFTP error", e)
        }
        else -> mapNetwork(e)
    }

    private fun SSHClient.closeQuietly() { runCatching { disconnect() } }

    private class PinningVerifier(private val pinned: String?) : HostKeyVerifier {
        var seen: String? = null
        override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
            val fp = fingerprint(key)
            seen = fp
            return pinned != null && pinned == fp
        }
        override fun findExistingAlgorithms(hostname: String, port: Int): List<String> = emptyList()
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val SOCKET_TIMEOUT_MS = 30_000

        fun fingerprint(key: PublicKey): String = fingerprintOf(Buffer.PlainBuffer().putPublicKey(key).compactData)

        fun fingerprintOf(keyBlob: ByteArray): String =
            "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(keyBlob))

        @Volatile private var bcReady = false
        @Synchronized private fun ensureBouncyCastle() {
            if (bcReady) return
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
            Security.insertProviderAt(BouncyCastleProvider(), 1)
            bcReady = true
        }
    }
}

internal fun mapNetwork(e: Exception): Exception = when (e) {
    is RemoteException, is kotlinx.coroutines.CancellationException -> e
    is UnknownHostException, is ConnectException, is java.net.NoRouteToHostException -> RemoteException.Unreachable(e)
    is SocketTimeoutException -> RemoteException.Timeout(e)
    is javax.net.ssl.SSLHandshakeException, is javax.net.ssl.SSLPeerUnverifiedException -> RemoteException.TlsUntrusted(e)
    else -> RemoteException.Failed(e.message ?: e.javaClass.simpleName, e)
}
