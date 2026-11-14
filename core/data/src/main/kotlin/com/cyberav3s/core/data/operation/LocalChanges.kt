package com.cyberav3s.core.data.operation

import android.content.Context
import android.media.MediaScannerConnection
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

object LocalChanges {
    private val _events = MutableSharedFlow<Set<String>>(extraBufferCapacity = 64)
    val events: SharedFlow<Set<String>> = _events.asSharedFlow()

    fun folders(vararg paths: String?) = folders(paths.filterNotNull())

    fun folders(paths: Collection<String>) {
        val dirs = paths.filter { it.isNotEmpty() }.map { File(it).absolutePath }.toSet()
        if (dirs.isNotEmpty()) _events.tryEmit(dirs)
    }

    fun parentsOf(paths: Collection<String>) = folders(paths.mapNotNull { File(it).parent })

    fun scan(context: Context, paths: Collection<String>) {
        if (paths.isEmpty()) return
        runCatching { MediaScannerConnection.scanFile(context.applicationContext, paths.take(MAX_SCAN).toTypedArray(), null, null) }
    }

    fun filesUnder(paths: Collection<String>): List<String> {
        val out = ArrayList<String>()
        for (p in paths) {
            val f = File(p)
            if (f.isDirectory) f.walkTopDown().filter { it.isFile }.take(MAX_SCAN - out.size).forEach { out += it.absolutePath }
            else out += f.absolutePath
            if (out.size >= MAX_SCAN) break
        }
        return out
    }

    private const val MAX_SCAN = 2000
}
