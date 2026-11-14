package com.cyberav3s.core.data.di

import com.cyberav3s.core.data.repository.*
import com.cyberav3s.core.archive.ArchiveEngine
import dagger.Binds
import dagger.Provides
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds abstract fun fileRepository(impl: LocalFileRepository): FileRepository
    @Binds abstract fun mediaRepository(impl: MediaStoreMediaRepository): MediaRepository
    @Binds abstract fun storageRepository(impl: DefaultStorageRepository): StorageRepository
    @Binds abstract fun permissionRepository(impl: DefaultStoragePermissionRepository): StoragePermissionRepository
    @Binds abstract fun userDataRepository(impl: DefaultUserDataRepository): UserDataRepository
    @Binds abstract fun starredRepository(impl: DefaultStarredRepository): StarredRepository
    @Binds abstract fun fileOperationsRepository(impl: DefaultFileOperationsRepository): FileOperationsRepository
    @Binds abstract fun trashRepository(impl: DefaultTrashRepository): TrashRepository
    @Binds abstract fun storageAnalysisRepository(impl: DefaultStorageAnalysisRepository): StorageAnalysisRepository
    @Binds abstract fun videoProgressRepository(impl: DefaultVideoProgressRepository): VideoProgressRepository
    @Binds abstract fun bookmarkRepository(impl: DefaultBookmarkRepository): BookmarkRepository
    @Binds abstract fun folderPrefsRepository(impl: DefaultFolderPrefsRepository): FolderPrefsRepository
    @Binds abstract fun recentSearchRepository(impl: DefaultRecentSearchRepository): RecentSearchRepository

    companion object {
        @Provides @JvmStatic fun archiveEngine(): ArchiveEngine = ArchiveEngine(native = com.cyberav3s.core.data.archive.SevenZipRar5Backend())
    }
}
