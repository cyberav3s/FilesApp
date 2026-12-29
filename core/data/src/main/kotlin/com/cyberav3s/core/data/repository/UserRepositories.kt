package com.cyberav3s.core.data.repository

import com.cyberav3s.core.model.SortField

import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.database.dao.RecentSearchDao
import com.cyberav3s.core.database.dao.BookmarkDao
import com.cyberav3s.core.database.dao.StarredDao
import com.cyberav3s.core.database.model.BookmarkEntity
import com.cyberav3s.core.model.Bookmark
import com.cyberav3s.core.model.CodeTheme
import com.cyberav3s.core.model.ReaderFont
import com.cyberav3s.core.model.ReaderTheme
import com.cyberav3s.core.database.dao.VideoProgressDao
import com.cyberav3s.core.database.model.VideoProgressEntity
import com.cyberav3s.core.database.model.RecentSearchEntity
import com.cyberav3s.core.database.model.StarredEntity
import com.cyberav3s.core.datastore.FilesPreferencesDataSource
import com.cyberav3s.core.model.SortOrder
import com.cyberav3s.core.model.ThemeMode
import com.cyberav3s.core.model.ViewMode
import com.cyberav3s.core.model.UserData
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

interface UserDataRepository {
    val userData: Flow<UserData>
    suspend fun setOnboardingCompleted(value: Boolean)
    suspend fun setCoachMarkShown(value: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setShowHidden(value: Boolean)
    suspend fun setDefaultSort(sort: SortOrder)
    suspend fun setViewMode(mode: ViewMode)
    suspend fun setFoldersFirst(value: Boolean)
    suspend fun setTrashRetentionDays(days: Int)
    suspend fun setNotificationsEnabled(value: Boolean)
    suspend fun setToggle(toggle: com.cyberav3s.core.model.Toggle, value: Boolean)
    suspend fun setCodeDisplay(size: Int, theme: CodeTheme, wrap: Boolean, lineNumbers: Boolean, guides: Boolean)
    suspend fun setReaderDisplay(size: Int, theme: ReaderTheme, font: ReaderFont)
}

internal class DefaultUserDataRepository @Inject constructor(
    private val prefs: FilesPreferencesDataSource,
) : UserDataRepository {
    override val userData: Flow<UserData> = prefs.userData
    override suspend fun setOnboardingCompleted(value: Boolean) { prefs.setOnboardingCompleted(value) }
    override suspend fun setCoachMarkShown(value: Boolean) { prefs.setCoachMarkShown(value) }
    override suspend fun setThemeMode(mode: ThemeMode) { prefs.setThemeMode(mode) }
    override suspend fun setShowHidden(value: Boolean) { prefs.setShowHidden(value) }
    override suspend fun setDefaultSort(sort: SortOrder) { prefs.setDefaultSort(sort) }
    override suspend fun setViewMode(mode: ViewMode) { prefs.setViewMode(mode) }
    override suspend fun setFoldersFirst(value: Boolean) { prefs.setFoldersFirst(value) }
    override suspend fun setTrashRetentionDays(days: Int) { prefs.setTrashRetentionDays(days) }
    override suspend fun setNotificationsEnabled(value: Boolean) { prefs.setNotificationsEnabled(value) }
    override suspend fun setToggle(toggle: com.cyberav3s.core.model.Toggle, value: Boolean) { prefs.setToggle(toggle, value) }
    override suspend fun setCodeDisplay(size: Int, theme: CodeTheme, wrap: Boolean, lineNumbers: Boolean, guides: Boolean) { prefs.setCodeDisplay(size, theme, wrap, lineNumbers, guides) }
    override suspend fun setReaderDisplay(size: Int, theme: ReaderTheme, font: ReaderFont) { prefs.setReaderDisplay(size, theme, font) }
}

interface StarredRepository {
    fun observeStarredPaths(): Flow<List<String>>
    fun observeIsStarred(path: String): Flow<Boolean>
    fun observeStarredItemCount(): Flow<Int>
    suspend fun setStarred(path: String, starred: Boolean)
}

internal class DefaultStarredRepository @Inject constructor(
    private val dao: StarredDao,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : StarredRepository {
    override fun observeStarredPaths(): Flow<List<String>> = dao.observeAll().map { rows -> rows.map { it.path } }
    override fun observeIsStarred(path: String): Flow<Boolean> = dao.observeIsStarred(path)
    override fun observeStarredItemCount(): Flow<Int> = dao.observeAll().map { rows ->
        rows.count { row -> runCatching { Files.exists(Paths.get(row.path), LinkOption.NOFOLLOW_LINKS) }.getOrDefault(false) }
    }.flowOn(io)
    override suspend fun setStarred(path: String, starred: Boolean) {
        if (starred) dao.upsert(StarredEntity(path, System.currentTimeMillis())) else dao.delete(path)
    }
}

interface RecentSearchRepository {
    fun observe(limit: Int = 8): Flow<List<String>>
    suspend fun add(query: String)
    suspend fun remove(query: String)
    suspend fun clear()
}

internal class DefaultRecentSearchRepository @Inject constructor(
    private val dao: RecentSearchDao,
) : RecentSearchRepository {
    override fun observe(limit: Int): Flow<List<String>> = dao.observe(limit).map { rows -> rows.map { it.query } }
    override suspend fun add(query: String) {
        val q = query.trim()
        if (q.isNotEmpty()) dao.upsert(RecentSearchEntity(q, System.currentTimeMillis()))
    }
    override suspend fun remove(query: String) = dao.delete(query)
    override suspend fun clear() = dao.clear()
}

data class VideoProgress(val positionMs: Long, val durationMs: Long)

interface VideoProgressRepository {
    suspend fun get(path: String): VideoProgress?
    suspend fun save(path: String, positionMs: Long, durationMs: Long)
    suspend fun clear(path: String)
}

internal class DefaultVideoProgressRepository @Inject constructor(private val dao: VideoProgressDao) : VideoProgressRepository {
    override suspend fun get(path: String): VideoProgress? = dao.get(path)?.let { VideoProgress(it.positionMs, it.durationMs) }
    override suspend fun save(path: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0 || positionMs < 10_000 || positionMs > durationMs * 0.95) dao.delete(path)
        else dao.upsert(VideoProgressEntity(path, positionMs, durationMs, System.currentTimeMillis()))
    }
    override suspend fun clear(path: String) = dao.delete(path)
}

interface BookmarkRepository {
    fun observe(docPath: String): Flow<List<Bookmark>>
    suspend fun add(docPath: String, locator: String, label: String)
    suspend fun remove(id: Long)
}

internal class DefaultBookmarkRepository @Inject constructor(private val dao: BookmarkDao) : BookmarkRepository {
    override fun observe(docPath: String): Flow<List<Bookmark>> = dao.observe(docPath).map { rows -> rows.map { Bookmark(it.id, it.docPath, it.locator, it.label, it.createdAtMillis) } }
    override suspend fun add(docPath: String, locator: String, label: String) { dao.insert(BookmarkEntity(docPath = docPath, locator = locator, label = label, createdAtMillis = System.currentTimeMillis())) }
    override suspend fun remove(id: Long) = dao.delete(id)
}

data class FolderPrefs(val sort: SortOrder, val viewMode: ViewMode)

interface FolderPrefsRepository {
    fun observe(path: String): Flow<FolderPrefs?>
    suspend fun set(path: String, prefs: FolderPrefs)
    suspend fun reset(path: String)
}

internal class DefaultFolderPrefsRepository @Inject constructor(
    private val dao: com.cyberav3s.core.database.dao.FolderPrefsDao,
) : FolderPrefsRepository {
    override fun observe(path: String): Flow<FolderPrefs?> = dao.observe(path).map { e ->
        e?.let {
            FolderPrefs(
                SortOrder(runCatching { SortField.valueOf(it.sortField) }.getOrDefault(SortField.Name), it.ascending),
                runCatching { ViewMode.valueOf(it.viewMode) }.getOrDefault(ViewMode.List),
            )
        }
    }

    override suspend fun set(path: String, prefs: FolderPrefs) =
        dao.upsert(com.cyberav3s.core.database.model.FolderPrefsEntity(path, prefs.sort.field.name, prefs.sort.ascending, prefs.viewMode.name))

    override suspend fun reset(path: String) = dao.delete(path)
}
