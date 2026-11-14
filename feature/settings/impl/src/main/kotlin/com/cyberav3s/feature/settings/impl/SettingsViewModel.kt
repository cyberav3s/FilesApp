package com.cyberav3s.feature.settings.impl

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import com.cyberav3s.core.cloud.CloudAccount
import com.cyberav3s.core.cloud.DriveQuota
import com.cyberav3s.core.cloud.DriveRepository
import com.cyberav3s.core.cloud.GoogleAuth
import com.cyberav3s.core.data.repository.StoragePermissionRepository
import com.cyberav3s.core.data.repository.TrashRepository
import com.cyberav3s.core.data.repository.UserDataRepository
import com.cyberav3s.core.model.SortField
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.core.model.ThemeMode
import com.cyberav3s.core.model.Toggle
import com.cyberav3s.core.model.UserData
import com.cyberav3s.core.model.ViewMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val userData: UserData = UserData(),
    val hasStorageAccess: Boolean = false,
    val trashBytes: Long? = null,
    val cacheBytes: Long? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: UserDataRepository,
    private val permissions: StoragePermissionRepository,
    private val trash: TrashRepository,
    private val drive: DriveRepository,
    @ApplicationContext private val context: Context,
    googleAuth: GoogleAuth,
) : ViewModel() {
    val account: StateFlow<CloudAccount?> = googleAuth.account
    val driveConfigured: Boolean = googleAuth.isConfigured

    private val permissionTick = MutableStateFlow(permissions.hasAllFilesAccess())
    private val cacheBytes = MutableStateFlow<Long?>(null)
    private val _quota = MutableStateFlow<DriveQuota?>(null)
    val quota: StateFlow<DriveQuota?> = _quota.asStateFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        repo.userData, permissionTick, trash.observe().map { list -> list.sumOf { it.sizeBytes } }, cacheBytes,
    ) { data, access, trashBytes, cache -> SettingsUiState(data, access, trashBytes, cache) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init { measureCache() }

    fun refreshPermission() { permissionTick.value = permissions.hasAllFilesAccess() }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { repo.setThemeMode(mode) } }
    fun setShowHidden(value: Boolean) { viewModelScope.launch { repo.setShowHidden(value) } }
    fun setSortField(field: SortField) { viewModelScope.launch { repo.setDefaultSort(uiState.value.userData.defaultSort.copy(field = field)) } }
    fun setSortAscending(ascending: Boolean) { viewModelScope.launch { repo.setDefaultSort(uiState.value.userData.defaultSort.copy(ascending = ascending)) } }
    fun setRetention(days: Int) { viewModelScope.launch { repo.setTrashRetentionDays(days) } }
    fun setViewMode(mode: ViewMode) { viewModelScope.launch { repo.setViewMode(mode) } }
    fun setToggle(toggle: Toggle, value: Boolean) { viewModelScope.launch { repo.setToggle(toggle, value) } }

    fun emptyTrash() { viewModelScope.launch { runCatching { trash.emptyTrash() } } }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
                drive.clearCache()
                File(context.cacheDir, "remote").deleteRecursively()
                File(context.cacheDir, "shared").deleteRecursively()
            }
            measureCache()
        }
    }

    private fun measureCache() {
        viewModelScope.launch {
            cacheBytes.value = withContext(Dispatchers.IO) {
                val coil = runCatching { SingletonImageLoader.get(context).diskCache?.size ?: 0L }.getOrDefault(0L)
                coil + listOf("drive", "remote", "shared").sumOf { dirSize(File(context.cacheDir, it)) }
            }
        }
    }

    fun loadQuota() {
        if (account.value == null) return
        viewModelScope.launch { _quota.value = runCatching { drive.quota() }.getOrNull() }
    }

    private fun dirSize(f: File): Long = if (!f.exists()) 0 else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
