package com.cyberav3s.core.network

enum class Protocol(val defaultPort: Int, val label: String, val encrypted: Boolean) {
    Sftp(22, "SFTP", true),
    Ftp(21, "FTP", false),
    Ftps(21, "FTPS", true),
    WebDav(80, "WebDAV", false),
    WebDavs(443, "WebDAV (HTTPS)", true),
}

data class NetworkServer(
    val id: Long = 0,
    val protocol: Protocol,
    val name: String,
    val host: String,
    val port: Int = protocol.defaultPort,
    val path: String = "/",
    val username: String = "",
    val hostKeyFingerprint: String? = null,
    val hasSecret: Boolean = false,
) {
    val displayName: String get() = name.ifBlank { host }
    val rootPath: String get() = normalizePath(path)
}

@kotlinx.serialization.Serializable
data class ServerCredentials(
    val password: String? = null,
    val privateKey: String? = null,
    val passphrase: String? = null,
)

data class RemoteEntry(val name: String, val path: String, val isDirectory: Boolean, val sizeBytes: Long, val modifiedMillis: Long)

sealed class RemoteException(message: String, cause: Throwable? = null) : java.io.IOException(message, cause) {
    class AuthFailed(cause: Throwable? = null) : RemoteException("Sign-in failed", cause)
    class Unreachable(cause: Throwable? = null) : RemoteException("Server unreachable", cause)
    class Timeout(cause: Throwable? = null) : RemoteException("Timed out", cause)
    class UnknownHostKey(val fingerprint: String) : RemoteException("Unknown host key")
    class HostKeyChanged(val expected: String, val actual: String) : RemoteException("Host key changed")
    class TlsUntrusted(cause: Throwable? = null) : RemoteException("Certificate not trusted", cause)
    class NotFound(path: String) : RemoteException("Not found: $path")
    class PermissionDenied(cause: Throwable? = null) : RemoteException("Permission denied", cause)
    class AlreadyExists(path: String) : RemoteException("Already exists: $path")
    class Failed(message: String, cause: Throwable? = null) : RemoteException(message, cause)
}

fun normalizePath(path: String): String {
    val parts = path.split('/').filter { it.isNotEmpty() && it != "." }
    return "/" + parts.joinToString("/")
}

fun childPath(parent: String, name: String): String = normalizePath("$parent/$name")
fun parentPath(path: String): String = normalizePath(path).substringBeforeLast('/', "").ifEmpty { "/" }
fun nameOf(path: String): String = normalizePath(path).substringAfterLast('/')

interface RemoteFileSystem : java.io.Closeable {
    fun connect()
    val isConnected: Boolean
    fun list(path: String): List<RemoteEntry>
    fun stat(path: String): RemoteEntry?
    fun mkdir(path: String)
    fun rename(from: String, to: String)
    fun delete(path: String, isDirectory: Boolean)
    fun download(path: String, out: java.io.OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit)
    fun upload(input: java.io.InputStream, size: Long, path: String, onBytes: (Long) -> Unit, checkCancelled: () -> Unit)
}

internal fun copyStream(input: java.io.InputStream, out: java.io.OutputStream, onBytes: (Long) -> Unit, checkCancelled: () -> Unit): Long {
    val buf = ByteArray(128 * 1024); var total = 0L
    while (true) {
        checkCancelled()
        val n = input.read(buf)
        if (n < 0) break
        out.write(buf, 0, n); total += n; onBytes(total)
    }
    return total
}
