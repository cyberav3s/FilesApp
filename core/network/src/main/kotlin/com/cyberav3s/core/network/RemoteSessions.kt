package com.cyberav3s.core.network

import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.network.client.FtpFileSystem
import com.cyberav3s.core.network.client.SftpFileSystem
import com.cyberav3s.core.network.client.WebDavFileSystem
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

@Singleton
class RemoteSessions @Inject constructor(
    private val servers: ServerRepository,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) {
    private class Session(var fs: RemoteFileSystem?, val mutex: Mutex = Mutex(), var idleJob: Job? = null)

    private val sessions = ConcurrentHashMap<Long, Session>()
    private val scope = CoroutineScope(SupervisorJob() + io)

    suspend fun <T> use(serverId: Long, block: (fs: RemoteFileSystem, checkCancelled: () -> Unit) -> T): T = withContext(io) {
        val session = sessions.getOrPut(serverId) { Session(null) }
        session.mutex.withLock {
            session.idleJob?.cancel()
            val ctx = coroutineContext
            val check = { ctx.ensureActive() }
            try {
                val fs = connected(serverId, session)
                try {
                    block(fs, check)
                } catch (e: RemoteException.Unreachable) {
                    retry(serverId, session, block, check)
                } catch (e: RemoteException.Timeout) {
                    retry(serverId, session, block, check)
                } catch (e: RemoteException.Failed) {
                    if (fs.isConnected) throw e else retry(serverId, session, block, check)
                }
            } finally {
                session.idleJob = scope.launch { delay(IDLE_MILLIS); session.mutex.withLock { session.fs?.close(); session.fs = null } }
            }
        }
    }

    suspend fun test(server: NetworkServer, credentials: ServerCredentials?): List<RemoteEntry> = withContext(io) {
        create(server, credentials).use { fs -> fs.connect(); fs.list(server.rootPath) }
    }

    fun invalidate(serverId: Long) {
        sessions.remove(serverId)?.let { s -> scope.launch { s.mutex.withLock { s.fs?.close(); s.fs = null } } }
    }

    private suspend fun <T> retry(serverId: Long, session: Session, block: (RemoteFileSystem, () -> Unit) -> T, check: () -> Unit): T {
        session.fs?.close(); session.fs = null
        return block(connected(serverId, session), check)
    }

    private suspend fun connected(serverId: Long, session: Session): RemoteFileSystem =
        session.fs?.takeIf { it.isConnected } ?: run {
            session.fs?.close()
            val server = servers.get(serverId) ?: throw RemoteException.NotFound("server $serverId")
            create(server, servers.credentials(serverId)).also { it.connect(); session.fs = it }
        }

    private fun create(server: NetworkServer, credentials: ServerCredentials?): RemoteFileSystem = when (server.protocol) {
        Protocol.Sftp -> SftpFileSystem(server, credentials)
        Protocol.Ftp, Protocol.Ftps -> FtpFileSystem(server, credentials)
        Protocol.WebDav, Protocol.WebDavs -> WebDavFileSystem(server, credentials)
    }

    private companion object { const val IDLE_MILLIS = 3 * 60_000L }
}
