package com.cyberav3s.feature.apk.impl

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.util.LruCache
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.feature.apk.api.AppDetailsRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppsUiState(
    val loading: Boolean = true,
    val apps: List<InstalledApp> = emptyList(),
    val showSystem: Boolean = false,
) {
    val visible: List<InstalledApp> get() = if (showSystem) apps else apps.filterNot { it.isSystem }
}

@HiltViewModel
class InstalledAppsViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {
    private val _state = MutableStateFlow(InstalledAppsUiState())
    val state: StateFlow<InstalledAppsUiState> = _state.asStateFlow()
    private val icons = LruCache<String, Bitmap>(120)

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { InstalledApps.list(context) }
            _state.update { it.copy(loading = false, apps = apps) }
        }
    }

    fun toggleSystem() = _state.update { it.copy(showSystem = !it.showSystem) }

    suspend fun icon(pkg: String): Bitmap? = icons[pkg] ?: withContext(Dispatchers.IO) {
        InstalledApps.icon(context, pkg)?.also { icons.put(pkg, it) }
    }
}

sealed interface AppDetailsUiState {
    data object Loading : AppDetailsUiState
    data object Gone : AppDetailsUiState
    data class Ready(val app: InstalledApp, val icon: Bitmap?, val groups: List<PermissionGroup>, val saving: Boolean = false) : AppDetailsUiState
}

sealed interface AppDetailsEvent {
    data class Saved(val path: String) : AppDetailsEvent
    data object SaveFailed : AppDetailsEvent
}

@HiltViewModel
class AppDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val packageName: String = savedStateHandle.toRoute<AppDetailsRoute>().packageName
    private val _state = MutableStateFlow<AppDetailsUiState>(AppDetailsUiState.Loading)
    val state: StateFlow<AppDetailsUiState> = _state.asStateFlow()
    private val _events = Channel<AppDetailsEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val ready = withContext(Dispatchers.IO) {
                InstalledApps.get(context, packageName)?.let { app ->
                    AppDetailsUiState.Ready(app, InstalledApps.icon(context, packageName, 192), InstalledApps.permissions(context, packageName))
                }
            }
            _state.value = ready ?: AppDetailsUiState.Gone
        }
    }

    fun saveApk() {
        val s = _state.value as? AppDetailsUiState.Ready ?: return
        val src = s.app.apkPath?.let(::File)?.takeIf { it.canRead() } ?: run { viewModelScope.launch { _events.send(AppDetailsEvent.SaveFailed) }; return }
        _state.value = s.copy(saving = true)
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Files").apply { mkdirs() }
                    val base = listOfNotNull(s.app.label, s.app.versionName).joinToString("_").replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    var target = File(dir, "$base.apk"); var n = 1
                    while (target.exists()) target = File(dir, "$base (${n++}).apk")
                    src.copyTo(target)
                    android.media.MediaScannerConnection.scanFile(context, arrayOf(target.path), null, null)
                    target.path
                }.getOrNull()
            }
            _state.update { (it as? AppDetailsUiState.Ready)?.copy(saving = false) ?: it }
            _events.send(if (out != null) AppDetailsEvent.Saved(out) else AppDetailsEvent.SaveFailed)
        }
    }
}
