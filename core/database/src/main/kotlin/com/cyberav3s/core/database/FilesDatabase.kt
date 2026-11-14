package com.cyberav3s.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.cyberav3s.core.database.dao.RecentSearchDao
import com.cyberav3s.core.database.dao.StarredDao
import com.cyberav3s.core.database.model.RecentSearchEntity
import com.cyberav3s.core.database.model.StarredEntity
import com.cyberav3s.core.database.model.TrashEntity
import com.cyberav3s.core.database.model.VideoProgressEntity
import com.cyberav3s.core.database.model.BookmarkEntity
import com.cyberav3s.core.database.dao.BookmarkDao
import com.cyberav3s.core.database.dao.VideoProgressDao
import com.cyberav3s.core.database.dao.TrashDao
import com.cyberav3s.core.database.dao.SafeItemDao
import com.cyberav3s.core.database.model.SafeItemEntity
import com.cyberav3s.core.database.model.FolderPrefsEntity
import com.cyberav3s.core.database.dao.FolderPrefsDao
import com.cyberav3s.core.database.dao.NetworkServerDao
import com.cyberav3s.core.database.model.NetworkServerEntity
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [StarredEntity::class, RecentSearchEntity::class, TrashEntity::class, VideoProgressEntity::class, BookmarkEntity::class, SafeItemEntity::class, FolderPrefsEntity::class, NetworkServerEntity::class], version = 7, exportSchema = true)
abstract class FilesDatabase : RoomDatabase() {
    abstract fun starredDao(): StarredDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun trashDao(): TrashDao
    abstract fun videoProgressDao(): VideoProgressDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun safeItemDao(): SafeItemDao
    abstract fun folderPrefsDao(): FolderPrefsDao
    abstract fun networkServerDao(): NetworkServerDao
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `trash` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`originalPath` TEXT NOT NULL, `trashPath` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                "`sizeBytes` INTEGER NOT NULL, `deletedAtMillis` INTEGER NOT NULL, `isDirectory` INTEGER NOT NULL)",
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `video_progress` (`path` TEXT NOT NULL, `positionMs` INTEGER NOT NULL, " +
                "`durationMs` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`path`))",
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `docPath` TEXT NOT NULL, " +
                "`locator` TEXT NOT NULL, `label` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL)",
        )
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `safe_items` (`id` TEXT NOT NULL, `encryptedName` BLOB NOT NULL, " +
                "`encryptedOriginalPath` BLOB NOT NULL, `kind` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, " +
                "`modifiedMillis` INTEGER NOT NULL, `addedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        )
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `safe_items` ADD COLUMN `parentId` TEXT DEFAULT NULL")
        db.execSQL("ALTER TABLE `safe_items` ADD COLUMN `isDirectory` INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `folder_prefs` (`path` TEXT NOT NULL, `sortField` TEXT NOT NULL, " +
                "`ascending` INTEGER NOT NULL, `viewMode` TEXT NOT NULL, PRIMARY KEY(`path`))",
        )
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `network_servers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `protocol` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `host` TEXT NOT NULL, `port` INTEGER NOT NULL, `path` TEXT NOT NULL, `username` TEXT NOT NULL, " +
                "`encryptedSecret` BLOB, `hostKeyFingerprint` TEXT, `createdAtMillis` INTEGER NOT NULL)",
        )
    }
}
