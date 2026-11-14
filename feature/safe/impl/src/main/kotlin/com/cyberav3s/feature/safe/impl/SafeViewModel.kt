package com.cyberav3s.feature.safe.impl

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.security.ImportResult
import com.cyberav3s.core.security.SafeItem
import com.cyberav3s.core.security.UnlockResult
import com.cyberav3s.core.security.VaultManager
import com.cyberav3s.core.security.VaultProgress
import com.cyberav3s.core.security.VaultRepository
import com.cyberav3s.core.security.VaultState
import com.cyberav3s.feature.safe.api.SafeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface PinPrompt {
    data class Create(val confirming: Boolean = false, val mismatch: Boolean = false) : PinPrompt
    data class Enter(val attemptsLeft: Int? = null, val lockedUntilMillis: Long = 0, val keyLost: Boolean = false) : PinPrompt
    data class Change(val step: ChangeStep, val error: ChangeError? = null) : PinPrompt
}

enum class ChangeStep { Current, New, Confirm }
enum class ChangeError { WrongCurrent, Mismatch }

sealed interface SafeOverlay {
    data object Menu : SafeOverlay
    data class Options(val item: SafeItem) : SafeOverlay
    data class ConfirmDelete(val ids: List<String>) : SafeOverlay
    data class ConfirmReset(val hiddenCount: Int) : SafeOverlay
    data object OfferBiometric : SafeOverlay
    data object NewFolder : SafeOverlay
}

enum class BiometricPurpose { Unlock, Enroll }

data class SafeProgress(val restoring: Boolean, val progress: VaultProgress?)

data class SafeUiState(
    val loading: Boolean = true,
    val prompt: PinPrompt? = null,
    val enteredDigits: Int = 0,
    val verifying: Boolean = false,
    val items: List<SafeItem> = emptyList(),
    val path: List<SafeItem> = emptyList(),
    val childCounts: Map<String, Int> = emptyMap(),
    val selection: Set<String> = emptySet(),
    val overlay: SafeOverlay? = null,
    val progress: SafeProgress? = null,
    val nowMillis: Long = System.currentTimeMillis(),
    val biometricEnabled: Boolean = false,
    val biometricAvailable: Boolean = false,
    val fingerprintOn: Boolean = false,
) {
    val unlocked: Boolean get() = !loading && prompt == null
    val targets: List<String> get() = selection.toList()
}

sealed interface SafeAction {
    data class Digit(val digit: Int) : SafeAction
    data object Backspace : SafeAction
    data class Open(val item: SafeItem) : SafeAction
    data class Toggle(val item: SafeItem) : SafeAction
    data object ClearSelection : SafeAction
    data object Up : SafeAction
    data object SelectAll : SafeAction
    data class ShowOptions(val item: SafeItem) : SafeAction
    data object ShowMenu : SafeAction
    data object Dismiss : SafeAction
    data class Restore(val ids: List<String>) : SafeAction
    data class RequestDelete(val ids: List<String>) : SafeAction
    data object ConfirmDelete : SafeAction
    data object AddFiles : SafeAction
    data object NewFolder : SafeAction
    data class CreateFolder(val name: String) : SafeAction
    data class Picked(val sources: List<String>) : SafeAction
    data object CancelProgress : SafeAction
    data object ChangePin : SafeAction
    data object CancelChangePin : SafeAction
    data object LockNow : SafeAction
    data object RequestReset : SafeAction
    data object ConfirmReset : SafeAction
    data class UseBiometric(val automatic: Boolean = false) : SafeAction
    data object ToggleBiometric : SafeAction
    data object AcceptBiometricOffer : SafeAction
    data class BiometricSucceeded(val purpose: BiometricPurpose, val cipher: javax.crypto.Cipher) : SafeAction
}

sealed interface SafeEvent {
    data class OpenFile(val item: FileItem) : SafeEvent
    data object LaunchPicker : SafeEvent
    data object Close : SafeEvent
    data class Imported(val result: ImportResult) : SafeEvent
    data class Restored(val count: Int, val failed: Int) : SafeEvent
    data object PinChanged : SafeEvent
    data object OpenFailed : SafeEvent
    data class Authenticate(val purpose: BiometricPurpose, val cipher: javax.crypto.Cipher) : SafeEvent
    data object BiometricInvalidated : SafeEvent
    data class BiometricToggled(val enabled: Boolean) : SafeEvent
}

