package com.cyberav3s.feature.nearby.impl

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.provider.Settings
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Peer(val endpointId: String, val name: String)

enum class NearbyMode { Idle, Scanning }

enum class LinkStatus { Requesting, AwaitingAccept, Connecting, Connected }

data class Link(val endpointId: String, val name: String, val status: LinkStatus, val outgoing: Boolean, val code: String? = null) {
    val connected: Boolean get() = status == LinkStatus.Connected
}

sealed interface LinkEvent {
    data class Rejected(val name: String) : LinkEvent
    data class Failed(val name: String) : LinkEvent
    data class Disconnected(val name: String) : LinkEvent
}

data class IncomingRequest(val endpointId: String, val name: String, val code: String)

enum class TransferDirection { Send, Receive }
enum class TransferPhase { Connecting, AwaitingAccept, Transferring, Done, Failed, Cancelled, Rejected }
enum class FileStatus { Waiting, InProgress, Done, Failed, Cancelled }

data class TransferFile(
    val payloadId: Long,
    val name: String,
    val sizeBytes: Long,
    val bytesDone: Long = 0,
    val status: FileStatus = FileStatus.Waiting,
    val savedPath: String? = null,
)

data class Transfer(
    val id: Int,
    val endpointId: String,
    val peerName: String,
    val direction: TransferDirection,
    val phase: TransferPhase,
    val code: String? = null,
    val files: List<TransferFile> = emptyList(),
    val sources: List<String> = emptyList(),
) {
    val finished: Boolean get() = phase in setOf(TransferPhase.Done, TransferPhase.Failed, TransferPhase.Cancelled, TransferPhase.Rejected)
    val active: Boolean get() = !finished
    val totalBytes: Long get() = files.sumOf { it.sizeBytes }
    val doneBytes: Long get() = files.sumOf { it.bytesDone }
}

data class NearbyState(
    val mode: NearbyMode = NearbyMode.Idle,
    val localName: String = "",
    val peers: List<Peer> = emptyList(),
    val outbox: List<OutgoingFile> = emptyList(),
    val incoming: IncomingRequest? = null,
    val link: Link? = null,
    val transfer: Transfer? = null,
    val startFailed: Boolean = false,
)

data class OutgoingFile(val source: String, val name: String, val sizeBytes: Long)

@Singleton
class NearbyManager @Inject constructor(@ApplicationContext private val context: Context) {

    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(NearbyState(localName = deviceName()))
    val state: StateFlow<NearbyState> = _state.asStateFlow()
    private val _events = MutableSharedFlow<LinkEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<LinkEvent> = _events.asSharedFlow()

    private var nextTransferId = 1
    private var wantScan = false
    private var advertising = false
    private var discovering = false
    private val outgoingPayloads = mutableMapOf<Long, Payload>()
    private val incomingPayloads = mutableMapOf<Long, Payload>()
    private val earlyPayloads = mutableMapOf<Long, Payload>()
    private val earlySuccess = mutableSetOf<Long>()
    private val saving = mutableSetOf<Long>()

    fun startScanning() {
        wantScan = true
        if (_state.value.link != null) return
        _state.update { it.copy(mode = NearbyMode.Scanning, startFailed = false) }
        if (!advertising) {
            advertising = true
            client.startAdvertising(_state.value.localName, SERVICE_ID, lifecycleCallback, advertisingOptions())
                .addOnFailureListener { e -> advertising = false; if (!alreadyRunning(e)) onScanFailed() }
                .addOnCompleteListener { startDiscovering() }
        } else startDiscovering()
        scheduleRediscovery()
    }

    private fun startDiscovering() {
        if (discovering || !wantScan || _state.value.link != null) return
        discovering = true
        client.startDiscovery(SERVICE_ID, discoveryCallback, discoveryOptions())
            .addOnFailureListener { e -> discovering = false; if (!alreadyRunning(e)) onScanFailed() }
    }

    private var rediscovery: kotlinx.coroutines.Job? = null

    private fun scheduleRediscovery() {
        rediscovery?.cancel()
        rediscovery = scope.launch {
            while (true) {
                delay(REDISCOVER_MS)
                val s = _state.value
                if (!wantScan || s.link != null || s.mode != NearbyMode.Scanning) break
                if (s.peers.isEmpty()) {
                    runCatching { client.stopDiscovery() }
                    discovering = false
                    startDiscovering()
                }
            }
        }
    }

