package com.cyberav3s.core.security

import com.cyberav3s.core.security.crypto.Aead
import com.cyberav3s.core.security.crypto.BiometricInvalidatedException
import com.cyberav3s.core.security.crypto.BiometricKeys
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SoftwareBiometricKeys : BiometricKeys {
    private var key: SecretKey? = null
    fun invalidate() { key = null }

    override fun newEncryptCipher(): Cipher {
        val k = Aead.aesKey(Aead.randomBytes(32)).also { key = it }
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, Aead.randomBytes(12))) }
    }

    override fun decryptCipher(iv: ByteArray): Cipher {
        val k = key ?: throw BiometricInvalidatedException()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv)) }
    }

    override fun delete() { key = null }
}
