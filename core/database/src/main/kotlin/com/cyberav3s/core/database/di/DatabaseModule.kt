package com.cyberav3s.core.database.di

import android.content.Context
import androidx.room.Room
import com.cyberav3s.core.database.FilesDatabase
import com.cyberav3s.core.database.MIGRATION_1_2
import com.cyberav3s.core.database.MIGRATION_2_3
import com.cyberav3s.core.database.MIGRATION_3_4
import com.cyberav3s.core.database.MIGRATION_4_5
import com.cyberav3s.core.database.MIGRATION_5_6
import com.cyberav3s.core.database.MIGRATION_6_7
import com.cyberav3s.core.database.dao.NetworkServerDao
import com.cyberav3s.core.database.dao.FolderPrefsDao
import com.cyberav3s.core.database.dao.SafeItemDao
import com.cyberav3s.core.database.dao.BookmarkDao
import com.cyberav3s.core.database.dao.VideoProgressDao
import com.cyberav3s.core.database.dao.TrashDao
import com.cyberav3s.core.database.dao.RecentSearchDao
import com.cyberav3s.core.database.dao.StarredDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun providesDatabase(@ApplicationContext context: Context): FilesDatabase =
        Room.databaseBuilder(context, FilesDatabase::class.java, "files.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()

    @Provides fun providesStarredDao(db: FilesDatabase): StarredDao = db.starredDao()
    @Provides fun providesVideoProgressDao(db: FilesDatabase): VideoProgressDao = db.videoProgressDao()
    @Provides fun providesBookmarkDao(db: FilesDatabase): BookmarkDao = db.bookmarkDao()
    @Provides fun providesSafeItemDao(db: FilesDatabase): SafeItemDao = db.safeItemDao()
    @Provides fun providesFolderPrefsDao(db: FilesDatabase): FolderPrefsDao = db.folderPrefsDao()
    @Provides fun providesNetworkServerDao(db: FilesDatabase): NetworkServerDao = db.networkServerDao()
    @Provides fun providesTrashDao(db: FilesDatabase): TrashDao = db.trashDao()
    @Provides fun providesRecentSearchDao(db: FilesDatabase): RecentSearchDao = db.recentSearchDao()
}
