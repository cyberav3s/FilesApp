package com.cyberav3s.core.ui

import androidx.compose.ui.unit.dp
import androidx.compose.runtime.staticCompositionLocalOf
import com.cyberav3s.core.model.FileItem

data class FileDisplay(val showExtensions: Boolean = true, val showThumbnails: Boolean = true, val reduceMotion: Boolean = false)

val LocalFileDisplay = staticCompositionLocalOf { FileDisplay() }

fun FileItem.displayName(display: FileDisplay): String =
    if (display.showExtensions || isDirectory) name
    else name.lastIndexOf('.').let { dot -> if (dot > 0) name.substring(0, dot) else name }

val LocalBottomOverlayPadding = androidx.compose.runtime.compositionLocalOf { 0.dp }

/** Space kept above the bottom navigation bar by the last item of a tab screen (Clean, Share), on top of the system bar inset. */
val TabBottomGap = 96.dp
