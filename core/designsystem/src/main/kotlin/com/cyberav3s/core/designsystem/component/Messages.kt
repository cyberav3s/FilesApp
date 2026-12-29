package com.cyberav3s.core.designsystem.component

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

data class FilesMessage(
    val id: Long,
    val text: String,
    val actionLabel: String? = null,
    val action: (() -> Unit)? = null,
    val long: Boolean = false,
)

object FilesMessages {
    private var counter = 0L

    var current: FilesMessage? by mutableStateOf(null)
        private set

    fun show(text: CharSequence, actionLabel: String? = null, long: Boolean = false, action: (() -> Unit)? = null) {
        current = FilesMessage(++counter, text.toString(), actionLabel, action, long)
    }

    fun show(context: Context, @StringRes res: Int, long: Boolean = false) = show(context.getString(res), long = long)

    fun show(@Suppress("UNUSED_PARAMETER") context: Context, text: CharSequence, long: Boolean = false) = show(text, long = long)

    fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }
}

@Composable
fun FilesMessageHost(modifier: Modifier = Modifier) {
    val message = FilesMessages.current
    LaunchedEffect(message?.id) {
        val m = message ?: return@LaunchedEffect
        kotlinx.coroutines.delay(if (m.long || m.actionLabel != null) 5_000L else 3_000L)
        FilesMessages.dismiss(m.id)
    }
    AnimatedContent(
        targetState = message,
        modifier = modifier,
        transitionSpec = { (fadeIn() + slideInVertically { it / 2 }) togetherWith (fadeOut() + slideOutVertically { it / 2 }) },
        contentKey = { it?.id },
        label = "files-message",
    ) { m ->
        if (m == null) Box(Modifier) else FilesSnackbar(
            m.text, m.actionLabel,
            { m.action?.invoke(); FilesMessages.dismiss(m.id) },
            Modifier.padding(horizontal = 20.dp),
            onDismiss = { FilesMessages.dismiss(m.id) },
        )
    }
}
