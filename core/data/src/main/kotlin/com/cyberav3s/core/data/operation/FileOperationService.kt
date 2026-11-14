package com.cyberav3s.core.data.operation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.cyberav3s.core.data.R
import com.cyberav3s.core.model.OperationKind
import com.cyberav3s.core.model.OperationPhase
import com.cyberav3s.core.model.OperationState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@AndroidEntryPoint
class FileOperationService : Service() {
    @Inject lateinit var manager: FileOperationManager
    @Inject lateinit var userData: com.cyberav3s.core.data.repository.UserDataRepository
    @Inject lateinit var storageWarnings: StorageWarnings
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) manager.cancel()
        createChannel()
        val initial = build(manager.state.value)
        if (Build.VERSION.SDK_INT >= 29) ServiceCompat.startForeground(this, NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIFICATION_ID, initial)

        scope.launch {
            val showProgress = runCatching { userData.userData.first().notificationsEnabled }.getOrDefault(true)
            if (!showProgress) getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, quiet())
            manager.state.collect { s ->
                if (s == null || s.phase != OperationPhase.Running) {
                    ServiceCompat.stopForeground(this@FileOperationService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    storageWarnings.check()
                    scope.cancel()
                } else if (showProgress) {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build(s))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.op_channel_name), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun quiet(): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_files).setContentTitle(getString(R.string.op_background))
        .setOngoing(true).setSilent(true).setPriority(NotificationCompat.PRIORITY_MIN).build()

    private fun build(s: OperationState?): Notification {
        val title = when (s?.kind) {
            OperationKind.Move -> getString(R.string.op_moving, s.currentItem, s.totalItems)
            OperationKind.Compress -> getString(R.string.op_notif_compressing, s.currentItem, s.totalItems)
            OperationKind.Extract -> getString(R.string.op_extracting, s.currentItem, s.totalItems)
            OperationKind.Copy, null -> getString(R.string.op_copying, s?.currentItem ?: 1, s?.totalItems ?: 1)
        }
        val cancel = PendingIntent.getService(
            this, 0, Intent(this, FileOperationService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_files)
            .setContentTitle(title)
            .setContentText(s?.currentName.orEmpty())
            .setProgress(100, ((s?.fraction ?: 0f) * 100).toInt(), s == null || s.bytesTotal == 0L)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .addAction(0, getString(R.string.op_cancel), cancel)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "file_operations"
        const val NOTIFICATION_ID = 1001
        const val ACTION_CANCEL = "com.cyberav3s.files.action.CANCEL_OPERATION"
    }
}
