package com.cyberav3s.core.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Singleton
class VaultAutoLock @Inject constructor(
    private val vault: VaultManager,
    private val repository: VaultRepository,
) : DefaultLifecycleObserver {
    private val scope = MainScope()
    private var pending: Job? = null

    fun install() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        scope.launch(Dispatchers.IO) { repository.wipeViewCache() }
    }

    override fun onStart(owner: LifecycleOwner) { pending?.cancel(); pending = null }

    override fun onStop(owner: LifecycleOwner) {
        if (!vault.isUnlocked) return
        pending?.cancel()
        pending = scope.launch { delay(GRACE_MILLIS); vault.lock() }
    }

    private companion object { const val GRACE_MILLIS = 30_000L }
}
