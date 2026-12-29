package com.cyberav3s.core.data.repository

import com.cyberav3s.core.model.FileCategory
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import kotlinx.coroutines.flow.Flow

interface MediaRepository {
    fun observeRecents(limit: Int): Flow<List<FileItem>>
    fun observeCategory(category: FileCategory): Flow<List<FileItem>>
    fun observeCategorySizes(): Flow<Map<FileCategory, Long>>
    suspend fun search(query: String, kinds: Set<FileKind>, limit: Int = 200): List<FileItem>
}
