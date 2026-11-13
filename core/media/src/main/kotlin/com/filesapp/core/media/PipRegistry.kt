package com.filesapp.core.media

object PipRegistry {
    @Volatile var onUserLeaveHint: (() -> Unit)? = null
}
