package com.cyberav3s.feature.network.impl

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.cyberav3s.core.network.NetworkServer
import com.cyberav3s.core.network.Protocol
import com.cyberav3s.core.network.RemoteException
import com.cyberav3s.core.network.RemoteSessions
import com.cyberav3s.core.network.ServerCredentials
import com.cyberav3s.core.network.ServerRepository
import com.cyberav3s.feature.network.api.ServerEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface TestResult {
    data object Running : TestResult
    data class Ok(val itemCount: Int) : TestResult
    data class Failed(val error: RemoteException) : TestResult
}

data class ServerForm(
    val protocol: Protocol = Protocol.Sftp,
    val name: String = "",
    val host: String = "",
    val port: String = Protocol.Sftp.defaultPort.toString(),
    val path: String = "/",
    val username: String = "",
    val password: String = "",
    val privateKey: String? = null,
    val privateKeyName: String? = null,
    val passphrase: String = "",
    val hostKeyFingerprint: String? = null,
    val anonymous: Boolean = false,
) {
    val isFtp: Boolean get() = protocol == Protocol.Ftp || protocol == Protocol.Ftps
}

data class ServerEditUiState(
    val loading: Boolean = true,
    val editing: Boolean = false,
    val form: ServerForm = ServerForm(),
    val hasSavedSecret: Boolean = false,
    val test: TestResult? = null,
    val hostKeyPrompt: HostKeyPrompt? = null,
    val confirmDelete: Boolean = false,
    val errors: Set<Field> = emptySet(),
) {
    enum class Field { Host, Port, Username }
    val insecure: Boolean get() = !form.protocol.encrypted
}

data class HostKeyPrompt(val fingerprint: String, val previous: String?)

sealed interface ServerEditEvent {
    data class Saved(val serverId: Long, val isNew: Boolean) : ServerEditEvent
    data object Deleted : ServerEditEvent
    data object KeyUnreadable : ServerEditEvent
}

@HiltViewModel
class ServerEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val servers: ServerRepository,
    private val sessions: RemoteSessions,
) : ViewModel() {
    private val serverId = savedStateHandle.toRoute<ServerEditRoute>().serverId
    private val _state = MutableStateFlow(ServerEditUiState(editing = serverId != 0L))
    val state: StateFlow<ServerEditUiState> = _state.asStateFlow()
    private val _events = Channel<ServerEditEvent>(Channel.BUFFERED)
    val events: Flow<ServerEditEvent> = _events.receiveAsFlow()
    private var testJob: Job? = null

    init {
        viewModelScope.launch {
            val s = if (serverId != 0L) servers.get(serverId) else null
            _state.update {
                if (s == null) it.copy(loading = false)
                else it.copy(
                    loading = false, hasSavedSecret = s.hasSecret,
                    form = ServerForm(
                        s.protocol, s.name, s.host, s.port.toString(), s.path, s.username, hostKeyFingerprint = s.hostKeyFingerprint,
                        anonymous = (s.protocol == Protocol.Ftp || s.protocol == Protocol.Ftps) && s.username.isBlank() && !s.hasSecret,
                    ),
                )
            }
        }
    }

    fun edit(change: (ServerForm) -> ServerForm) = _state.update { st ->
        val before = st.form
        var f = change(before)
        if (f.protocol != before.protocol && before.port == before.protocol.defaultPort.toString()) f = f.copy(port = f.protocol.defaultPort.toString())
        if (f.host != before.host || f.port != before.port || f.protocol != before.protocol) f = f.copy(hostKeyFingerprint = null)
        st.copy(form = f, test = null, errors = emptySet())
    }

    fun loadKey(uri: Uri) = viewModelScope.launch {
        val text = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.takeIf { it.size < 64 * 1024 }?.decodeToString()
            }.getOrNull()
        }
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "key"
        if (text == null || !text.contains("PRIVATE KEY")) _events.trySend(ServerEditEvent.KeyUnreadable)
        else edit { it.copy(privateKey = text, privateKeyName = name) }
    }

    fun removeKey() = edit { it.copy(privateKey = null, privateKeyName = null, passphrase = "") }

    fun testAndSave() = test(thenSave = true)

    fun test(thenSave: Boolean = false) {
        val (server, creds) = build() ?: return
        testJob?.cancel()
        _state.update { it.copy(test = TestResult.Running) }
        testJob = viewModelScope.launch {
            val result = try {
                TestResult.Ok(sessions.test(server, creds ?: savedCredentials()).size)
            } catch (e: RemoteException.UnknownHostKey) {
                _state.update { it.copy(hostKeyPrompt = HostKeyPrompt(e.fingerprint, null)) }; null
            } catch (e: RemoteException.HostKeyChanged) {
                _state.update { it.copy(hostKeyPrompt = HostKeyPrompt(e.actual, e.expected)) }; null
            } catch (e: RemoteException) {
                TestResult.Failed(e)
            }
            _state.update { it.copy(test = result) }
            if (thenSave && result is TestResult.Ok) save()
        }
    }

    fun trustHostKey() {
        val p = _state.value.hostKeyPrompt ?: return
        _state.update { it.copy(hostKeyPrompt = null, form = it.form.copy(hostKeyFingerprint = p.fingerprint)) }
        test(thenSave = true)
    }

    fun dismissHostKey() = _state.update { it.copy(hostKeyPrompt = null, test = null) }

    fun save() {
        val (server, creds) = build() ?: return
        viewModelScope.launch {
            val id = servers.save(server, creds)
            sessions.invalidate(id)
            _events.trySend(ServerEditEvent.Saved(id, serverId == 0L))
        }
    }

    fun requestDelete(show: Boolean) = _state.update { it.copy(confirmDelete = show) }

    fun delete() = viewModelScope.launch {
        sessions.invalidate(serverId)
        servers.delete(serverId)
        _events.trySend(ServerEditEvent.Deleted)
    }

    private suspend fun savedCredentials(): ServerCredentials? = if (serverId != 0L) servers.credentials(serverId) else null

    private fun build(): Pair<NetworkServer, ServerCredentials?>? {
        val st = _state.value; val f = st.form
        val port = f.port.toIntOrNull()?.takeIf { it in 1..65535 }
        val errors = buildSet {
            if (f.host.isBlank() || f.host.any { it.isWhitespace() || it == '/' }) add(ServerEditUiState.Field.Host)
            if (port == null) add(ServerEditUiState.Field.Port)
            if (f.protocol == Protocol.Sftp && f.username.isBlank()) add(ServerEditUiState.Field.Username)
            if (f.isFtp && !f.anonymous && f.username.isBlank()) add(ServerEditUiState.Field.Username)
        }
        if (errors.isNotEmpty()) { _state.update { it.copy(errors = errors) }; return null }
        val server = NetworkServer(
            id = serverId, protocol = f.protocol, name = f.name, host = f.host.trim().removePrefix("sftp://").removePrefix("ftp://").removePrefix("https://").removePrefix("http://"),
            port = port!!, path = f.path.ifBlank { "/" }, username = if (f.isFtp && f.anonymous) "" else f.username, hostKeyFingerprint = f.hostKeyFingerprint,
        )
        if (f.isFtp && f.anonymous) return server to ServerCredentials()
        val typedSecret = f.password.isNotEmpty() || f.privateKey != null
        val creds = when {
            typedSecret -> ServerCredentials(password = f.password.ifEmpty { null }, privateKey = f.privateKey, passphrase = f.passphrase.ifEmpty { null })
            st.hasSavedSecret -> null
            else -> ServerCredentials()
        }
        return server to creds
    }
}
