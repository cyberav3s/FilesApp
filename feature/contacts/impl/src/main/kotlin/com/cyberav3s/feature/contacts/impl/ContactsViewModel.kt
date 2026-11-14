package com.cyberav3s.feature.contacts.impl

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.docs.InvalidVCardException
import com.cyberav3s.core.docs.VCard
import com.cyberav3s.core.docs.VCardVersion
import com.cyberav3s.core.docs.VContact
import com.cyberav3s.feature.contacts.api.ContactsRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Conflict { Skip, Merge, KeepBoth }

data class ImportRequest(val indices: List<Int>, val accounts: List<ContactAccount>, val target: ContactAccount, val conflict: Conflict = Conflict.Merge)

data class ImportProgress(val done: Int, val total: Int, val current: String)
data class ImportResult(val imported: Int, val merged: Int, val skipped: Int, val failed: Int, val target: ContactAccount)

data class DuplicatePrompt(val index: Int, val existing: PhoneContact, val target: ContactAccount)

data class ContactsUiState(
    val name: String = "",
    val path: String = "",
    val loading: Boolean = true,
    val contacts: List<VContact> = emptyList(),
    val version: VCardVersion? = null,
    val broken: Int = 0,
    val corruptAcknowledged: Boolean = false,
    val unreadable: Boolean = false,
    val query: String? = null,
    val selection: Set<Int>? = null,
    val detail: Int? = null,
    val qr: Int? = null,
    val permissionFor: List<Int>? = null,
    val viewOnly: Boolean = false,
    val importSheet: ImportRequest? = null,
    val progress: ImportProgress? = null,
    val result: ImportResult? = null,
    val duplicate: DuplicatePrompt? = null,
    val confirmRemove: Boolean = false,
) {
    val showCorrupt: Boolean get() = !loading && (unreadable || (broken > 0 && !corruptAcknowledged))
    val totalEntries: Int get() = contacts.size + broken

    val visible: List<Int> get() {
        val q = query?.trim()?.lowercase().orEmpty()
        return contacts.indices.filter { i ->
            q.isEmpty() || contacts[i].let { c ->
                c.displayName.lowercase().contains(q) || c.phones.any { q.filter(Char::isDigit).let { d -> d.isNotEmpty() && it.value.filter(Char::isDigit).contains(d) } } ||
                    c.emails.any { it.value.lowercase().contains(q) } || c.organization?.lowercase()?.contains(q) == true
            }
        }
    }
}

sealed interface ContactsEvent {
    data class Share(val path: String) : ContactsEvent
    data class Saved(val path: String) : ContactsEvent
    data object RemoveFailed : ContactsEvent
    data object NeedsPermission : ContactsEvent
}

