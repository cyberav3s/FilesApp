package com.cyberav3s.feature.nearby.impl

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class TransferManifest(val version: Int = VERSION, val files: List<Entry>) {
    @Serializable
    data class Entry(val payloadId: Long, val name: String, val sizeBytes: Long)

    companion object {
        const val VERSION = 1
        const val MAX_FILES = 500
        private const val MAX_BYTES = 256 * 1024
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(m: TransferManifest): ByteArray = json.encodeToString(serializer(), m).toByteArray()

        fun decode(bytes: ByteArray): TransferManifest? {
            if (bytes.size > MAX_BYTES) return null
            val m = runCatching { json.decodeFromString(serializer(), bytes.decodeToString()) }.getOrNull() ?: return null
            if (m.version != VERSION || m.files.isEmpty() || m.files.size > MAX_FILES) return null
            if (m.files.any { it.sizeBytes < 0 }) return null
            return m.copy(files = m.files.distinctBy { it.payloadId }.map { it.copy(name = sanitizeFileName(it.name)) })
        }
    }
}

internal fun sanitizeFileName(raw: String): String {
    val base = raw.substringAfterLast('/').substringAfterLast('\\')
    val cleaned = base.filter { it >= ' ' && it !in "<>:\"|?*" }.trim().trimStart('.').trim()
    val limited = if (cleaned.length > 120) {
        val dot = cleaned.lastIndexOf('.')
        if (dot > 0 && cleaned.length - dot <= 10) cleaned.substring(0, 120 - (cleaned.length - dot)) + cleaned.substring(dot) else cleaned.take(120)
    } else cleaned
    return limited.ifBlank { "file" }
}

internal val RadarSlots = listOf(216f, 357f, 119f, 290f, 62f, 168f, 250f, 20f)
