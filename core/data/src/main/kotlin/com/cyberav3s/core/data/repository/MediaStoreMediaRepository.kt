package com.cyberav3s.core.data.repository

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.cyberav3s.core.common.Dispatcher
import com.cyberav3s.core.common.FilesDispatchers
import com.cyberav3s.core.model.FileCategory
import com.cyberav3s.core.model.FileItem
import com.cyberav3s.core.model.FileKind
import com.cyberav3s.core.model.FileTypes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class)
internal class MediaStoreMediaRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @Dispatcher(FilesDispatchers.IO) private val io: CoroutineDispatcher,
) : MediaRepository {

    private val resolver: ContentResolver get() = context.contentResolver
    private val filesUri: Uri = MediaStore.Files.getContentUri("external")

    override fun observeRecents(limit: Int): Flow<List<FileItem>> =
        changes().map { query(BASE_SELECTION, emptyList(), "$DATE_ADDED DESC", limit, dateColumn = DATE_ADDED) }
            .flowOn(io)

    override fun observeCategory(category: FileCategory): Flow<List<FileItem>> =
        changes().map {
            val (sel, args) = withKinds(BASE_SELECTION, emptyList(), category.kinds)
            query(sel, args, "$DATE_MODIFIED DESC", limit = null)
        }.flowOn(io)

    override fun observeCategorySizes(): Flow<Map<FileCategory, Long>> =
        changes().map {
            val sums = java.util.EnumMap<FileCategory, Long>(FileCategory::class.java)
            FileCategory.entries.forEach { sums[it] = 0L }
            resolver.query(filesUri, arrayOf(NAME, SIZE), BASE_SELECTION, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val kind = FileTypes.kindOf(c.getString(0).orEmpty(), false)
                    val category = categoryByKind[kind] ?: continue
                    sums[category] = (sums[category] ?: 0L) + c.getLong(1)
                }
            }
            sums.toMap()
        }.flowOn(io)

    override suspend fun search(query: String, kinds: Set<FileKind>, limit: Int): List<FileItem> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val like = "%" + needle.escapeLike() + "%"
        val (sel, args) = withKinds("$BASE_SELECTION AND $NAME LIKE ? ESCAPE '\\'", listOf(like), kinds)
        return withContext(io) { query(sel, args, "$DATE_MODIFIED DESC", limit) }
    }

    private fun changes(): Flow<Unit> = flow {
        emit(Unit)
        emitAll(
            callbackFlow {
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) { trySend(Unit) }
                }
                resolver.registerContentObserver(filesUri, true, observer)
                awaitClose { resolver.unregisterContentObserver(observer) }
            }.conflate().debounce(500),
        )
    }

    private fun withKinds(selection: String, args: List<String>, kinds: Set<FileKind>): Pair<String, List<String>> {
        val extensions = kinds.flatMap { FileTypes.extensionsOf(it) }.distinct()
        if (extensions.isEmpty()) return selection to args
        val clause = extensions.joinToString(" OR ", prefix = "(", postfix = ")") { "$NAME LIKE ? ESCAPE '\\'" }
        return "$selection AND $clause" to args + extensions.map { "%.${it.escapeLike()}" }
    }

    private fun query(
        selection: String,
        args: List<String>,
        sort: String,
        limit: Int?,
        dateColumn: String = DATE_MODIFIED,
    ): List<FileItem> {
        val bundle = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args.toTypedArray())
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sort)
            if (limit != null) putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        val projection = arrayOf(DATA, NAME, SIZE, dateColumn)
        val out = ArrayList<FileItem>()
        resolver.query(filesUri, projection, bundle, null)?.use { c ->
            while (c.moveToNext()) c.toFileItem()?.let(out::add)
        }
        return out
    }

    private fun Cursor.toFileItem(): FileItem? {
        val path = getString(0) ?: return null
        val name = getString(1) ?: path.substringAfterLast('/')
        return FileItem(
            path = path,
            name = name,
            isDirectory = false,
            sizeBytes = getLong(2),
            modifiedMillis = getLong(3) * 1000L,
        )
    }

    private fun String.escapeLike() = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private companion object {
        const val DATA = MediaStore.Files.FileColumns.DATA
        const val NAME = MediaStore.Files.FileColumns.DISPLAY_NAME
        const val SIZE = MediaStore.Files.FileColumns.SIZE
        const val DATE_ADDED = MediaStore.Files.FileColumns.DATE_ADDED
        const val DATE_MODIFIED = MediaStore.Files.FileColumns.DATE_MODIFIED

        const val BASE_SELECTION =
            "format != 12289 AND $SIZE > 0 AND $DATA NOT LIKE '%/Android/%' " +
                "AND $DATA NOT LIKE '%/.%' AND $NAME NOT LIKE '.%'"

        val categoryByKind: Map<FileKind, FileCategory> = FileCategory.entries
            .flatMap { cat -> cat.kinds.map { kind -> kind to cat } }
            .toMap()
    }
}
