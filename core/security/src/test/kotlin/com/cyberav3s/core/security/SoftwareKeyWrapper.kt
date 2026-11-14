package com.cyberav3s.core.security

import com.cyberav3s.core.security.crypto.Aead
import com.cyberav3s.core.security.crypto.KeyUnavailableException
import com.cyberav3s.core.security.crypto.KeyWrapper
import javax.crypto.SecretKey

class SoftwareKeyWrapper(private val key: SecretKey = Aead.aesKey(Aead.randomBytes(32))) : KeyWrapper {
    var destroyed = false; private set
    override fun wrap(plaintext: ByteArray): ByteArray = Aead.seal(key, plaintext)
    override fun unwrap(wrapped: ByteArray): ByteArray =
        if (destroyed) throw KeyUnavailableException(IllegalStateException("destroyed")) else try { Aead.open(key, wrapped) } catch (e: Exception) { throw KeyUnavailableException(e) }
    override fun destroy() { destroyed = true }
}