@HiltViewModel
class ContactsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val phone: PhoneContacts,
) : ViewModel() {
    private val file = File(savedStateHandle.toRoute<ContactsRoute>().path)
    private val _state = MutableStateFlow(ContactsUiState(name = file.name, path = file.absolutePath))
    val state: StateFlow<ContactsUiState> = _state.asStateFlow()
    private val _events = Channel<ContactsEvent>(Channel.BUFFERED)
    val events: Flow<ContactsEvent> = _events.receiveAsFlow()
    private var importJob: Job? = null

    init { load() }

    private fun load() = viewModelScope.launch {
        val parsed = withContext(Dispatchers.IO) {
            runCatching { VCard.parse(file.readText()) }
        }
        _state.update { s ->
            parsed.fold(
                onSuccess = { f -> s.copy(loading = false, contacts = f.contacts, version = f.version, broken = f.broken, unreadable = f.contacts.isEmpty() && f.broken > 0) },
                onFailure = { e -> s.copy(loading = false, unreadable = true, broken = if (e is InvalidVCardException) 1 else 0) },
            )
        }
    }

    fun acknowledgeCorrupt() = _state.update { it.copy(corruptAcknowledged = true) }
    fun setQuery(q: String?) = _state.update { it.copy(query = q) }
    fun openDetail(i: Int?) = _state.update { it.copy(detail = i, qr = null) }
    fun openQr(i: Int?) = _state.update { it.copy(qr = i) }

    fun back(): Boolean {
        val s = _state.value
        when {
            s.permissionFor != null -> _state.update { it.copy(permissionFor = null) }
            s.qr != null -> _state.update { it.copy(qr = null) }
            s.detail != null -> _state.update { it.copy(detail = null) }
            s.selection != null -> _state.update { it.copy(selection = null) }
            s.query != null -> _state.update { it.copy(query = null) }
            else -> return false
        }
        return true
    }

    fun toggle(i: Int) = _state.update { s ->
        val sel = (s.selection ?: emptySet()).let { if (i in it) it - i else it + i }
        s.copy(selection = sel.ifEmpty { null })
    }
    fun selectAll() = _state.update { it.copy(selection = it.visible.toSet()) }
    fun clearSelection() = _state.update { it.copy(selection = null) }

    fun askRemove() = _state.update { it.copy(confirmRemove = true) }
    fun dismissRemove() = _state.update { it.copy(confirmRemove = false) }

    fun removeSelected() {
        val s = _state.value; val sel = s.selection ?: return
        val keep = s.contacts.filterIndexed { i, _ -> i !in sel }
        _state.update { it.copy(confirmRemove = false) }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val tmp = File(file.parentFile, ".${file.name}.tmp")
                    tmp.writeText(VCard.write(keep, s.version ?: VCardVersion.V30))
                    if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
                }.isSuccess
            }
            if (ok) _state.update { it.copy(contacts = keep, selection = null, broken = 0) } else _events.trySend(ContactsEvent.RemoveFailed)
        }
    }

    fun share(indices: Collection<Int>) {
        val s = _state.value
        val cards = indices.sorted().mapNotNull(s.contacts::getOrNull).ifEmpty { return }
        viewModelScope.launch {
            val out = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                    val name = if (cards.size == 1) cards[0].displayName.toSafeName().ifEmpty { "contact" } else "contacts-${cards.size}"
                    File(dir, "$name.vcf").apply { writeText(VCard.write(cards, s.version ?: VCardVersion.V30)) }.absolutePath
                }.getOrNull()
            }
            out?.let { _events.trySend(ContactsEvent.Share(it)) }
        }
    }

    fun saveQr(index: Int, png: ByteArray) = viewModelScope.launch {
        val c = _state.value.contacts.getOrNull(index) ?: return@launch
        val out = withContext(Dispatchers.IO) {
            runCatching {
                val dir = file.parentFile ?: context.filesDir
                var t = File(dir, "${c.displayName.toSafeName().ifEmpty { "contact" }} QR.png"); var n = 1
                while (t.exists()) t = File(dir, "${c.displayName.toSafeName().ifEmpty { "contact" }} QR ($n).png").also { n++ }
                t.writeBytes(png)
                android.media.MediaScannerConnection.scanFile(context, arrayOf(t.absolutePath), null, null)
                t.absolutePath
            }.getOrNull()
        }
        out?.let { _events.trySend(ContactsEvent.Saved(it)) }
    }

    fun hasContactsPermission() = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
        .all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun requestImport(indices: List<Int>) {
        if (indices.isEmpty()) return
        if (!hasContactsPermission()) { _state.update { it.copy(permissionFor = indices) }; return }
        viewModelScope.launch {
            val accounts = withContext(Dispatchers.IO) { runCatching { phone.googleAccounts() }.getOrDefault(emptyList()) }
            val all = listOf(ContactAccount(null, null)) + accounts
            _state.update { it.copy(permissionFor = null, importSheet = ImportRequest(indices, all, all.first())) }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        val pending = _state.value.permissionFor ?: return
        if (granted) requestImport(pending) else _events.trySend(ContactsEvent.NeedsPermission)
    }

    fun viewOnly() = _state.update { it.copy(permissionFor = null, viewOnly = true) }

    fun setTarget(a: ContactAccount) = _state.update { s -> s.copy(importSheet = s.importSheet?.copy(target = a)) }
    fun setConflict(c: Conflict) = _state.update { s -> s.copy(importSheet = s.importSheet?.copy(conflict = c)) }
    fun dismissSheet() = _state.update { it.copy(importSheet = null) }

    fun startImport() {
        val req = _state.value.importSheet ?: return
        _state.update { it.copy(importSheet = null) }
        if (req.indices.size == 1) {
            viewModelScope.launch {
                val existing = withContext(Dispatchers.IO) { runCatching { phone.all() }.getOrDefault(emptyList()) }
                val c = _state.value.contacts.getOrNull(req.indices[0]) ?: return@launch
                val dup = existing.firstOrNull { it.contact.sameAs(c) }
                if (dup != null) _state.update { it.copy(duplicate = DuplicatePrompt(req.indices[0], dup, req.target)) }
                else runImport(req, existing)
            }
        } else runImport(req, null)
    }

    fun resolveDuplicate(choice: Conflict?) {
        val d = _state.value.duplicate ?: return
        _state.update { it.copy(duplicate = null) }
        if (choice == null) return
        runImport(ImportRequest(listOf(d.index), emptyList(), d.target, choice), listOf(d.existing), forceDuplicate = true)
    }

    private fun runImport(req: ImportRequest, knownExisting: List<PhoneContact>?, forceDuplicate: Boolean = false) {
        importJob?.cancel()
        importJob = viewModelScope.launch {
            val cards = req.indices.mapNotNull(_state.value.contacts::getOrNull)
            var imported = 0; var merged = 0; var skipped = 0; var failed = 0
            _state.update { it.copy(progress = ImportProgress(0, cards.size, cards.firstOrNull()?.displayName.orEmpty())) }
            try {
                withContext(Dispatchers.IO) {
                    val existing = (knownExisting ?: runCatching { phone.all() }.getOrDefault(emptyList())).toMutableList()
                    cards.forEachIndexed { i, c ->
                        ensureActive()
                        _state.update { it.copy(progress = ImportProgress(i, cards.size, c.displayName)) }
                        val dup = if (forceDuplicate) existing.firstOrNull() else existing.firstOrNull { it.contact.sameAs(c) }
                        when {
                            dup == null || req.conflict == Conflict.KeepBoth -> if (phone.insert(c, req.target)) imported++ else failed++
                            req.conflict == Conflict.Skip -> skipped++
                            dup.rawContactId < 0 -> skipped++
                            else -> if (phone.merge(dup, c)) merged++ else failed++
                        }
                        if (dup == null) existing += PhoneContact(-1, -1, c)
                    }
                }
            } finally {
                _state.update {
                    it.copy(progress = null, selection = null, result = ImportResult(imported, merged, skipped, failed, req.target))
                }
            }
        }
    }

    fun cancelImport() { importJob?.cancel() }
    fun dismissResult() = _state.update { it.copy(result = null, detail = null) }
}

internal fun String.toSafeName() = replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "").trim().take(80)
