package com.cyberav3s.core.security.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Aead {
    private const val IV_BYTES = 12
    private val random = SecureRandom()

    fun seal(key: SecretKey, plaintext: ByteArray, aad: ByteArray? = null): ByteArray {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        aad?.let(cipher::updateAAD)
        return iv + cipher.doFinal(plaintext)
    }

    fun open(key: SecretKey, sealed: ByteArray, aad: ByteArray? = null): ByteArray {
        require(sealed.size >= IV_BYTES + 16) { "Ciphertext too short" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, IV_BYTES))
        aad?.let(cipher::updateAAD)
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES)
    }

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also(random::nextBytes)

    fun aesKey(bytes: ByteArray): SecretKey = SecretKeySpec(bytes, "AES")
}

object PinKdf {
    const val DEFAULT_ITERATIONS = 120_000
    const val SALT_BYTES = 16

    fun derive(pin: CharArray, salt: ByteArray, iterations: Int = DEFAULT_ITERATIONS): SecretKey {
        val spec = PBEKeySpec(pin, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES").also { bytes.fill(0) }
        } finally {
            spec.clearPassword()
        }
    }
}
