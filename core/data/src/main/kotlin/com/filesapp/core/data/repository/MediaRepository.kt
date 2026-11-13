package com.filesapp.core.data.repository

import com.filesapp.core.model.FileCategory
import com.filesapp.core.model.FileItem
import com.filesapp.core.model.FileKind
import kotlinx.coroutines.flow.Flow

interface MediaRepository {
    fun observeRecents(limit: Int): Flow<List<FileItem>>
    fun observeCategory(category: FileCategory): Flow<List<FileItem>>
    suspend fun search(query: String, kinds: Set<FileKind>, limit: Int = 200): List<FileItem>
}