    private fun advertisingOptions(): AdvertisingOptions =
        AdvertisingOptions.Builder().setStrategy(STRATEGY).setLowPower(true).build()

    private fun discoveryOptions(): DiscoveryOptions =
        DiscoveryOptions.Builder().setStrategy(STRATEGY).setLowPower(true).build()

    fun stopScanning() {
        wantScan = false
        haltRadios()
    }

    private fun haltRadios() {
        rediscovery?.cancel()
        runCatching { client.stopDiscovery() }
        runCatching { client.stopAdvertising() }
        advertising = false
        discovering = false
        _state.update { it.copy(mode = NearbyMode.Idle, peers = emptyList()) }
    }

    private fun onScanFailed() {
        if (!advertising && !discovering) _state.update { it.copy(mode = NearbyMode.Idle, startFailed = true) }
    }

    private fun alreadyRunning(e: Exception): Boolean {
        val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
        return code == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING || code == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING
    }

    fun queue(sources: List<String>) {
        val outbox = sources.mapNotNull(::describe)
        _state.update { it.copy(outbox = outbox) }
        if (_state.value.link?.connected == true && outbox.isNotEmpty()) send(sources)
    }

    fun pair(peer: Peer) {
        if (_state.value.link != null) return
        _state.update { it.copy(link = Link(peer.endpointId, peer.name, LinkStatus.Requesting, outgoing = true)) }
        runCatching { client.stopDiscovery() }
        discovering = false
        requestConnection(peer.endpointId, retries = 1)
    }

    private fun requestConnection(endpointId: String, retries: Int) {
        client.requestConnection(_state.value.localName, endpointId, lifecycleCallback)
            .addOnFailureListener { e ->
                val link = _state.value.link
                if (link == null || link.endpointId != endpointId || link.connected) return@addOnFailureListener
                val code = (e as? com.google.android.gms.common.api.ApiException)?.statusCode
                when {
                    code == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT -> markConnected(endpointId)
                    retries > 0 -> scope.launch { delay(1_000); requestConnection(endpointId, retries - 1) }
                    else -> linkFailed(LinkEvent.Failed(link.name))
                }
            }
    }

    fun cancelPairing() {
        val link = _state.value.link ?: return
        if (link.connected) return
        runCatching { client.disconnectFromEndpoint(link.endpointId) }
        _state.update { it.copy(link = null) }
        if (wantScan) startScanning()
    }

    fun accept(request: IncomingRequest) {
        _state.update { it.copy(incoming = null, link = Link(request.endpointId, request.name, LinkStatus.Connecting, outgoing = false, code = request.code)) }
        client.acceptConnection(request.endpointId, payloadCallback)
            .addOnFailureListener { linkFailed(LinkEvent.Failed(request.name)) }
    }

    fun reject(request: IncomingRequest) {
        _state.update { it.copy(incoming = null) }
        runCatching { client.rejectConnection(request.endpointId) }
    }

    fun disconnect() {
        val link = _state.value.link ?: return
        if (_state.value.transfer?.active == true) cancelTransfer()
        runCatching { client.disconnectFromEndpoint(link.endpointId) }
        cleanupPayloads()
        _state.update { it.copy(link = null, outbox = emptyList()) }
        if (wantScan) startScanning()
    }

    fun send(sources: List<String>) {
        val link = _state.value.link?.takeIf { it.connected }
        if (link == null) { queue(sources); return }
        if (_state.value.transfer?.active == true) return
        val outbox = sources.mapNotNull(::describe)
        if (outbox.isEmpty()) return
        val t = Transfer(nextTransferId++, link.endpointId, link.name, TransferDirection.Send, TransferPhase.Transferring,
            files = outbox.mapIndexed { i, f -> TransferFile(-(i + 1L), f.name, f.sizeBytes) }, sources = outbox.map { it.source })
        _state.update { it.copy(transfer = t, outbox = emptyList()) }
        NearbyTransferService.start(context)
        sendFiles(link.endpointId, outbox)
    }

