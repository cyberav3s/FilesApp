package com.cyberav3s.core.security.crypto

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class VaultFormatException(message: String, cause: Throwable? = null) : IOException(message, cause)

object VaultFormat {
    internal val MAGIC = byteArrayOf('F'.code.toByte(), 'S'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())
    internal const val VERSION: Byte = 1
    const val DEFAULT_CHUNK_SIZE: Int = 64 * 1024
    internal const val TAG_BYTES = 16
    internal const val NONCE_PREFIX_BYTES = 7
    const val HEADER_BYTES: Int = 4 + 1 + 4 + NONCE_PREFIX_BYTES
    private const val MAX_CHUNK_SIZE = 16 * 1024 * 1024

    fun encryptedLength(plainBytes: Long, chunkSize: Int = DEFAULT_CHUNK_SIZE): Long =
        HEADER_BYTES + (plainBytes / chunkSize) * (chunkSize + TAG_BYTES) + (plainBytes % chunkSize) + TAG_BYTES

    internal fun validChunkSize(size: Int) = size in 1..MAX_CHUNK_SIZE
}

class StreamingAead(
    private val key: SecretKey,
    private val chunkSize: Int = VaultFormat.DEFAULT_CHUNK_SIZE,
    private val random: SecureRandom = SecureRandom(),
) {
    init { require(VaultFormat.validChunkSize(chunkSize)) { "chunkSize out of range" } }

    fun encrypt(input: InputStream, output: OutputStream, onProgress: (Long) -> Unit = {}, ensureActive: () -> Unit = {}): Long {
        val prefix = ByteArray(VaultFormat.NONCE_PREFIX_BYTES).also(random::nextBytes)
        val header = ByteBuffer.allocate(VaultFormat.HEADER_BYTES)
            .put(VaultFormat.MAGIC).put(VaultFormat.VERSION).putInt(chunkSize).put(prefix).array()
        output.write(header)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val buffer = ByteArray(chunkSize)
        var counter = 0L
        var total = 0L
        while (true) {
            ensureActive()
            val n = input.readUpTo(buffer, chunkSize)
            val last = n < chunkSize
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(prefix, counter, last)))
            cipher.updateAAD(header)
            output.write(cipher.doFinal(buffer, 0, n))
            total += n
            onProgress(total)
            if (last) return total
            counter++
            if (counter > MAX_COUNTER) throw IOException("File too large for the vault format")
        }
    }

    fun decrypt(input: InputStream, output: OutputStream, onProgress: (Long) -> Unit = {}, ensureActive: () -> Unit = {}): Long {
        val header = ByteArray(VaultFormat.HEADER_BYTES)
        if (input.readUpTo(header, header.size) != header.size) throw VaultFormatException("Missing header")
        if (!header.copyOfRange(0, 4).contentEquals(VaultFormat.MAGIC)) throw VaultFormatException("Not a vault file")
        if (header[4] != VaultFormat.VERSION) throw VaultFormatException("Unsupported vault version ${header[4]}")
        val size = ByteBuffer.wrap(header, 5, 4).int
        if (!VaultFormat.validChunkSize(size)) throw VaultFormatException("Bad chunk size")
        val prefix = header.copyOfRange(9, 9 + VaultFormat.NONCE_PREFIX_BYTES)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val buffer = ByteArray(size + VaultFormat.TAG_BYTES)
        var counter = 0L
        var total = 0L
        while (true) {
            ensureActive()
            val n = input.readUpTo(buffer, buffer.size)
            if (n < VaultFormat.TAG_BYTES) throw VaultFormatException("Truncated")
            val last = n < buffer.size
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce(prefix, counter, last)))
            cipher.updateAAD(header)
            val plain = try { cipher.doFinal(buffer, 0, n) } catch (e: AEADBadTagException) { throw VaultFormatException("Authentication failed", e) }
            output.write(plain)
            total += plain.size
            onProgress(total)
            if (last) {
                if (input.read() != -1) throw VaultFormatException("Trailing data")
                return total
            }
            counter++
            if (counter > MAX_COUNTER) throw VaultFormatException("Too many chunks")
        }
    }

    private fun nonce(prefix: ByteArray, counter: Long, last: Boolean): ByteArray =
        ByteBuffer.allocate(NONCE_BYTES).put(prefix).putInt(counter.toInt()).put(if (last) 1 else 0).array()

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val NONCE_BYTES = 12
        const val MAX_COUNTER = 0xFFFF_FFFFL
    }
}

internal fun InputStream.readUpTo(buf: ByteArray, len: Int): Int {
    var off = 0
    while (off < len) {
        val r = read(buf, off, len - off)
        if (r < 0) break
        off += r
    }
    return off
}
