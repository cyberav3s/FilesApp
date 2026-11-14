package com.cyberav3s.core.data.repository

import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.SortOrder
import kotlinx.coroutines.flow.Flow

interface FileRepository {
    suspend fun listDirectory(path: String, sort: SortOrder, showHidden: Boolean = false, foldersFirst: Boolean = true): List<FileItem>

    fun observeChanges(path: String): Flow<Unit>

    suspend fun stat(path: String): FileItem?
}
