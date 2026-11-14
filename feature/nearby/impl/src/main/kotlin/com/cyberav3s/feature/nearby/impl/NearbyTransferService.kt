package com.cyberav3s.feature.nearby.impl

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.cyberav3s.core.data.R as DataR

@AndroidEntryPoint
class NearbyTransferService : Service() {
    @Inject lateinit var manager: NearbyManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) manager.cancelTransfer()
        createChannel()
        val transfer = manager.state.value.transfer
        val initial = build(transfer)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(this, ONGOING_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(ONGOING_ID, initial)
        }
        if (transfer == null || transfer.finished) { finish(transfer); return START_NOT_STICKY }
        if (!started) {
            started = true
            acquireWakeLock()
            scope.launch {
                manager.state.map { it.transfer }.distinctUntilChanged().collect { t ->
                    if (t == null || t.finished) finish(t)
                    else getSystemService(NotificationManager::class.java).notify(ONGOING_ID, build(t))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    private fun finish(t: Transfer?) {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (t != null && t.files.isNotEmpty() && t.phase != TransferPhase.Cancelled && !appInForeground() && canNotify()) {
            getSystemService(NotificationManager::class.java).notify(DONE_ID, buildDone(t))
        }
        releaseWakeLock()
        stopSelf()
    }

    private fun build(t: Transfer?): Notification {
        val title = when {
            t == null -> getString(R.string.nearby_title)
            t.direction == TransferDirection.Send -> getString(R.string.nearby_sending_to, t.peerName)
            else -> getString(R.string.nearby_receiving_from, t.peerName)
        }
        val done = t?.files?.count { it.status == FileStatus.Done } ?: 0
        val total = t?.files?.size ?: 0
        val fraction = if (t != null && t.totalBytes > 0) t.doneBytes.toFloat() / t.totalBytes else 0f
        val cancel = PendingIntent.getService(
            this, 0, Intent(this, NearbyTransferService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(DataR.drawable.ic_stat_files)
            .setContentTitle(title)
            .setContentText(if (total > 0) getString(R.string.nearby_notif_progress, done, total) else getString(R.string.nearby_connecting))
            .setProgress(100, (fraction * 100).toInt(), total == 0)
            .setContentIntent(openApp())
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.nearby_cancel_transfer), cancel)
            .build()
    }

    private fun buildDone(t: Transfer): Notification {
        val ok = t.files.count { it.status == FileStatus.Done }
        val text = when {
            t.phase == TransferPhase.Done && t.direction == TransferDirection.Receive -> resources.getQuantityString(R.plurals.nearby_notif_received, ok, ok, t.peerName)
            t.phase == TransferPhase.Done -> resources.getQuantityString(R.plurals.nearby_notif_sent, ok, ok, t.peerName)
            else -> getString(R.string.nearby_summary_failed, ok, t.files.size)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(DataR.drawable.ic_stat_files)
            .setContentTitle(getString(if (t.phase == TransferPhase.Done) R.string.nearby_notif_done_title else R.string.nearby_notif_failed_title))
            .setContentText(text)
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
    }

    private fun openApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
        PendingIntent.getActivity(this, 1, it.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun appInForeground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private fun canNotify() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.nearby_channel_name), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Files:NearbyTransfer").apply {
            setReferenceCounted(false)
            acquire(MAX_WAKE_MILLIS)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "nearby_transfers"
        private const val ONGOING_ID = 2001
        private const val DONE_ID = 2002
        private const val ACTION_CANCEL = "com.cyberav3s.files.action.CANCEL_NEARBY_TRANSFER"
        private const val MAX_WAKE_MILLIS = 60 * 60 * 1000L

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, NearbyTransferService::class.java)) }
        }
    }
}