    fun retryRemaining(): Boolean {
        val t = _state.value.transfer ?: return false
        if (t.direction != TransferDirection.Send || t.active) return false
        if (_state.value.link?.connected != true) return false
        val remaining = t.sources.filterIndexed { i, _ -> t.files.getOrNull(i)?.status != FileStatus.Done }
        if (remaining.isEmpty()) return false
        dismissTransfer()
        send(remaining)
        return true
    }

    fun cancelTransfer() {
        val t = _state.value.transfer ?: return
        if (t.finished) return
        (outgoingPayloads.keys + incomingPayloads.keys + earlyPayloads.keys).forEach { runCatching { client.cancelPayload(it) } }
        cleanupPayloads()
        updateTransfer { tr ->
            tr.copy(phase = TransferPhase.Cancelled, files = tr.files.map { f -> if (f.status == FileStatus.Done) f else f.copy(status = FileStatus.Cancelled) })
        }
    }

    fun dismissTransfer() { if (_state.value.transfer?.finished == true) _state.update { it.copy(transfer = null) } }

    private fun markConnected(endpointId: String) {
        val link = _state.value.link ?: return
        if (link.endpointId != endpointId) return
        _state.update { it.copy(link = link.copy(status = LinkStatus.Connected)) }
        haltRadios()
        val queued = _state.value.outbox.map { it.source }
        if (queued.isNotEmpty()) send(queued)
    }

    private fun linkFailed(event: LinkEvent) {
        _state.update { it.copy(link = null) }
        _events.tryEmit(event)
        if (wantScan) startScanning()
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            _state.update { s -> s.copy(peers = (s.peers.filterNot { it.endpointId == endpointId } + Peer(endpointId, info.endpointName))) }
        }

