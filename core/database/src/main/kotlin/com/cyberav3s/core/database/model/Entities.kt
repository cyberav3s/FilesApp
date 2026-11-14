package com.cyberav3s.core.database.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "starred")
data class StarredEntity(
    @PrimaryKey val path: String,
    val starredAtMillis: Long,
)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAtMillis: Long,
)

@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalPath: String,
    val trashPath: String,
    val name: String,
    val sizeBytes: Long,
    val deletedAtMillis: Long,
    val isDirectory: Boolean,
)

@Entity(tableName = "video_progress")
data class VideoProgressEntity(
    @PrimaryKey val path: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMillis: Long,
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val docPath: String,
    val locator: String,
    val label: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "safe_items")
data class SafeItemEntity(
    @PrimaryKey val id: String,
    val encryptedName: ByteArray,
    val encryptedOriginalPath: ByteArray,
    val kind: String,
    val sizeBytes: Long,
    val modifiedMillis: Long,
    val addedAtMillis: Long,
    val parentId: String? = null,
    val isDirectory: Boolean = false,
) {
    override fun equals(other: Any?) = other is SafeItemEntity && other.id == id
    override fun hashCode() = id.hashCode()
}

@Entity(tableName = "folder_prefs")
data class FolderPrefsEntity(
    @PrimaryKey val path: String,
    val sortField: String,
    val ascending: Boolean,
    val viewMode: String,
)

@Entity(tableName = "network_servers")
data class NetworkServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val protocol: String,
    val name: String,
    val host: String,
    val port: Int,
    val path: String,
    val username: String,
    val encryptedSecret: ByteArray?,
    val hostKeyFingerprint: String?,
    val createdAtMillis: Long,
) {
    override fun equals(other: Any?) = other is NetworkServerEntity && other.id == id && other.name == name && other.host == host &&
        other.port == port && other.path == path && other.username == username && other.protocol == protocol &&
        other.hostKeyFingerprint == hostKeyFingerprint && other.encryptedSecret.contentEquals(encryptedSecret)
    override fun hashCode() = id.hashCode()
}
