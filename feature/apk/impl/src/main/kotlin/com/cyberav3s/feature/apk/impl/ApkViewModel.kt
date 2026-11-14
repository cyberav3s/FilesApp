package com.cyberav3s.feature.apk.impl

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.feature.apk.api.ApkRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PermissionGroup { Location, Camera, Microphone, Contacts, Phone, Sms, Calendar, Storage, Body, Network, Notifications, Bluetooth, Other }

data class ApkInfo(
    val label: String,
    val packageName: String,
    val versionName: String?,
    val sizeBytes: Long,
    val icon: Bitmap?,
    val groups: List<PermissionGroup>,
    val minSdk: Int?,
    val versionCode: Long = 0,
)

enum class InstallFailure { Conflict, Incompatible, Storage, Invalid, Blocked, Other }

sealed interface ApkUiState {
    data object Loading : ApkUiState
    data object Unreadable : ApkUiState
    data class Details(
        val info: ApkInfo,
        val askUnknownSources: Boolean = false,
        val installing: Boolean = false,
        val progress: Float = 0f,
        val permissionStillOff: Boolean = false,
        val waitingForSystem: Boolean = false,
    ) : ApkUiState
    data class Installed(val info: ApkInfo) : ApkUiState
    data class Failed(val info: ApkInfo, val reason: InstallFailure, val detail: String?) : ApkUiState
}

