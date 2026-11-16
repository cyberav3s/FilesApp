package com.cyberav3s.core.common

import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Files that just stopped existing at their path (moved to trash, deleted or moved elsewhere),
 * so players and viewers showing them can close.
 */
object FileRemovals {
    private val _events = MutableSharedFlow<Set<String>>(extraBufferCapacity = 64)
    val events: SharedFlow<Set<String>> = _events.asSharedFlow()

    fun notify(paths: Collection<String>) {
        val set = paths.filter { it.isNotEmpty() }.map { File(it).absolutePath }.toSet()
        if (set.isNotEmpty()) _events.tryEmit(set)
    }

    /** True when [path] is one of [removed] or inside a removed folder. */
    fun affects(path: String, removed: Set<String>): Boolean {
        val p = File(path).absolutePath
        return removed.any { p == it || p.startsWith("$it/") }
    }
}
