package com.cyberav3s.core.security

import com.cyberav3s.core.security.crypto.Aead
import com.cyberav3s.core.security.crypto.BiometricInvalidatedException
import com.cyberav3s.core.security.crypto.BiometricKeys
import com.cyberav3s.core.security.crypto.KeyUnavailableException
import com.cyberav3s.core.security.crypto.KeyWrapper
import com.cyberav3s.core.security.crypto.PinKdf
import java.io.File
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

sealed interface VaultState {
    data object Loading : VaultState
    data object NotSetUp : VaultState
    data class Locked(val attemptsLeft: Int, val lockedUntilMillis: Long) : VaultState
    data object Unlocked : VaultState
}

sealed interface UnlockResult {
    data object Success : UnlockResult
    data class WrongPin(val attemptsLeft: Int) : UnlockResult
    data class LockedOut(val untilMillis: Long) : UnlockResult
    data object KeyLost : UnlockResult
    data object BiometricInvalidated : UnlockResult
}

class VaultLockedException : IllegalStateException("Safe folder is locked")

class VaultManager(
    private val dir: File,
    private val wrapper: KeyWrapper,
    private val clock: () -> Long = System::currentTimeMillis,
    private val iterations: Int = PinKdf.DEFAULT_ITERATIONS,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val biometricKeys: BiometricKeys? = null,
) {
    private val metaFile = File(dir, META_FILE)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val lockListeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile private var dek: ByteArray? = null
    private var activeUsers = 0
    private var lockPending = false

    private val _state = MutableStateFlow<VaultState>(VaultState.Loading)
    val state: StateFlow<VaultState> = _state.asStateFlow()

    private val _biometricEnabled = MutableStateFlow(false)
    val biometricEnabled: StateFlow<Boolean> = _biometricEnabled.asStateFlow()

    init {
        CoroutineScope(SupervisorJob() + io).launch {
            mutex.withLock { if (_state.value == VaultState.Loading) _state.value = computeLockedState(readMeta()) }
        }
    }

    val isUnlocked: Boolean get() = dek != null

    fun addLockListener(listener: () -> Unit) { lockListeners += listener }

    suspend fun setUp(pin: CharArray) = withContext(io) {
        mutex.withLock {
            check(!metaFile.exists()) { "Safe folder already set up" }
            dir.mkdirs()
            val key = Aead.randomBytes(KEY_BYTES)
            writeMeta(wrapNew(key, pin))
            dek = key
            _state.value = VaultState.Unlocked
        }
    }

    suspend fun unlock(pin: CharArray): UnlockResult = withContext(io) {
        mutex.withLock {
            val meta = readMeta() ?: return@withLock UnlockResult.KeyLost.also { _state.value = VaultState.NotSetUp }
            when (val r = open(meta, pin)) {
                is Opened -> {
                    if (meta.failedAttempts != 0 || meta.lockoutUntilMillis != 0L) writeMeta(meta.copy(failedAttempts = 0, lockoutUntilMillis = 0))
                    dek = r.key
                    _state.value = VaultState.Unlocked
                    UnlockResult.Success
                }
                else -> r.toResult()
            }
        }
    }

    suspend fun changePin(current: CharArray, new: CharArray): UnlockResult = withContext(io) {
        mutex.withLock {
            val meta = readMeta() ?: return@withLock UnlockResult.KeyLost
            when (val r = open(meta, current)) {
                is Opened -> {
                    writeMeta(wrapNew(r.key, new).copy(bioWrappedKey = meta.bioWrappedKey, bioIv = meta.bioIv))
                    if (dek == null) r.key.fill(0)
                    UnlockResult.Success
                }
                else -> r.toResult()
            }
        }
    }

    fun beginBiometricEnrollment(): Cipher? {
        if (dek == null) throw VaultLockedException()
        return biometricKeys?.let { runCatching { it.newEncryptCipher() }.getOrNull() }
    }

    suspend fun completeBiometricEnrollment(authenticated: Cipher) = withContext(io) {
        mutex.withLock {
            val key = dek ?: throw VaultLockedException()
            val meta = readMeta() ?: throw VaultLockedException()
            val sealed = authenticated.doFinal(key)
            writeMeta(meta.copy(bioWrappedKey = b64e(sealed), bioIv = b64e(authenticated.iv)))
        }
    }

    suspend fun beginBiometricUnlock(): Result<Cipher?> = withContext(io) {
        mutex.withLock {
            val meta = readMeta() ?: return@withLock Result.success(null)
            val iv = meta.bioIv ?: return@withLock Result.success(null)
            val keys = biometricKeys ?: return@withLock Result.success(null)
            try {
                Result.success(keys.decryptCipher(b64d(iv)))
            } catch (e: BiometricInvalidatedException) {
                writeMeta(meta.copy(bioWrappedKey = null, bioIv = null))
                Result.failure(e)
            }
        }
    }

    suspend fun unlockWithBiometric(authenticated: Cipher): UnlockResult = withContext(io) {
        mutex.withLock {
            val meta = readMeta() ?: return@withLock UnlockResult.KeyLost
            val sealed = meta.bioWrappedKey ?: return@withLock UnlockResult.BiometricInvalidated
            val key = try { authenticated.doFinal(b64d(sealed)) } catch (_: Exception) { return@withLock UnlockResult.BiometricInvalidated }
            if (key.size != KEY_BYTES) return@withLock UnlockResult.BiometricInvalidated
            writeMeta(meta.copy(failedAttempts = 0, lockoutUntilMillis = 0))
            dek = key
            _state.value = VaultState.Unlocked
            UnlockResult.Success
        }
    }

    suspend fun disableBiometric() = withContext(io) {
        mutex.withLock {
            readMeta()?.let { writeMeta(it.copy(bioWrappedKey = null, bioIv = null)) }
            biometricKeys?.delete()
        }
    }

    fun lock() {
        synchronized(this) {
            if (activeUsers > 0) { lockPending = true; return }
            lockNow()
        }
    }

    suspend fun <T> withKey(block: suspend (SecretKey) -> T): T {
        val key = synchronized(this) {
            val bytes = dek ?: throw VaultLockedException()
            activeUsers++
            Aead.aesKey(bytes)
        }
        try {
            return block(key)
        } finally {
            synchronized(this) {
                activeUsers--
                if (activeUsers == 0 && lockPending) lockNow()
            }
        }
    }

    suspend fun reset() = withContext(io) {
        mutex.withLock {
            synchronized(this@VaultManager) { lockNow(notify = true) }
            metaFile.delete()
            wrapper.destroy()
            biometricKeys?.delete()
            _biometricEnabled.value = false
            _state.value = VaultState.NotSetUp
        }
    }

    fun refresh() {
        if (dek == null) _state.value = computeLockedState(readMeta())
    }

    private sealed interface OpenResult
    private class Opened(val key: ByteArray) : OpenResult
    private data class Failed(val result: UnlockResult) : OpenResult

    private fun OpenResult.toResult(): UnlockResult = (this as Failed).result

    private fun open(meta: VaultMeta, pin: CharArray): OpenResult {
        val now = clock()
        if (meta.lockoutUntilMillis > now) return Failed(UnlockResult.LockedOut(meta.lockoutUntilMillis))
        val inner = try {
            wrapper.unwrap(b64d(meta.wrappedKey))
        } catch (_: KeyUnavailableException) {
            return Failed(UnlockResult.KeyLost)
        }
        val kek = PinKdf.derive(pin, b64d(meta.salt), meta.iterations)
        return try {
            Opened(Aead.open(kek, inner, AAD_DEK))
        } catch (_: AEADBadTagException) {
            val failed = meta.failedAttempts + 1
            val lockout = if (failed % MAX_ATTEMPTS == 0) now + lockoutDuration(failed / MAX_ATTEMPTS) else 0L
            val updated = meta.copy(failedAttempts = failed, lockoutUntilMillis = lockout)
            writeMeta(updated)
            if (dek == null) _state.value = computeLockedState(updated)
            Failed(if (lockout > 0) UnlockResult.LockedOut(lockout) else UnlockResult.WrongPin(MAX_ATTEMPTS - failed % MAX_ATTEMPTS))
        }
    }

    private fun wrapNew(key: ByteArray, pin: CharArray): VaultMeta {
        val salt = Aead.randomBytes(PinKdf.SALT_BYTES)
        val kek = PinKdf.derive(pin, salt, iterations)
        val outer = wrapper.wrap(Aead.seal(kek, key, AAD_DEK))
        return VaultMeta(salt = b64e(salt), iterations = iterations, wrappedKey = b64e(outer))
    }

    private fun lockNow(notify: Boolean = true) {
        lockPending = false
        val had = dek != null
        dek?.fill(0)
        dek = null
        if (had) _state.value = computeLockedState(readMeta())
        if (notify) lockListeners.forEach { runCatching(it) }
    }

    private fun computeLockedState(meta: VaultMeta?): VaultState {
        _biometricEnabled.value = meta?.bioWrappedKey != null
        return if (meta == null) VaultState.NotSetUp
        else VaultState.Locked(MAX_ATTEMPTS - meta.failedAttempts % MAX_ATTEMPTS, meta.lockoutUntilMillis.takeIf { it > clock() } ?: 0L)
    }

    private fun readMeta(): VaultMeta? =
        runCatching { if (metaFile.exists()) json.decodeFromString(VaultMeta.serializer(), metaFile.readText()) else null }.getOrNull()

    private fun writeMeta(meta: VaultMeta) {
        dir.mkdirs()
        val tmp = File(dir, "$META_FILE.tmp")
        tmp.outputStream().use { out ->
            out.write(json.encodeToString(VaultMeta.serializer(), meta).toByteArray())
            out.fd.sync()
        }
        if (!tmp.renameTo(metaFile)) { metaFile.delete(); check(tmp.renameTo(metaFile)) { "Could not save Safe folder key" } }
        _biometricEnabled.value = meta.bioWrappedKey != null
    }

    @Serializable
    private data class VaultMeta(
        val version: Int = 1,
        val salt: String,
        val iterations: Int,
        val wrappedKey: String,
        val failedAttempts: Int = 0,
        val lockoutUntilMillis: Long = 0,
        val bioWrappedKey: String? = null,
        val bioIv: String? = null,
    )

    companion object {
        const val PIN_LENGTH = 4
        const val MAX_ATTEMPTS = 5
        private const val KEY_BYTES = 32
        private const val META_FILE = "vault.meta"
        private val AAD_DEK = "files-safe-dek-v1".toByteArray()

        fun lockoutDuration(round: Int): Long = minOf(30_000L shl (round - 1).coerceIn(0, 7), 3_600_000L)

        private fun b64e(b: ByteArray) = Base64.getEncoder().encodeToString(b)
        private fun b64d(s: String) = Base64.getDecoder().decode(s)
    }
}
