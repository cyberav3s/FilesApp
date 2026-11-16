package com.cyberav3s.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Keeps the things that sit at the bottom of a screen out of each other's way. From the bottom up:
 * mini player (app shell) → the screen's bottom action (selection pill, paste bar, FAB) → snackbar.
 */
object BottomOverlays {
    /** Room the app shell needs below a screen's bottom action, e.g. for the mini player. Set by the app shell. */
    var playerInset: Dp by mutableStateOf(0.dp)

    /** Distance from the bottom of the window to the top of the current screen's bottom action, or 0 when there is none. */
    var actionTop: Dp by mutableStateOf(0.dp)
        internal set
}

/** Marks this element as the screen's bottom action: lifts it above the mini player and lets the snackbar sit above it. */
fun Modifier.bottomAction(): Modifier = composed {
    val density = LocalDensity.current
    DisposableEffect(Unit) { onDispose { BottomOverlays.actionTop = 0.dp } }
    this
        .padding(bottom = BottomOverlays.playerInset)
        .onGloballyPositioned { c ->
            val rootHeight = c.findRootCoordinates().size.height
            val top = c.boundsInRoot().top
            BottomOverlays.actionTop = with(density) { (rootHeight - top).coerceAtLeast(0f).toDp() }
        }
}
