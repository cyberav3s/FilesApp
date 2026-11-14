package com.cyberav3s.core.security

import com.cyberav3s.core.security.crypto.Aead
import com.cyberav3s.core.security.crypto.StreamingAead
import com.cyberav3s.core.security.crypto.VaultFormat
import com.cyberav3s.core.security.crypto.VaultFormatException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StreamingAeadTest {
    private val key = Aead.aesKey(Aead.randomBytes(32))
    private val chunk = 1024

    private fun encrypt(plain: ByteArray): ByteArray =
        ByteArrayOutputStream().also { StreamingAead(key, chunk).encrypt(ByteArrayInputStream(plain), it) }.toByteArray()

    private fun decrypt(blob: ByteArray, k: javax.crypto.SecretKey = key): ByteArray =
        ByteArrayOutputStream().also { StreamingAead(k, chunk).decrypt(ByteArrayInputStream(blob), it) }.toByteArray()

    @Test fun roundTripsAllBoundarySizes() {
        for (size in listOf(0, 1, chunk - 1, chunk, chunk + 1, 3 * chunk, 3 * chunk + 17)) {
            val plain = Random(size).nextBytes(size)
            val blob = encrypt(plain)
            assertEquals("length for $size", VaultFormat.encryptedLength(size.toLong(), chunk), blob.size.toLong())
            assertArrayEquals("content for $size", plain, decrypt(blob))
        }
    }

    @Test fun sameInputEncryptsDifferently() {
        val plain = ByteArray(100)
        assert(!encrypt(plain).contentEquals(encrypt(plain)))
    }

    @Test fun wrongKeyFails() {
        val blob = encrypt(Random(1).nextBytes(5000))
        assertThrows(VaultFormatException::class.java) { decrypt(blob, Aead.aesKey(Aead.randomBytes(32))) }
    }

    @Test fun flippedBitFails() {
        val blob = encrypt(Random(2).nextBytes(5000))
        blob[VaultFormat.HEADER_BYTES + 10] = (blob[VaultFormat.HEADER_BYTES + 10].toInt() xor 1).toByte()
        assertThrows(VaultFormatException::class.java) { decrypt(blob) }
    }

    @Test fun headerTamperingFails() {
        val blob = encrypt(Random(3).nextBytes(10))
        blob[12] = (blob[12].toInt() xor 1).toByte()
        assertThrows(VaultFormatException::class.java) { decrypt(blob) }
    }

    @Test fun truncationAtChunkBoundaryFails() {
        val blob = encrypt(Random(4).nextBytes(3 * chunk + 5))
        val cut = VaultFormat.HEADER_BYTES + 2 * (chunk + 16)
        assertThrows(VaultFormatException::class.java) { decrypt(blob.copyOf(cut)) }
    }

    @Test fun truncationMidChunkFails() {
        val blob = encrypt(Random(5).nextBytes(3 * chunk))
        assertThrows(VaultFormatException::class.java) { decrypt(blob.copyOf(blob.size - 7)) }
    }

    @Test fun appendedDataFails() {
        val blob = encrypt(Random(6).nextBytes(100)) + byteArrayOf(1, 2, 3)
        assertThrows(VaultFormatException::class.java) { decrypt(blob) }
    }

    @Test fun rejectsForeignFiles() {
        assertThrows(VaultFormatException::class.java) { decrypt("not a vault file at all".toByteArray()) }
    }
}