@HiltViewModel
class SafeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val vault: VaultManager,
    private val repository: VaultRepository,
) : ViewModel() {

    private val route: SafeRoute = savedStateHandle.toRoute()
    private val handle = savedStateHandle

    private data class Local(
        val confirming: Boolean = false,
        val mismatch: Boolean = false,
        val attemptsLeft: Int? = null,
        val keyLost: Boolean = false,
        val change: PinPrompt.Change? = null,
        val digits: Int = 0,
        val verifying: Boolean = false,
        val selection: Set<String> = emptySet(),
        val overlay: SafeOverlay? = null,
        val progress: SafeProgress? = null,
        val now: Long = System.currentTimeMillis(),
        val folderStack: List<String> = emptyList(),
    )

    private val local = MutableStateFlow(Local())
    private val _events = Channel<SafeEvent>(Channel.BUFFERED)
    val events: Flow<SafeEvent> = _events.receiveAsFlow()

    private val entry = CharArray(VaultManager.PIN_LENGTH)
    private var firstPin: CharArray? = null
    private var currentPin: CharArray? = null
    private var newPin: CharArray? = null

    private var pendingImport: List<String> =
        if (handle.get<Boolean>(KEY_CONSUMED) == true) emptyList() else route.importPaths
    private var pendingParent: String? = null
    private var job: Job? = null
    private var hiddenCount = 0
    private var autoPrompted = false

    private fun biometricAvailable(): Boolean =
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    val uiState: StateFlow<SafeUiState> = combine(vault.state, repository.items, local, vault.biometricEnabled) { vs, items, l, bio ->
        val prompt: PinPrompt? = when (vs) {
            VaultState.Loading -> null
            VaultState.NotSetUp -> PinPrompt.Create(l.confirming, l.mismatch)
            is VaultState.Locked -> PinPrompt.Enter(l.attemptsLeft, vs.lockedUntilMillis, l.keyLost)
            VaultState.Unlocked -> l.change
        }
        val byId = items.associateBy { it.id }
        val path = l.folderStack.takeWhile { it in byId }.map { byId.getValue(it) }
        val here = items.filter { it.parentId == path.lastOrNull()?.id }
        SafeUiState(
            loading = vs == VaultState.Loading, prompt = prompt, enteredDigits = l.digits, verifying = l.verifying,
            items = here, path = path, childCounts = items.groupingBy { it.parentId.orEmpty() }.eachCount(),
            selection = l.selection.intersect(here.map { it.id }.toSet()),
            overlay = l.overlay, progress = l.progress, nowMillis = l.now,
            biometricEnabled = bio && vs is VaultState.Locked, biometricAvailable = biometricAvailable() || bio, fingerprintOn = bio,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SafeUiState())

    init {
        viewModelScope.launch { repository.count.collect { hiddenCount = it } }
        viewModelScope.launch {
            vault.state.collectLatest { s ->
                if (s is VaultState.Locked && s.lockedUntilMillis > System.currentTimeMillis()) {
                    while (isActive && System.currentTimeMillis() < s.lockedUntilMillis) {
                        local.update { it.copy(now = System.currentTimeMillis()) }
                        delay(1_000)
                    }
                    vault.refresh()
                    local.update { it.copy(now = System.currentTimeMillis(), attemptsLeft = null) }
                }
            }
        }
        if (vault.isUnlocked) runPendingImport()
    }

    fun onAction(a: SafeAction) {
        when (a) {
            is SafeAction.Digit -> digit(a.digit)
            SafeAction.Backspace -> backspace()
            is SafeAction.Open -> open(a.item)
            is SafeAction.Toggle -> local.update { l -> l.copy(selection = l.selection.toggle(a.item.id)) }
            SafeAction.ClearSelection -> local.update { it.copy(selection = emptySet()) }
            SafeAction.Up -> local.update { it.copy(folderStack = it.folderStack.dropLast(1), selection = emptySet()) }
            SafeAction.SelectAll -> local.update { l ->
                val all = uiState.value.items.map { it.id }.toSet()
                l.copy(selection = if (l.selection.containsAll(all)) emptySet() else all)
            }
            is SafeAction.ShowOptions -> local.update { it.copy(overlay = SafeOverlay.Options(a.item)) }
            SafeAction.ShowMenu -> local.update { it.copy(overlay = SafeOverlay.Menu) }
            SafeAction.Dismiss -> {
                val wasOffer = local.value.overlay == SafeOverlay.OfferBiometric
                local.update { it.copy(overlay = null) }
                if (wasOffer) runPendingImport()
            }
            is SafeAction.Restore -> restore(a.ids)
            is SafeAction.RequestDelete -> local.update { it.copy(overlay = SafeOverlay.ConfirmDelete(a.ids)) }
            SafeAction.ConfirmDelete -> {
                val ids = (local.value.overlay as? SafeOverlay.ConfirmDelete)?.ids.orEmpty()
                local.update { it.copy(overlay = null, selection = emptySet()) }
                viewModelScope.launch { repository.delete(ids) }
            }
            SafeAction.AddFiles -> { local.update { it.copy(overlay = null) }; send(SafeEvent.LaunchPicker) }
            SafeAction.NewFolder -> local.update { it.copy(overlay = SafeOverlay.NewFolder) }
            is SafeAction.CreateFolder -> {
                val parent = uiState.value.path.lastOrNull()?.id
                local.update { it.copy(overlay = null) }
                if (a.name.isNotBlank()) viewModelScope.launch { runCatching { repository.createFolder(a.name, parent) } }
            }
            is SafeAction.Picked -> if (a.sources.isNotEmpty()) {
                pendingImport = pendingImport + a.sources
                pendingParent = uiState.value.path.lastOrNull()?.id
                if (vault.isUnlocked) runPendingImport()
            }
            SafeAction.CancelProgress -> job?.cancel()
            SafeAction.ChangePin -> local.update { it.copy(overlay = null, change = PinPrompt.Change(ChangeStep.Current), digits = 0) }
            SafeAction.CancelChangePin -> { clearSecrets(); local.update { it.copy(change = null, digits = 0) } }
            SafeAction.LockNow -> { local.update { it.copy(overlay = null) }; vault.lock(); send(SafeEvent.Close) }
            SafeAction.RequestReset -> local.update { it.copy(overlay = SafeOverlay.ConfirmReset(hiddenCount)) }
            is SafeAction.UseBiometric -> useBiometric(a.automatic)
            SafeAction.ToggleBiometric -> {
                local.update { it.copy(overlay = null) }
                if (vault.biometricEnabled.value) viewModelScope.launch { vault.disableBiometric(); send(SafeEvent.BiometricToggled(false)) }
                else enrollBiometric()
            }
            SafeAction.AcceptBiometricOffer -> { local.update { it.copy(overlay = null) }; enrollBiometric() }
            is SafeAction.BiometricSucceeded -> onBiometricSucceeded(a.purpose, a.cipher)
            SafeAction.ConfirmReset -> viewModelScope.launch {
                local.update { it.copy(overlay = null) }
                repository.reset()
                clearSecrets()
                local.value = Local()
            }
        }
    }

    private fun digit(d: Int) {
        val l = local.value
        if (l.verifying || l.digits >= VaultManager.PIN_LENGTH) return
        val prompt = uiState.value.prompt
        if (prompt is PinPrompt.Enter && (prompt.keyLost || prompt.lockedUntilMillis > System.currentTimeMillis())) return
        entry[l.digits] = ('0' + d)
        val count = l.digits + 1
        local.update { it.copy(digits = count, mismatch = if (count == 1) false else it.mismatch, change = it.change?.copy(error = if (count == 1) null else it.change.error)) }
        if (count == VaultManager.PIN_LENGTH) submit(prompt)
    }

    private fun backspace() = local.update { if (it.digits > 0 && !it.verifying) it.copy(digits = it.digits - 1) else it }

    private fun submit(prompt: PinPrompt?) {
        val pin = entry.copyOf()
        entry.fill('\u0000')
        when (prompt) {
            is PinPrompt.Create -> {
                val first = firstPin
                if (first == null) {
                    firstPin = pin
                    local.update { it.copy(confirming = true, digits = 0) }
                } else if (first.contentEquals(pin)) {
                    verify {
                        vault.setUp(pin)
                        pin.fill('\u0000')
                        local.update { it.copy(confirming = false, mismatch = false, overlay = if (biometricAvailable()) SafeOverlay.OfferBiometric else null) }
                        if (!biometricAvailable()) runPendingImport()
                    }
                    firstPin = null
                    first.fill('\u0000')
                } else {
                    first.fill('\u0000'); pin.fill('\u0000'); firstPin = null
                    local.update { it.copy(confirming = false, mismatch = true, digits = 0) }
                }
            }
            is PinPrompt.Enter -> verify {
                when (val r = vault.unlock(pin)) {
                    UnlockResult.Success -> { local.update { it.copy(attemptsLeft = null) }; runPendingImport() }
                    is UnlockResult.WrongPin -> local.update { it.copy(attemptsLeft = r.attemptsLeft) }
                    is UnlockResult.LockedOut -> local.update { it.copy(attemptsLeft = 0) }
                    UnlockResult.KeyLost -> local.update { it.copy(keyLost = true) }
                    UnlockResult.BiometricInvalidated -> Unit
                }
                pin.fill('\u0000')
            }
            is PinPrompt.Change -> when (prompt.step) {
                ChangeStep.Current -> { currentPin = pin; local.update { it.copy(digits = 0, change = PinPrompt.Change(ChangeStep.New)) } }
                ChangeStep.New -> { newPin = pin; local.update { it.copy(digits = 0, change = PinPrompt.Change(ChangeStep.Confirm)) } }
                ChangeStep.Confirm -> {
                    val cur = currentPin; val next = newPin
                    if (cur == null || next == null || !next.contentEquals(pin)) {
                        newPin?.fill('\u0000'); newPin = null; pin.fill('\u0000')
                        local.update { it.copy(digits = 0, change = PinPrompt.Change(ChangeStep.New, ChangeError.Mismatch)) }
                    } else verify {
                        val r = vault.changePin(cur, next)
                        clearSecrets(); pin.fill('\u0000')
                        if (r == UnlockResult.Success) { local.update { it.copy(change = null) }; send(SafeEvent.PinChanged) }
                        else local.update { it.copy(change = PinPrompt.Change(ChangeStep.Current, ChangeError.WrongCurrent)) }
                    }
                }
            }
            null -> pin.fill('\u0000')
        }
    }

    private fun verify(block: suspend () -> Unit) {
        local.update { it.copy(verifying = true) }
        viewModelScope.launch {
            try { block() } finally { local.update { it.copy(verifying = false, digits = 0) } }
        }
    }

    private fun useBiometric(automatic: Boolean) {
        if (automatic && autoPrompted) return
        autoPrompted = true
        if (local.value.verifying) return
        viewModelScope.launch {
            vault.beginBiometricUnlock()
                .onSuccess { cipher -> if (cipher != null) send(SafeEvent.Authenticate(BiometricPurpose.Unlock, cipher)) }
                .onFailure { send(SafeEvent.BiometricInvalidated) }
        }
    }

    private fun enrollBiometric() {
        val cipher = runCatching { vault.beginBiometricEnrollment() }.getOrNull()
        if (cipher != null) send(SafeEvent.Authenticate(BiometricPurpose.Enroll, cipher)) else runPendingImport()
    }

    private fun onBiometricSucceeded(purpose: BiometricPurpose, cipher: javax.crypto.Cipher) {
        verify {
            when (purpose) {
                BiometricPurpose.Unlock -> when (vault.unlockWithBiometric(cipher)) {
                    UnlockResult.Success -> { local.update { it.copy(attemptsLeft = null) }; runPendingImport() }
                    UnlockResult.BiometricInvalidated -> send(SafeEvent.BiometricInvalidated)
                    UnlockResult.KeyLost -> local.update { it.copy(keyLost = true) }
                    else -> Unit
                }
                BiometricPurpose.Enroll -> {
                    runCatching { vault.completeBiometricEnrollment(cipher) }
                        .onSuccess { send(SafeEvent.BiometricToggled(true)) }
                    runPendingImport()
                }
            }
        }
    }

    fun onBiometricCancelled(purpose: BiometricPurpose) { if (purpose == BiometricPurpose.Enroll) runPendingImport() }

    private fun open(item: SafeItem) {
        if (local.value.selection.isNotEmpty()) { onAction(SafeAction.Toggle(item)); return }
        if (item.isDirectory) { local.update { it.copy(folderStack = it.folderStack + item.id) }; return }
        viewModelScope.launch {
            runCatching { repository.openForViewing(item.id) }
                .onSuccess { f -> send(SafeEvent.OpenFile(FileItem(f.absolutePath, item.name, false, item.sizeBytes, item.modifiedMillis))) }
                .onFailure { send(SafeEvent.OpenFailed) }
        }
    }

    private fun runPendingImport() {
        val sources = pendingImport
        if (sources.isEmpty() || job?.isActive == true) return
        pendingImport = emptyList()
        handle[KEY_CONSUMED] = true
        job = viewModelScope.launch {
            local.update { it.copy(progress = SafeProgress(restoring = false, progress = null)) }
            try {
                val parent = pendingParent.also { pendingParent = null }
                val result = repository.import(sources, parent) { p -> local.update { it.copy(progress = SafeProgress(false, p)) } }
                send(SafeEvent.Imported(result))
            } finally {
                local.update { it.copy(progress = null) }
            }
        }
    }

    private fun restore(ids: List<String>) {
        if (ids.isEmpty() || job?.isActive == true) return
        local.update { it.copy(overlay = null, selection = emptySet(), progress = SafeProgress(restoring = true, progress = null)) }
        job = viewModelScope.launch {
            try {
                val r = repository.restore(ids) { p -> local.update { it.copy(progress = SafeProgress(true, p)) } }
                send(SafeEvent.Restored(r.restoredPaths.size, r.failed))
            } finally {
                local.update { it.copy(progress = null) }
            }
        }
    }

    private fun clearSecrets() {
        listOf(firstPin, currentPin, newPin).forEach { it?.fill('\u0000') }
        firstPin = null; currentPin = null; newPin = null
        entry.fill('\u0000')
    }

    private fun send(e: SafeEvent) { _events.trySend(e) }

    override fun onCleared() {
        clearSecrets()
        vault.lock()
    }

    private fun Set<String>.toggle(id: String) = if (id in this) this - id else this + id

    private companion object { const val KEY_CONSUMED = "safe_import_consumed" }
}
