package com.cyberav3s.feature.video.impl

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.OnPictureInPictureModeChangedProvider
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import com.cyberav3s.core.designsystem.R as DsR
import com.cyberav3s.core.media.PipRegistry

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private const val ACTION_PLAY_PAUSE = "com.cyberav3s.files.video.PIP_PLAY_PAUSE"
private const val ACTION_PREV = "com.cyberav3s.files.video.PIP_PREV"
private const val ACTION_NEXT = "com.cyberav3s.files.video.PIP_NEXT"

@SuppressLint("WrongConstant")
@Composable
internal fun rememberPip(
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPipModeChanged: (Boolean) -> Unit,
): () -> Boolean {
    val context = LocalContext.current
    val activity = context.findActivity()
    val playPause by rememberUpdatedState(onPlayPause)
    val prev by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val modeChanged by rememberUpdatedState(onPipModeChanged)

    fun params(): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        fun action(icon: Int, title: String, code: Int, name: String) = RemoteAction(
            Icon.createWithResource(context, icon), title, title,
            PendingIntent.getBroadcast(context, code, Intent(name).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        )
        val ratio = Rational(PIP_WIDTH, PIP_HEIGHT)
        return PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(
                action(DsR.drawable.ic_prev, "Previous", 1, ACTION_PREV),
                action(if (isPlaying) DsR.drawable.ic_pause else DsR.drawable.ic_play, if (isPlaying) "Pause" else "Play", 2, ACTION_PLAY_PAUSE),
                action(DsR.drawable.ic_next, "Next", 3, ACTION_NEXT),
            ))
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(isPlaying) }
            .build()
    }

    DisposableEffect(activity, isPlaying, videoWidth, videoHeight) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) params()?.let { runCatching { activity?.setPictureInPictureParams(it) } }
        onDispose {}
    }

    val enter: () -> Boolean = {
        val p = params()
        activity != null && p != null && runCatching { activity.enterPictureInPictureMode(p) }.getOrDefault(false)
    }

    DisposableEffect(isPlaying) {
        PipRegistry.onUserLeaveHint = if (isPlaying && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) ({ enter() }) else null
        onDispose { PipRegistry.onUserLeaveHint = null }
    }

    DisposableEffect(activity) {
        val provider = activity as? OnPictureInPictureModeChangedProvider
        val listener = Consumer<androidx.core.app.PictureInPictureModeChangedInfo> { modeChanged(it.isInPictureInPictureMode) }
        provider?.addOnPictureInPictureModeChangedListener(listener)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) { ACTION_PLAY_PAUSE -> playPause(); ACTION_PREV -> prev(); ACTION_NEXT -> next() }
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter().apply { addAction(ACTION_PLAY_PAUSE); addAction(ACTION_PREV); addAction(ACTION_NEXT) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { provider?.removeOnPictureInPictureModeChangedListener(listener); runCatching { context.unregisterReceiver(receiver) } }
    }
    return enter
}
