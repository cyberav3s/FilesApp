package com.cyberav3s.core.data.operation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.cyberav3s.core.data.R
import com.cyberav3s.core.data.repository.UserDataRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Singleton
class StorageWarnings @Inject constructor(
    @ApplicationContext private val context: Context,
    private val userData: UserDataRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { context.getSharedPreferences("storage_warnings", Context.MODE_PRIVATE) }

    fun check() {
        scope.launch {
            if (!runCatching { userData.userData.first().storageWarnings }.getOrDefault(false)) return@launch
            val stat = runCatching { StatFs(Environment.getExternalStorageDirectory().path) }.getOrNull() ?: return@launch
            val total = stat.totalBytes.takeIf { it > 0 } ?: return@launch
            val free = stat.availableBytes
            if (free.toDouble() / total >= THRESHOLD) return@launch
            val now = System.currentTimeMillis()
            if (now - prefs.getLong(KEY_LAST, 0) < DAY) return@launch
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return@launch
            notify(free, total)
            prefs.edit().putLong(KEY_LAST, now).apply()
        }
    }

    private fun notify(free: Long, total: Long) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.storage_channel_name), NotificationManager.IMPORTANCE_DEFAULT))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val percent = (free * 100 / total).toInt()
        nm.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_files)
                .setContentTitle(context.getString(R.string.storage_low_title))
                .setContentText(context.getString(R.string.storage_low_body, percent))
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }

    private companion object {
        const val THRESHOLD = 0.10
        const val DAY = 24L * 60 * 60 * 1000
        const val KEY_LAST = "last_notified"
        const val CHANNEL = "storage_warnings"
        const val NOTIFICATION_ID = 1201
    }
}