@HiltViewModel
class ApkViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val file = File(savedStateHandle.toRoute<ApkRoute>().path)
    val fileName: String = file.name
    val filePath: String = file.path
    private val _state = MutableStateFlow<ApkUiState>(ApkUiState.Loading)
    val state: StateFlow<ApkUiState> = _state.asStateFlow()
    private var receiver: BroadcastReceiver? = null
    private val action = "com.cyberav3s.files.INSTALL_STATUS.${System.nanoTime()}"

    init {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { runCatching { read() }.getOrNull() }
            _state.value = info?.let { ApkUiState.Details(it) } ?: ApkUiState.Unreadable
        }
    }

    @Suppress("DEPRECATION")
    private fun read(): ApkInfo? {
        val pm = context.packageManager
        val flags = PackageManager.GET_PERMISSIONS
        val pi: PackageInfo = (if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(flags.toLong()))
        else pm.getPackageArchiveInfo(file.path, flags)) ?: return null
        val app = pi.applicationInfo ?: return null
        app.sourceDir = file.path; app.publicSourceDir = file.path
        val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrNull() ?: pi.packageName
        val icon = runCatching { pm.getApplicationIcon(app).toBitmap(192, 192) }.getOrNull()
        return ApkInfo(
            label, pi.packageName, pi.versionName, file.length(), icon,
            groupsOf(pi.requestedPermissions.orEmpty().toList()),
            if (Build.VERSION.SDK_INT >= 24) app.minSdkVersion else null,
            if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong(),
        )
    }

    private var sentToSettings = false

    fun install() {
        val s = _state.value as? ApkUiState.Details ?: (_state.value as? ApkUiState.Failed)?.let { ApkUiState.Details(it.info) } ?: return
        if (!context.packageManager.canRequestPackageInstalls()) { _state.value = s.copy(askUnknownSources = true); return }
        if (!file.canRead()) { _state.value = ApkUiState.Failed(s.info, InstallFailure.Invalid, null); return }
        _state.value = s.copy(installing = true, progress = 0f, askUnknownSources = false, permissionStillOff = false)
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { commit() }.isSuccess }
            if (!ok) systemInstaller(s.info)
        }
    }

    fun dismissUnknownSources() = _state.update { (it as? ApkUiState.Details)?.copy(askUnknownSources = false) ?: it }

    fun openedSettings() { sentToSettings = true }

    fun onResume() {
        val s = _state.value as? ApkUiState.Details ?: return
        if (s.waitingForSystem) {
            _state.value = if (isInstalled(s.info)) ApkUiState.Installed(s.info) else s.copy(waitingForSystem = false, installing = false)
            return
        }
        if (!sentToSettings) return
        sentToSettings = false
        if (context.packageManager.canRequestPackageInstalls()) install()
        else _state.value = s.copy(askUnknownSources = false, permissionStillOff = true)
    }

    private fun systemInstaller(info: ApkInfo) {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        _state.value = if (runCatching { context.startActivity(intent) }.isSuccess) ApkUiState.Details(info, installing = true, progress = 0.9f, waitingForSystem = true)
        else ApkUiState.Failed(info, InstallFailure.Other, null)
    }

    @Suppress("DEPRECATION")
    private fun isInstalled(info: ApkInfo): Boolean = runCatching {
        val pi = context.packageManager.getPackageInfo(info.packageName, 0)
        (if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else pi.versionCode.toLong()) >= info.versionCode
    }.getOrDefault(false)

    private fun commit() {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            file.inputStream().use { input ->
                session.openWrite("base.apk", 0, file.length()).use { out ->
                    val buf = ByteArray(256 * 1024); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        val p = done.toFloat() / file.length().coerceAtLeast(1)
                        _state.update { (it as? ApkUiState.Details)?.copy(progress = p * 0.9f) ?: it }
                    }
                    session.fsync(out)
                }
            }
            registerReceiver()
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, id, Intent(action).setPackage(context.packageName), flags)
            session.commit(pending.intentSender)
        }
    }

    private fun registerReceiver() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val info = currentInfo() ?: return
                when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val confirm = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT))
                        val started = confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) }.isSuccess } ?: false
                        if (!started) systemInstaller(info)
                    }
                    PackageInstaller.STATUS_SUCCESS -> _state.value = ApkUiState.Installed(info)
                    PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = ApkUiState.Details(info)
                    else -> _state.value = ApkUiState.Failed(info, failureOf(status), intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
                }
            }
        }
        receiver = r
        ContextCompat.registerReceiver(context, r, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun currentInfo(): ApkInfo? = when (val s = _state.value) {
        is ApkUiState.Details -> s.info; is ApkUiState.Installed -> s.info; is ApkUiState.Failed -> s.info; else -> null
    }

    fun launchIntent(): Intent? = currentInfo()?.let { context.packageManager.getLaunchIntentForPackage(it.packageName) }

    override fun onCleared() {
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        super.onCleared()
    }

    companion object {
        fun failureOf(status: Int) = when (status) {
            PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallFailure.Conflict
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallFailure.Incompatible
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallFailure.Storage
            PackageInstaller.STATUS_FAILURE_INVALID -> InstallFailure.Invalid
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallFailure.Blocked
            else -> InstallFailure.Other
        }

        fun groupsOf(perms: List<String>): List<PermissionGroup> = perms.mapNotNull { p ->
            when {
                p.endsWith("LOCATION") -> PermissionGroup.Location
                p == Manifest.permission.CAMERA -> PermissionGroup.Camera
                p == Manifest.permission.RECORD_AUDIO -> PermissionGroup.Microphone
                p.contains("CONTACTS") || p == "android.permission.GET_ACCOUNTS" -> PermissionGroup.Contacts
                p.contains("CALL_LOG") || p.contains("PHONE_STATE") || p == "android.permission.CALL_PHONE" || p.contains("PHONE_NUMBERS") -> PermissionGroup.Phone
                p.contains("SMS") || p.contains("MMS") -> PermissionGroup.Sms
                p.contains("CALENDAR") -> PermissionGroup.Calendar
                p.contains("EXTERNAL_STORAGE") || p.startsWith("android.permission.READ_MEDIA") -> PermissionGroup.Storage
                p.contains("BODY_SENSORS") || p == "android.permission.ACTIVITY_RECOGNITION" -> PermissionGroup.Body
                p == Manifest.permission.INTERNET || p == "android.permission.ACCESS_NETWORK_STATE" -> PermissionGroup.Network
                p == "android.permission.POST_NOTIFICATIONS" -> PermissionGroup.Notifications
                p.startsWith("android.permission.BLUETOOTH") || p == "android.permission.NEARBY_WIFI_DEVICES" -> PermissionGroup.Bluetooth
                p.startsWith("android.permission.") -> null
                else -> PermissionGroup.Other
            }
        }.distinct().sorted()
    }
}
