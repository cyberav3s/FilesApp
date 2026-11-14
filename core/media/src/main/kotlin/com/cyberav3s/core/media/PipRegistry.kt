package com.cyberav3s.core.media

object PipRegistry {
    @Volatile var onUserLeaveHint: (() -> Unit)? = null
}