        override fun onEndpointLost(endpointId: String) {
            _state.update { s -> s.copy(peers = s.peers.filterNot { it.endpointId == endpointId }) }
        }
    }

    private val lifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            val link = _state.value.link
            if (info.isIncomingConnection) {
                when {
                    link == null -> _state.update { it.copy(incoming = IncomingRequest(endpointId, info.endpointName, info.authenticationDigits)) }
                    !link.connected && link.outgoing && link.name == info.endpointName -> {
                        _state.update { it.copy(link = Link(endpointId, info.endpointName, LinkStatus.Connecting, outgoing = false, code = info.authenticationDigits)) }
                        client.acceptConnection(endpointId, payloadCallback)
                    }
                    else -> runCatching { client.rejectConnection(endpointId) }
                }
            } else {
                if (link == null || link.endpointId != endpointId) { runCatching { client.rejectConnection(endpointId) }; return }
                client.acceptConnection(endpointId, payloadCallback)
                _state.update { it.copy(link = link.copy(status = LinkStatus.AwaitingAccept, code = info.authenticationDigits)) }
            }
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            val link = _state.value.link ?: return
            if (link.endpointId != endpointId) return
            when (resolution.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> markConnected(endpointId)
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> linkFailed(LinkEvent.Rejected(link.name))
                else -> linkFailed(LinkEvent.Failed(link.name))
            }
        }

        override fun onDisconnected(endpointId: String) {
            val link = _state.value.link
            if (link == null || link.endpointId != endpointId) return
            cleanupPayloads()
            updateTransfer { t ->
                if (t.finished || t.endpointId != endpointId) t
                else if (saving.isNotEmpty()) {
                    t.copy(files = t.files.map { f -> if (f.status == FileStatus.Done || f.payloadId in saving) f else f.copy(status = FileStatus.Failed) })
                } else {
                    val allDone = t.files.isNotEmpty() && t.files.all { it.status == FileStatus.Done }
                    t.copy(
                        phase = if (allDone) TransferPhase.Done else TransferPhase.Failed,
                        files = t.files.map { f -> if (f.status == FileStatus.Done) f else f.copy(status = FileStatus.Failed) },
                    )
                }
            }
            _state.update { it.copy(link = null) }
            _events.tryEmit(LinkEvent.Disconnected(link.name))
            if (wantScan) startScanning()
        }
    }

    private fun receiving(): Transfer? = _state.value.transfer?.takeIf { it.active && it.direction == TransferDirection.Receive }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val manifest = payload.asBytes()?.let(TransferManifest::decode) ?: return
                    val current = _state.value.transfer
                    if (current != null && current.active) {
                        manifest.files.forEach { runCatching { client.cancelPayload(it.payloadId) } }
                        return
                    }
                    val peerName = _state.value.link?.name ?: ""
                    val t = Transfer(nextTransferId++, endpointId, peerName, TransferDirection.Receive, TransferPhase.Transferring,
                        files = manifest.files.map { TransferFile(it.payloadId, it.name, it.sizeBytes) })
                    _state.update { it.copy(transfer = t) }
                    NearbyTransferService.start(context)
                    val announced = manifest.files.map { it.payloadId }.toSet()
                    earlyPayloads.forEach { (id, p) -> if (id in announced) incomingPayloads[id] = p else runCatching { client.cancelPayload(id) } }
                    earlyPayloads.clear()
                    val finished = earlySuccess.filter { it in announced }
                    earlySuccess.clear()
                    finished.forEach(::finishIncoming)
                }
                Payload.Type.FILE -> {
                    val t = receiving()
                    when {
                        t != null && t.files.any { it.payloadId == payload.id } -> incomingPayloads[payload.id] = payload
                        _state.value.transfer?.active == true && _state.value.transfer?.direction == TransferDirection.Send -> runCatching { client.cancelPayload(payload.id) }
                        else -> earlyPayloads[payload.id] = payload
                    }
                }
                else -> runCatching { client.cancelPayload(payload.id) }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val t = _state.value.transfer
            if (t == null || t.finished || t.files.none { it.payloadId == update.payloadId }) {
                if (update.status == PayloadTransferUpdate.Status.SUCCESS && update.payloadId in earlyPayloads) earlySuccess += update.payloadId
                return
            }
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> setFile(update.payloadId) { it.copy(bytesDone = update.bytesTransferred, status = FileStatus.InProgress) }
                PayloadTransferUpdate.Status.SUCCESS ->
                    if (t.direction == TransferDirection.Receive) finishIncoming(update.payloadId)
                    else { outgoingPayloads.remove(update.payloadId)?.asFile()?.close(); setFile(update.payloadId) { it.copy(bytesDone = it.sizeBytes, status = FileStatus.Done) } }
                PayloadTransferUpdate.Status.CANCELED -> setFile(update.payloadId) { it.copy(status = FileStatus.Cancelled) }
                else -> setFile(update.payloadId) { it.copy(status = FileStatus.Failed) }
            }
        }
    }

    private fun sendFiles(endpointId: String, outbox: List<OutgoingFile>) {
        val sent = mutableListOf<TransferFile>()
        outbox.forEach { f ->
            val payload = runCatching { openPayload(f.source) }.getOrNull()
            if (payload != null) {
                outgoingPayloads[payload.id] = payload
                sent += TransferFile(payload.id, f.name, f.sizeBytes)
            }
        }
        if (sent.isEmpty()) { updateTransfer { it.copy(phase = TransferPhase.Failed) }; return }
        updateTransfer { it.copy(files = sent) }
        val manifest = TransferManifest(files = sent.map { TransferManifest.Entry(it.payloadId, it.name, it.sizeBytes) })
        client.sendPayload(endpointId, Payload.fromBytes(TransferManifest.encode(manifest)))
            .addOnSuccessListener { outgoingPayloads.values.toList().forEach { p -> client.sendPayload(endpointId, p) } }
            .addOnFailureListener { cleanupPayloads(); updateTransfer { t -> t.copy(phase = TransferPhase.Failed, files = t.files.map { f -> f.copy(status = FileStatus.Failed) }) } }
    }

    private fun openPayload(source: String): Payload =
        if (source.startsWith("content://")) {
            val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(Uri.parse(source), "r") ?: error("Can't open")
            Payload.fromFile(pfd)
        } else {
            Payload.fromFile(File(source))
        }

    private fun finishIncoming(payloadId: Long) {
        val payload = incomingPayloads.remove(payloadId) ?: return
        val entry = _state.value.transfer?.files?.firstOrNull { it.payloadId == payloadId } ?: return
        saving += payloadId
        setFile(payloadId) { it.copy(bytesDone = it.sizeBytes, status = FileStatus.InProgress) }
        scope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { saveReceived(payload, entry.name) }.getOrNull() }
            saving -= payloadId
            setFile(payloadId) {
                if (saved != null) it.copy(bytesDone = it.sizeBytes, status = FileStatus.Done, savedPath = saved) else it.copy(status = FileStatus.Failed)
            }
        }
    }

    private fun saveReceived(payload: Payload, name: String): String {
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), RECEIVE_FOLDER).apply { mkdirs() }
        val safeName = sanitizeFileName(name)
        val target = uniqueChild(dir, safeName)
        val file = payload.asFile() ?: error("Not a file payload")
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) file.asUri() else null
        if (uri != null) {
            val direct = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
            }
            if (direct.isFailure) {
                target.delete()
                val path = saveViaMediaStore(uri, safeName)
                runCatching { context.contentResolver.delete(uri, null, null) }
                return path
            }
            runCatching { context.contentResolver.delete(uri, null, null) }
        } else {
            @Suppress("DEPRECATION")
            val tmp = file.asJavaFile() ?: error("No file")
            if (!tmp.renameTo(target)) { tmp.inputStream().use { i -> target.outputStream().use { i.copyTo(it) } }; tmp.delete() }
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
        return target.absolutePath
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun saveViaMediaStore(source: Uri, name: String): String {
        val resolver = context.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + RECEIVE_FOLDER)
            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val item = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Can't save")
        try {
            resolver.openInputStream(source)!!.use { input -> resolver.openOutputStream(item)!!.use { input.copyTo(it) } }
            resolver.update(item, android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(item, null, null) }
            throw e
        }
        val savedName = resolver.query(item, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: name
        @Suppress("DEPRECATION")
        return File(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), RECEIVE_FOLDER), savedName).absolutePath
    }

    private fun setFile(payloadId: Long, change: (TransferFile) -> TransferFile) {
        updateTransfer { t ->
            val files = t.files.map { if (it.payloadId == payloadId) change(it) else it }
            val terminal = files.isNotEmpty() && files.all { it.status in setOf(FileStatus.Done, FileStatus.Failed, FileStatus.Cancelled) }
            val phase = when {
                !terminal -> t.phase
                files.all { it.status == FileStatus.Done } -> TransferPhase.Done
                else -> TransferPhase.Failed
            }
            t.copy(files = files, phase = phase)
        }
        if (_state.value.transfer?.finished == true && saving.isEmpty()) cleanupPayloads()
    }

    private fun updateTransfer(change: (Transfer) -> Transfer) = _state.update { s -> s.transfer?.let { s.copy(transfer = change(it)) } ?: s }

    private fun cleanupPayloads() {
        outgoingPayloads.values.forEach { runCatching { it.asFile()?.close() } }
        outgoingPayloads.clear()
        incomingPayloads.clear()
        earlyPayloads.clear()
        earlySuccess.clear()
    }

    private fun describe(source: String): OutgoingFile? = runCatching {
        if (source.startsWith("content://")) {
            val uri = Uri.parse(source)
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                val name = c.getString(0) ?: uri.lastPathSegment ?: "file"
                val size = if (c.isNull(1)) 0L else c.getLong(1)
                OutgoingFile(source, name, size)
            }
        } else {
            File(source).takeIf { it.isFile && it.canRead() }?.let { OutgoingFile(source, it.name, it.length()) }
        }
    }.getOrNull()

    private fun deviceName(): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL

    private companion object {
        const val SERVICE_ID = "com.cyberav3s.files.nearby.v1"
        val STRATEGY: Strategy = Strategy.P2P_POINT_TO_POINT
        const val RECEIVE_FOLDER = "Nearby"
        const val REDISCOVER_MS = 12_000L

        fun uniqueChild(dir: File, name: String): File {
            var candidate = File(dir, name)
            if (!candidate.exists()) return candidate
            val dot = name.lastIndexOf('.')
            val (base, ext) = if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
            var n = 1
            while (true) {
                candidate = File(dir, "$base ($n)$ext")
                if (!candidate.exists()) return candidate
                n++
            }
        }
    }
}
