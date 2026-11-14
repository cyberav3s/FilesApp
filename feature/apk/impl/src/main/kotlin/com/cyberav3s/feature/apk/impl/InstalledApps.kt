package com.cyberav3s.feature.apk.impl

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import java.io.File

data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val sizeBytes: Long,
    val installedMillis: Long,
    val updatedMillis: Long,
    val isSystem: Boolean,
    val apkPath: String?,
)

internal object InstalledApps {

    @Suppress("DEPRECATION")
    fun list(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packages = (if (Build.VERSION.SDK_INT >= 33) pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
        else pm.queryIntentActivities(launcher, 0)).map { it.activityInfo.packageName }.distinct().filter { it != context.packageName }
        return packages.mapNotNull { pkg -> runCatching { info(pm, pkg) }.getOrNull()?.let { toApp(pm, it) } }
            .sortedBy { it.label.lowercase() }
    }

    fun get(context: Context, pkg: String): InstalledApp? =
        runCatching { toApp(context.packageManager, info(context.packageManager, pkg)) }.getOrNull()

    @Suppress("DEPRECATION")
    fun permissions(context: Context, pkg: String): List<PermissionGroup> = runCatching {
        val pm = context.packageManager
        val pi = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        else pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
        ApkViewModel.groupsOf(pi.requestedPermissions.orEmpty().toList())
    }.getOrDefault(emptyList())

    fun icon(context: Context, pkg: String, px: Int = 144): Bitmap? =
        runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(px, px) }.getOrNull()

    @Suppress("DEPRECATION")
    private fun info(pm: PackageManager, pkg: String): PackageInfo =
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) else pm.getPackageInfo(pkg, 0)

    private fun toApp(pm: PackageManager, pi: PackageInfo): InstalledApp? {
        val app = pi.applicationInfo ?: return null
        val apks = listOfNotNull(app.sourceDir) + app.splitSourceDirs.orEmpty()
        return InstalledApp(
            packageName = pi.packageName,
            label = pm.getApplicationLabel(app).toString(),
            versionName = pi.versionName,
            sizeBytes = apks.sumOf { File(it).length() },
            installedMillis = pi.firstInstallTime,
            updatedMillis = pi.lastUpdateTime,
            isSystem = app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
            apkPath = app.sourceDir,
        )
    }
}
