package com.cyberav3s.core.network

import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.database.dao.NetworkServerDao
import com.cyberav3s.core.database.model.NetworkServerEntity
import com.cyberav3s.core.security.crypto.AndroidKeystoreWrapper
import com.cyberav3s.core.security.crypto.KeyWrapper
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@Singleton
class ServerRepository internal constructor(
    private val dao: NetworkServerDao,
    private val wrapper: KeyWrapper,
    private val io: CoroutineDispatcher,
) {
    @Inject constructor(dao: NetworkServerDao, @Dispatcher(FilesDispatchers.IO) io: CoroutineDispatcher) :
        this(dao, AndroidKeystoreWrapper(alias = "files_network_secrets_v1"), io)

    private val json = Json { ignoreUnknownKeys = true }

    val servers: Flow<List<NetworkServer>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    suspend fun get(id: Long): NetworkServer? = withContext(io) { dao.get(id)?.toModel() }

    suspend fun credentials(id: Long): ServerCredentials? = withContext(io) {
        val sealed = dao.get(id)?.encryptedSecret ?: return@withContext null
        runCatching { json.decodeFromString(ServerCredentials.serializer(), wrapper.unwrap(sealed).decodeToString()) }.getOrNull()
    }

    suspend fun save(server: NetworkServer, credentials: ServerCredentials?): Long = withContext(io) {
        val existing = if (server.id != 0L) dao.get(server.id) else null
        val secret = when {
            credentials == null -> existing?.encryptedSecret
            credentials.password == null && credentials.privateKey == null -> null
            else -> wrapper.wrap(json.encodeToString(ServerCredentials.serializer(), credentials).toByteArray())
        }
        dao.upsert(
            NetworkServerEntity(
                id = server.id, protocol = server.protocol.name, name = server.name.trim(), host = server.host.trim(),
                port = server.port, path = server.rootPath, username = server.username.trim(), encryptedSecret = secret,
                hostKeyFingerprint = server.hostKeyFingerprint, createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
            ),
        )
    }

    suspend fun trustHostKey(id: Long, fingerprint: String) = withContext(io) { dao.setHostKey(id, fingerprint) }

    suspend fun delete(id: Long) = withContext(io) { dao.delete(id) }

    private fun NetworkServerEntity.toModel() = NetworkServer(
        id = id, protocol = runCatching { Protocol.valueOf(protocol) }.getOrDefault(Protocol.Sftp), name = name, host = host,
        port = port, path = path, username = username, hostKeyFingerprint = hostKeyFingerprint, hasSecret = encryptedSecret != null,
    )
}
