package com.cyberav3s.feature.contacts.impl

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.docs.VCard
import com.cyberav3s.core.docs.VCardVersion
import com.cyberav3s.feature.contacts.api.ContactsExportRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ExportUiState(
    val loading: Boolean = true,
    val hasPermission: Boolean = false,
    val contacts: List<PhoneContact> = emptyList(),
    val selection: Set<Long> = emptySet(),
    val sheet: Boolean = false,
    val version: VCardVersion = VCardVersion.V30,
    val fileName: String? = null,
    val busy: Boolean = false,
) {
    val effectiveName: String get() = (fileName ?: "contacts-${selection.size}").removeSuffix(".vcf") + ".vcf"
}

@HiltViewModel
class ContactsExportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val phone: PhoneContacts,
) : ViewModel() {
    private val folder = File(savedStateHandle.toRoute<ContactsExportRoute>().folder)
    private val _state = MutableStateFlow(ExportUiState())
    val state: StateFlow<ExportUiState> = _state.asStateFlow()
    private val _saved = Channel<String?>(Channel.BUFFERED)
    val saved: Flow<String?> = _saved.receiveAsFlow()

    init { reload() }

    fun reload() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        _state.update { it.copy(hasPermission = granted, loading = granted) }
        if (!granted) return
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { runCatching { phone.all(withPhotos = true) }.getOrDefault(emptyList()) }
            _state.update { it.copy(loading = false, contacts = all, selection = all.map(PhoneContact::contactId).toSet()) }
        }
    }

    fun toggle(id: Long) = _state.update { s -> s.copy(selection = if (id in s.selection) s.selection - id else s.selection + id) }
    fun toggleAll() = _state.update { s -> s.copy(selection = if (s.selection.size == s.contacts.size) emptySet() else s.contacts.map(PhoneContact::contactId).toSet()) }
    fun showSheet(show: Boolean) = _state.update { it.copy(sheet = show) }
    fun setVersion(v: VCardVersion) = _state.update { it.copy(version = v) }
    fun setName(n: String) = _state.update { it.copy(fileName = n) }

    fun create() {
        val s = _state.value
        val cards = s.contacts.filter { it.contactId in s.selection }.map(PhoneContact::contact)
        if (cards.isEmpty()) return
        _state.update { it.copy(busy = true, sheet = false) }
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching {
                    val base = s.effectiveName.toSafeName().removeSuffix(".vcf").ifEmpty { "contacts" }
                    var f = File(folder, "$base.vcf"); var n = 1
                    while (f.exists()) f = File(folder, "$base ($n).vcf").also { n++ }
                    f.writeText(VCard.write(cards, s.version))
                    MediaScannerConnection.scanFile(context, arrayOf(f.absolutePath), null, null)
                    f.absolutePath
                }.getOrNull()
            }
            _state.update { it.copy(busy = false) }
            _saved.trySend(out)
        }
    }
}
