package com.cyberav3s.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cyberav3s.core.database.model.BookmarkEntity
import com.cyberav3s.core.database.model.RecentSearchEntity
import com.cyberav3s.core.database.model.StarredEntity
import com.cyberav3s.core.database.model.TrashEntity
import com.cyberav3s.core.database.model.VideoProgressEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StarredDao {
    @Query("SELECT * FROM starred ORDER BY starredAtMillis DESC")
    fun observeAll(): Flow<List<StarredEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM starred WHERE path = :path)")
    fun observeIsStarred(path: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StarredEntity)

    @Query("DELETE FROM starred WHERE path = :path")
    suspend fun delete(path: String)

    @Query("UPDATE starred SET path = :newPath WHERE path = :oldPath")
    suspend fun rename(oldPath: String, newPath: String)
}

@Dao
interface RecentSearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY searchedAtMillis DESC LIMIT :limit")
    fun observe(limit: Int): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE `query` = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clear()
}

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash ORDER BY deletedAtMillis DESC")
    fun observeAll(): Flow<List<TrashEntity>>

    @Query("SELECT * FROM trash")
    suspend fun getAll(): List<TrashEntity>

    @Query("SELECT * FROM trash WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<TrashEntity>

    @Query("SELECT * FROM trash WHERE deletedAtMillis < :before")
    suspend fun getOlderThan(before: Long): List<TrashEntity>

    @Insert
    suspend fun insert(entity: TrashEntity): Long

    @Query("DELETE FROM trash WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface VideoProgressDao {
    @Query("SELECT * FROM video_progress WHERE path = :path")
    suspend fun get(path: String): VideoProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VideoProgressEntity)

    @Query("DELETE FROM video_progress WHERE path = :path")
    suspend fun delete(path: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE docPath = :path ORDER BY createdAtMillis DESC")
    fun observe(path: String): Flow<List<BookmarkEntity>>

    @Insert
    suspend fun insert(entity: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SafeItemDao {
    @Query("SELECT * FROM safe_items ORDER BY isDirectory DESC, addedAtMillis DESC")
    fun observeAll(): Flow<List<com.cyberav3s.core.database.model.SafeItemEntity>>

    @Query("SELECT * FROM safe_items WHERE parentId = :parentId")
    suspend fun getChildren(parentId: String): List<com.cyberav3s.core.database.model.SafeItemEntity>

    @Query("SELECT * FROM safe_items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<com.cyberav3s.core.database.model.SafeItemEntity>

    @Query("SELECT * FROM safe_items")
    suspend fun getAll(): List<com.cyberav3s.core.database.model.SafeItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: com.cyberav3s.core.database.model.SafeItemEntity)

    @Query("DELETE FROM safe_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM safe_items")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM safe_items WHERE isDirectory = 0")
    fun observeCount(): Flow<Int>
}

@Dao
interface FolderPrefsDao {
    @Query("SELECT * FROM folder_prefs WHERE path = :path")
    fun observe(path: String): Flow<com.cyberav3s.core.database.model.FolderPrefsEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: com.cyberav3s.core.database.model.FolderPrefsEntity)

    @Query("DELETE FROM folder_prefs WHERE path = :path")
    suspend fun delete(path: String)
}

@Dao
interface NetworkServerDao {
    @Query("SELECT * FROM network_servers ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<com.cyberav3s.core.database.model.NetworkServerEntity>>

    @Query("SELECT * FROM network_servers WHERE id = :id")
    suspend fun get(id: Long): com.cyberav3s.core.database.model.NetworkServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: com.cyberav3s.core.database.model.NetworkServerEntity): Long

    @Query("UPDATE network_servers SET hostKeyFingerprint = :fingerprint WHERE id = :id")
    suspend fun setHostKey(id: Long, fingerprint: String?)

    @Query("DELETE FROM network_servers WHERE id = :id")
    suspend fun delete(id: Long)
}
