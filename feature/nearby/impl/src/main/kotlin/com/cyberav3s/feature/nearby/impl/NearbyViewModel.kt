package com.cyberav3s.feature.nearby.impl

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NearbyUiState(
    val nearby: NearbyState = NearbyState(),
    val blocker: NearbyBlocker? = null,
    val wifiOff: Boolean = false,
    val permissionDenied: Boolean = false,
    val checklist: NearbyChecklist = NearbyChecklist(),
) {
    val pairing: Link? get() = nearby.link?.takeIf { !it.connected && it.outgoing }
    val connected: Link? get() = nearby.link?.takeIf { it.connected }
}

sealed interface NearbyEvent {
    data object OpenTransfer : NearbyEvent
    data class Rejected(val peerName: String) : NearbyEvent
    data object ConnectFailed : NearbyEvent
    data class Disconnected(val peerName: String) : NearbyEvent
}

@HiltViewModel
class NearbyViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: NearbyManager,
) : ViewModel() {

    private val readiness = MutableStateFlow(Triple<NearbyBlocker?, Boolean, Boolean>(null, false, false))
    private val checklist = MutableStateFlow(NearbyChecklist())
    private val _events = Channel<NearbyEvent>(Channel.BUFFERED)
    val events: Flow<NearbyEvent> = _events.receiveAsFlow()
    private var announcedTransfer = 0

    val uiState: StateFlow<NearbyUiState> = combine(manager.state, readiness, checklist) { s, (blocker, wifiOff, denied), list ->
        NearbyUiState(s, blocker, wifiOff, denied, list)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NearbyUiState(nearby = manager.state.value))

    init {
        refreshReadiness()
        announcedTransfer = manager.state.value.transfer?.id ?: 0
        viewModelScope.launch {
            manager.state.collect { s ->
                val t = s.transfer ?: return@collect
                if (t.id != announcedTransfer && t.phase == TransferPhase.Transferring) {
                    announcedTransfer = t.id
                    _events.trySend(NearbyEvent.OpenTransfer)
                }
            }
        }
        viewModelScope.launch {
            manager.events.collect { e ->
                _events.trySend(
                    when (e) {
                        is LinkEvent.Rejected -> NearbyEvent.Rejected(e.name)
                        is LinkEvent.Failed -> NearbyEvent.ConnectFailed
                        is LinkEvent.Disconnected -> NearbyEvent.Disconnected(e.name)
                    },
                )
            }
        }
    }

    fun refreshReadiness(permissionDenied: Boolean = readiness.value.third) {
        val blocker = NearbyReadiness.blocker(context)
        checklist.value = NearbyReadiness.checklist(context)
        readiness.value = Triple(blocker, NearbyReadiness.wifiOff(context), permissionDenied && blocker == NearbyBlocker.PermissionsNeeded)
        if (blocker != null && manager.state.value.mode != NearbyMode.Idle) manager.stopScanning()
    }

    fun onPermissionsResult(allGranted: Boolean) = refreshReadiness(permissionDenied = !allGranted)

    fun start(): Boolean {
        if (NearbyReadiness.blocker(context) != null) return false
        manager.startScanning()
        return true
    }

    fun queue(sources: List<String>) { if (sources.isNotEmpty()) manager.queue(sources) }
    fun send(sources: List<String>) { if (sources.isNotEmpty()) manager.send(sources) }
    fun pair(peer: Peer) = manager.pair(peer)
    fun cancelPairing() = manager.cancelPairing()
    fun disconnect() = manager.disconnect()
    fun accept(request: IncomingRequest) = manager.accept(request)
    fun reject(request: IncomingRequest) = manager.reject(request)
    fun restart() { manager.stopScanning(); start() }

    fun onScreenHidden() { if (manager.state.value.link == null) manager.stopScanning() }
}

@HiltViewModel
class TransferViewModel @Inject constructor(private val manager: NearbyManager) : ViewModel() {
    private val _state = MutableStateFlow(manager.state.value.transfer)
    val state: StateFlow<Transfer?> = _state

    init { viewModelScope.launch { manager.state.collect { s -> s.transfer?.let { _state.value = it } } } }

    fun cancel() = manager.cancelTransfer()
    fun done() = manager.dismissTransfer()
    fun retryRemaining(): Boolean = manager.retryRemaining()
}
